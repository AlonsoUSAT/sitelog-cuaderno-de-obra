package pe.edu.usat.sitelog.data.repository;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import pe.edu.usat.sitelog.data.local.dao.IncidenciaDao;
import pe.edu.usat.sitelog.data.local.dao.OperacionPendienteDao;
import pe.edu.usat.sitelog.data.local.database.SiteLogDatabase;
import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.model.OperacionPendienteEntity;
import pe.edu.usat.sitelog.data.local.relation.IncidenciaConEnvio;
import pe.edu.usat.sitelog.data.mapper.IncidenciaMapper;
import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.dto.request.EstadoIncidenciaRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.IncidenciaResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.data.model.EstadoIncidencia;
import pe.edu.usat.sitelog.data.model.EstadoSync;
import pe.edu.usat.sitelog.sync.ProcesadorCola;
import pe.edu.usat.sitelog.util.AppExecutors;
import pe.edu.usat.sitelog.util.ImagenUtils;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;
import retrofit2.Response;

/**
 * Incidencias técnicas y evidencia fotográfica (Módulo 4 / reto R3).
 *
 * <p>La incidencia se guarda primero en Room con la foto ya comprimida y su operación de envío
 * (uuid_operacion); luego {@link ProcesadorCola} la sube en multipart, de inmediato si hay red o
 * con WorkManager al recuperarla. La evidencia nunca se pierde por falta de conexión.</p>
 */
public class IncidenciaRepository {

    private final Context appContext;
    private final ApiService api;
    private final SiteLogDatabase db;
    private final IncidenciaDao incidenciaDao;
    private final OperacionPendienteDao operacionDao;
    private final AppExecutors executors;
    private final ProcesadorCola procesador;

    public IncidenciaRepository(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.api = RetrofitClient.getApiService(context);
        this.db = SiteLogDatabase.getInstance(context);
        this.incidenciaDao = db.incidenciaDao();
        this.operacionDao = db.operacionPendienteDao();
        this.executors = AppExecutors.getInstance();
        this.procesador = ProcesadorCola.getInstance(context);
    }

    public LiveData<List<IncidenciaConEnvio>> observarDeAsiento(int idAsientoServidor) {
        return incidenciaDao.observarDeAsiento(idAsientoServidor);
    }

    /** Comprime la foto elegida (cámara o galería) fuera del hilo principal. */
    public void prepararFoto(@NonNull Uri origen, @NonNull ResultCallback<File> callback) {
        callback.onResult(Resource.loading());
        executors.diskIO().execute(() -> {
            try {
                callback.onResult(Resource.success(ImagenUtils.comprimir(appContext, origen)));
            } catch (IOException | RuntimeException e) {
                callback.onResult(Resource.error(new AppError(AppError.Tipo.SOLICITUD_INVALIDA, -1,
                        e.getMessage(), "IMAGEN_INVALIDA")));
            }
        });
    }

    /**
     * Guarda la incidencia y su operación PENDIENTE en una transacción e intenta enviarla.
     * El callback recibe la incidencia resultante (con id de servidor si se registró al instante).
     */
    public void registrar(@NonNull IncidenciaEntity nueva, @NonNull ResultCallback<IncidenciaConEnvio> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            long ahora = System.currentTimeMillis();
            if (nueva.getUuidOperacion() == null) nueva.setUuidOperacion(UUID.randomUUID().toString());
            nueva.setFechaCaptura(ahora);
            final long[] localId = {0};
            db.runInTransaction(() -> {
                localId[0] = incidenciaDao.insertar(nueva);
                OperacionPendienteEntity op = new OperacionPendienteEntity();
                op.setTipoOperacion(OperacionPendienteEntity.TIPO_CREAR_INCIDENCIA);
                op.setIncidenciaLocalId(localId[0]);
                op.setUuidOperacion(nueva.getUuidOperacion());
                op.setIdObra(nueva.getIdObra());
                op.setEstadoSync(EstadoSync.PENDIENTE.name());
                op.setFechaCreacion(ahora);
                op.setFechaActualizacion(ahora);
                operacionDao.insertar(op);
            });

            procesador.procesar(); // sin red: queda PENDIENTE y WorkManager la enviará

            IncidenciaConEnvio resultado = new IncidenciaConEnvio();
            IncidenciaEntity guardada = incidenciaDao.obtener(localId[0]);
            if (guardada != null) resultado.incidencia = guardada;
            OperacionPendienteEntity op = operacionDao.obtenerPorIncidencia(localId[0]);
            if (op != null) {
                resultado.estadoSync = op.getEstadoSync();
                resultado.ultimoError = op.getUltimoError();
            }
            callback.onResult(Resource.success(resultado));
        });
    }

    /** Supervisor: ABIERTA → EN_ATENCION → RESUELTA. El servidor valida la transición. */
    public void cambiarEstado(int idServidor, @NonNull EstadoIncidencia nuevo,
                              @NonNull ResultCallback<IncidenciaEntity> callback) {
        cambiarEstado(idServidor, nuevo, null, callback);
    }

    /** Igual, registrando además el impacto contractual evaluado (por ejemplo, al resolverla). */
    public void cambiarEstado(int idServidor, @NonNull EstadoIncidencia nuevo, @Nullable String impacto,
                              @NonNull ResultCallback<IncidenciaEntity> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<IncidenciaResponse>> r = api.cambiarEstadoIncidencia(
                        idServidor, new EstadoIncidenciaRequest(nuevo.name(), impacto)).execute();
                if (!r.isSuccessful()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeRespuesta(r)));
                    return;
                }
                if (r.body() == null || r.body().getData() == null) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeCuerpo(r.code(), r.body())));
                    return;
                }
                IncidenciaEntity local = incidenciaDao.obtenerPorIdServidor(idServidor);
                if (local != null) {
                    // PUT /estado no devuelve evidencias: se conservan las que ya estaban en caché.
                    String evidencias = local.getEvidenciasJson();
                    IncidenciaMapper.copiarDelServidor(r.body().getData(), local);
                    if (r.body().getData().evidencias == null) local.setEvidenciasJson(evidencias);
                    incidenciaDao.actualizar(local);
                }
                callback.onResult(Resource.success(local));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /** Descarta una incidencia que el servidor rechazó (y su foto local). */
    public void eliminarLocal(long localId, @NonNull ResultCallback<Boolean> callback) {
        executors.syncIO().execute(() -> {
            IncidenciaEntity inc = incidenciaDao.obtener(localId);
            boolean ok = inc != null && incidenciaDao.eliminarLocal(localId) > 0;
            if (ok && inc.getRutaFotoLocal() != null) {
                //noinspection ResultOfMethodCallIgnored
                new File(inc.getRutaFotoLocal()).delete();
            }
            callback.onResult(Resource.success(ok));
        });
    }
}
