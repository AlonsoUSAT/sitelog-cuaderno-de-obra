package pe.edu.usat.sitelog.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;

import java.io.File;
import java.io.IOException;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

import pe.edu.usat.sitelog.data.local.dao.AsientoDao;
import pe.edu.usat.sitelog.data.local.dao.IncidenciaDao;
import pe.edu.usat.sitelog.data.local.dao.OperacionPendienteDao;
import pe.edu.usat.sitelog.data.local.database.SiteLogDatabase;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.model.OperacionPendienteEntity;
import pe.edu.usat.sitelog.sharedpreferences.SyncPreferences;
import pe.edu.usat.sitelog.data.mapper.AsientoMapper;
import pe.edu.usat.sitelog.data.mapper.IncidenciaMapper;
import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.IncidenciaResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.data.model.EstadoSync;
import retrofit2.Response;

/**
 * Envía la cola de operaciones pendientes al servidor (Módulo 6 / reto R1): asientos
 * (POST /asientos) e incidencias con foto (POST /asientos/{id}/incidencias, multipart).
 *
 * <ul>
 *   <li>Orden: en el que el autor confirmó cada envío.</li>
 *   <li>Idempotencia: cada operación viaja siempre con el mismo {@code uuid_operacion};
 *       el servidor devuelve 201 (nuevo) o 200 (reintento) sin duplicar.</li>
 *   <li>Éxito → SINCRONIZADO (el asiento recibe id, correlativo y estado REGISTRADO).</li>
 *   <li>Error temporal (sin red, timeout, 5xx, 408, 429) → sigue PENDIENTE y se detiene la cola
 *       para no alterar el orden; WorkManager reintenta con backoff exponencial.</li>
 *   <li>Rechazo definitivo (4xx) → RECHAZADO con su causa; el borrador vuelve a ser editable.</li>
 * </ul>
 *
 * <p>Lo usan tanto el envío inmediato de la app como {@link SyncAsientosWorker}. El lock garantiza
 * que nunca se procese la cola dos veces a la vez.</p>
 */
public final class ProcesadorCola {

    private static final Object LOCK = new Object();
    private static volatile ProcesadorCola instance;

    private final Context appContext;
    private final ApiService api;
    private final SiteLogDatabase db;
    private final AsientoDao asientoDao;
    private final OperacionPendienteDao operacionDao;
    private final IncidenciaDao incidenciaDao;
    private final SyncPreferences syncPreferences;

    private ProcesadorCola(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.api = RetrofitClient.getApiService(appContext);
        this.db = SiteLogDatabase.getInstance(appContext);
        this.asientoDao = db.asientoDao();
        this.operacionDao = db.operacionPendienteDao();
        this.incidenciaDao = db.incidenciaDao();
        this.syncPreferences = SyncPreferences.getInstance(appContext);
    }

    public static ProcesadorCola getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (ProcesadorCola.class) {
                if (instance == null) instance = new ProcesadorCola(context);
            }
        }
        return instance;
    }

    /**
     * Envío iniciado por la app (confirmar, refrescar, reintentar). Si queda algo pendiente por
     * un error temporal, delega el reintento a WorkManager.
     */
    @WorkerThread
    @NonNull
    public ResultadoCola procesar() {
        ResultadoCola resultado = procesarRegistrando(false);
        if (resultado.debeReintentar() && resultado.pendientesRestantes > 0) {
            SyncScheduler.programar(appContext);
        }
        return resultado;
    }

    /**
     * Envío desde {@link SyncAsientosWorker}: no se reprograma a sí mismo (eso reiniciaría el
     * backoff y podría saturar el servidor); el Worker devuelve {@code Result.retry()}.
     */
    @WorkerThread
    @NonNull
    ResultadoCola procesarDesdeWorker() {
        return procesarRegistrando(true);
    }

    /** Procesa la cola bajo lock (nunca dos envíos a la vez) y registra la última sincronización. */
    @NonNull
    private ResultadoCola procesarRegistrando(boolean desdeWorker) {
        ResultadoCola resultado;
        synchronized (LOCK) {
            resultado = procesarSinLock();
        }
        if (resultado.huboIntento()) {
            syncPreferences.registrar(resultado, System.currentTimeMillis(), desdeWorker);
        }
        return resultado;
    }

    @NonNull
    private ResultadoCola procesarSinLock() {
        int enviados = 0;
        int rechazados = 0;
        java.util.List<OperacionPendienteEntity> cola = operacionDao.obtenerPendientesEnOrden();
        if (cola.isEmpty()) {
            return new ResultadoCola(ResultadoCola.Estado.SIN_PENDIENTES, 0, 0, 0);
        }

        for (OperacionPendienteEntity op : cola) {
            op.setIntentos(op.getIntentos() + 1);
            op.setFechaActualizacion(System.currentTimeMillis());

            Response<?> respuesta;
            try {
                if (OperacionPendienteEntity.TIPO_CREAR_INCIDENCIA.equals(op.getTipoOperacion())) {
                    respuesta = enviarIncidencia(op);
                } else {
                    respuesta = enviarAsiento(op);
                }
            } catch (IOException e) {
                // Sin red o timeout: no se sabe si el servidor lo recibió. El reintento usará
                // el mismo uuid_operacion, así que nunca se duplica.
                op.setUltimoError(null);
                operacionDao.actualizar(op);
                return new ResultadoCola(ResultadoCola.Estado.SIN_CONEXION, enviados, rechazados,
                        operacionDao.contarPendientes());
            }
            if (respuesta == null) {
                // Éxito ya aplicado, o el registro local ya no existe.
                if (EstadoSync.SINCRONIZADO.name().equals(op.getEstadoSync())) enviados++;
                continue;
            }

            AppError error = ApiErrorMapper.desdeRespuesta(respuesta);
            int code = respuesta.code();
            if (error.tipo == AppError.Tipo.NO_AUTORIZADO) {
                op.setUltimoError(error.mensajeServidor);
                operacionDao.actualizar(op);
                return new ResultadoCola(ResultadoCola.Estado.SESION_EXPIRADA, enviados, rechazados,
                        operacionDao.contarPendientes());
            }
            if (error.esReintentable() || code == 408 || code == 429) {
                op.setUltimoError(error.mensajeServidor);
                operacionDao.actualizar(op);
                return new ResultadoCola(ResultadoCola.Estado.ERROR_SERVIDOR, enviados, rechazados,
                        operacionDao.contarPendientes());
            }
            // Rechazo definitivo (400, 403, 404, 409, 422): se informa y se sigue con la cola.
            op.setEstadoSync(EstadoSync.RECHAZADO.name());
            op.setUltimoError(error.mensajeServidor != null ? error.mensajeServidor : "HTTP " + code);
            operacionDao.actualizar(op);
            rechazados++;
        }
        return new ResultadoCola(ResultadoCola.Estado.COMPLETADA, enviados, rechazados,
                operacionDao.contarPendientes());
    }

    /**
     * POST /asientos. Devuelve {@code null} si se aplicó el éxito (o ya no hay asiento),
     * o la respuesta fallida para clasificar el error.
     */
    private Response<?> enviarAsiento(OperacionPendienteEntity op) throws IOException {
        Long localId = op.getAsientoLocalId();
        AsientoEntity asiento = localId != null ? asientoDao.obtener(localId) : null;
        if (asiento == null) return null;
        Response<ApiResponse<AsientoResponse>> r = api.registrarAsiento(AsientoMapper.aRequest(asiento)).execute();
        AsientoResponse cuerpo = r.body() != null ? r.body().getData() : null;
        if (r.isSuccessful() && cuerpo != null) {
            aplicarExito(op, asiento, cuerpo);
            return null;
        }
        return r;
    }

    /**
     * POST /asientos/{id}/incidencias en multipart/form-data con la foto comprimida (campo
     * {@code fotos}). Idempotente por uuid_operacion igual que los asientos.
     */
    private Response<?> enviarIncidencia(OperacionPendienteEntity op) throws IOException {
        Long localId = op.getIncidenciaLocalId();
        IncidenciaEntity inc = localId != null ? incidenciaDao.obtener(localId) : null;
        if (inc == null) return null;

        MediaType texto = MediaType.get("text/plain; charset=utf-8");
        MultipartBody.Part foto = null;
        if (inc.getRutaFotoLocal() != null) {
            File archivo = new File(inc.getRutaFotoLocal());
            if (archivo.exists()) {
                foto = MultipartBody.Part.createFormData("fotos", archivo.getName(),
                        RequestBody.create(archivo, MediaType.get("image/jpeg")));
            }
        }
        Response<ApiResponse<IncidenciaResponse>> r = api.registrarIncidencia(
                inc.getIdAsientoServidor(),
                RequestBody.create(op.getUuidOperacion(), texto),
                RequestBody.create(inc.getTipoIncidencia(), texto),
                RequestBody.create(inc.getDescripcion(), texto),
                RequestBody.create(inc.getImpactoContractual(), texto),
                foto).execute();
        IncidenciaResponse cuerpo = r.body() != null ? r.body().getData() : null;
        if (r.isSuccessful() && cuerpo != null) {
            db.runInTransaction(() -> {
                IncidenciaMapper.copiarDelServidor(cuerpo, inc);
                incidenciaDao.actualizar(inc);
                op.setEstadoSync(EstadoSync.SINCRONIZADO.name());
                op.setUltimoError(null);
                operacionDao.actualizar(op);
            });
            return null;
        }
        return r;
    }

    /** 201 nuevo o 200 reintento idempotente: el resultado para la app es el mismo. */
    private void aplicarExito(OperacionPendienteEntity op, AsientoEntity asiento, AsientoResponse cuerpo) {
        db.runInTransaction(() -> {
            AsientoEntity existente = asientoDao.obtenerPorIdServidor(cuerpo.id);
            if (existente != null && existente.getLocalId() != asiento.getLocalId()) {
                // Ya había llegado por la lista del servidor: se conserva una sola fila.
                asientoDao.eliminarBorrador(asiento.getLocalId());
                return;
            }
            AsientoMapper.copiarDelServidor(cuerpo, asiento);
            asientoDao.actualizar(asiento);
            op.setEstadoSync(EstadoSync.SINCRONIZADO.name());
            op.setUltimoError(null);
            operacionDao.actualizar(op);
        });
    }
}
