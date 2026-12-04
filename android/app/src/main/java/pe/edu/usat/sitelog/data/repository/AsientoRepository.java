package pe.edu.usat.sitelog.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import pe.edu.usat.sitelog.data.local.dao.AsientoDao;
import pe.edu.usat.sitelog.data.local.dao.FrenteDao;
import pe.edu.usat.sitelog.data.local.dao.ObraDao;
import pe.edu.usat.sitelog.data.local.dao.OperacionPendienteDao;
import pe.edu.usat.sitelog.data.local.database.SiteLogDatabase;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.model.OperacionPendienteEntity;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.local.relation.PendienteConObra;
import pe.edu.usat.sitelog.data.mapper.AsientoMapper;
import pe.edu.usat.sitelog.data.mapper.IncidenciaMapper;
import pe.edu.usat.sitelog.data.mapper.ObraMapper;
import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.dto.request.ComentarioRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.HistorialResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.IncidenciaResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.ObraResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.domain.AccionAsiento;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.EstadoSync;
import pe.edu.usat.sitelog.sync.ProcesadorCola;
import pe.edu.usat.sitelog.sync.ResultadoCola;
import pe.edu.usat.sitelog.util.AppExecutors;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;
import retrofit2.Call;
import retrofit2.Response;

/**
 * Única puerta de acceso a los asientos (Módulos 2, 3, 5 y 6).
 *
 * <p>Ciclo offline (sección 7.2): el autor guarda un BORRADOR en Room; al confirmar se crea una
 * operación PENDIENTE con su uuid_operacion. {@link ProcesadorCola} la envía en orden (aquí de
 * inmediato y, si falla por red, en segundo plano con WorkManager).</p>
 */
public class AsientoRepository {

    private final ApiService api;
    private final SiteLogDatabase db;
    private final AsientoDao asientoDao;
    private final OperacionPendienteDao operacionDao;
    private final ObraDao obraDao;
    private final FrenteDao frenteDao;
    private final AppExecutors executors;
    private final ProcesadorCola procesador;

    public AsientoRepository(@NonNull Context context) {
        this.api = RetrofitClient.getApiService(context);
        this.db = SiteLogDatabase.getInstance(context);
        this.asientoDao = db.asientoDao();
        this.operacionDao = db.operacionPendienteDao();
        this.obraDao = db.obraDao();
        this.frenteDao = db.frenteDao();
        this.executors = AppExecutors.getInstance();
        this.procesador = ProcesadorCola.getInstance(context);
    }

    // ------------------------------------------------------------------
    // Lectura (Room como fuente de verdad de la UI)
    // ------------------------------------------------------------------

    /** Registrados, Observados y Cerrados de la obra según Room (cabecera del detalle). */
    public LiveData<pe.edu.usat.sitelog.data.local.relation.ConteoAsientos> observarConteo(int idObra) {
        return asientoDao.observarConteo(idObra);
    }

    public LiveData<List<AsientoConEnvio>> observarAsientos(int idObra, @NonNull FiltroAsientos filtro) {
        return asientoDao.observarAsientos(idObra,
                filtro.tipo != null ? filtro.tipo.getValorApi() : null,
                filtro.estado != null ? filtro.estado.name() : null,
                filtro.soloPlazoVencido,
                System.currentTimeMillis(),
                filtro.desde, filtro.hasta);
    }

    public LiveData<AsientoConEnvio> observarAsiento(long localId) {
        return asientoDao.observarAsiento(localId);
    }

    public LiveData<AsientoEntity> observarPorIdServidor(int idServidor) {
        return asientoDao.observarPorIdServidor(idServidor);
    }

    public LiveData<List<AsientoEntity>> observarReferenciables(int idObra) {
        return asientoDao.observarReferenciables(idObra);
    }

    public LiveData<List<FrenteEntity>> observarFrentes(int idObra) {
        return frenteDao.observarFrentesDeObra(idObra);
    }

    public LiveData<Integer> observarPendientesDeObra(int idObra) {
        return operacionDao.observarCantidadPendientesDeObra(idObra);
    }

    public LiveData<Integer> observarPendientesTotales() {
        return operacionDao.observarCantidadPendientes();
    }

    public LiveData<Integer> observarBorradores() {
        return asientoDao.observarCantidadSinEnviar();
    }

    // ------------------------------------------------------------------
    // Refresco desde la API
    // ------------------------------------------------------------------

    /**
     * Envía primero lo pendiente y luego descarga la obra (resumen y frentes) y sus asientos.
     * Si falla la red, la caché queda intacta y se devuelve el error tipado.
     */
    public void refrescarObra(int idObra, @NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                procesador.procesar(); // primero se envía lo pendiente, en orden

                Response<ApiResponse<ObraResponse>> rObra = api.getObraDetalle(idObra).execute();
                ObraResponse obraRemota = rObra.body() != null ? rObra.body().getData() : null;
                if (rObra.isSuccessful() && obraRemota != null) {
                    obraDao.actualizarObraYFrentes(
                            ObraMapper.aEntity(obraRemota),
                            ObraMapper.frentesDe(obraRemota));
                } else if (!rObra.isSuccessful()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeRespuesta(rObra)));
                    return;
                }

                Response<ApiResponse<List<AsientoResponse>>> rAsientos = api.getAsientosObra(idObra).execute();
                ApiResponse<List<AsientoResponse>> cuerpo = rAsientos.body();
                if (!rAsientos.isSuccessful()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeRespuesta(rAsientos)));
                    return;
                }
                if (cuerpo == null || !cuerpo.isStatus()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeCuerpo(rAsientos.code(), cuerpo)));
                    return;
                }
                List<AsientoEntity> remotos = new ArrayList<>();
                if (cuerpo.getData() != null) {
                    for (AsientoResponse r : cuerpo.getData()) remotos.add(AsientoMapper.aEntity(r));
                }
                asientoDao.sincronizarDesdeServidor(idObra, remotos);
                callback.onResult(Resource.success(null));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /** Asientos REGISTRADO u OBSERVADO de todas las obras en caché (pestaña «Pendientes»). */
    public LiveData<List<PendienteConObra>> observarAsientosAbiertos() {
        return asientoDao.observarAsientosAbiertos();
    }

    /**
     * Descarga los asientos de todas las obras en caché con {@code GET /obras/{id}/asientos}
     * (mismo endpoint y misma fusión que {@link #refrescarObra}). Si una obra falla se sigue con
     * las demás y se informa el primer error; la caché de las que fallaron queda intacta.
     */
    public void refrescarAsientosDeObras(@NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                procesador.procesar(); // primero se envía lo pendiente, en orden
                AppError primerError = null;
                for (Integer idObra : obraDao.obtenerIds()) {
                    Response<ApiResponse<List<AsientoResponse>>> r = api.getAsientosObra(idObra).execute();
                    ApiResponse<List<AsientoResponse>> cuerpo = r.body();
                    if (!r.isSuccessful()) {
                        if (primerError == null) primerError = ApiErrorMapper.desdeRespuesta(r);
                        continue;
                    }
                    if (cuerpo == null || !cuerpo.isStatus()) {
                        if (primerError == null) primerError = ApiErrorMapper.desdeCuerpo(r.code(), cuerpo);
                        continue;
                    }
                    List<AsientoEntity> remotos = new ArrayList<>();
                    if (cuerpo.getData() != null) {
                        for (AsientoResponse a : cuerpo.getData()) remotos.add(AsientoMapper.aEntity(a));
                    }
                    asientoDao.sincronizarDesdeServidor(idObra, remotos);
                }
                callback.onResult(primerError == null ? Resource.success(null) : Resource.error(primerError));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    // ------------------------------------------------------------------
    // Borradores (solo en Room)
    // ------------------------------------------------------------------

    /**
     * Crea o actualiza un BORRADOR. Si {@code confirmar} es true, lo deja en la cola de envío
     * (bloqueado para edición) e intenta enviarlo de inmediato.
     *
     * @param callback recibe el asiento resultante (con correlativo si se registró al instante)
     */
    public void guardarBorrador(@NonNull AsientoEntity borrador, boolean confirmar,
                                @NonNull ResultCallback<ResultadoGuardado> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            long ahora = System.currentTimeMillis();
            final long[] localId = {borrador.getLocalId()};

            db.runInTransaction(() -> {
                borrador.setEstado(EstadoAsiento.BORRADOR.name());
                if (borrador.getUuidOperacion() == null) {
                    borrador.setUuidOperacion(UUID.randomUUID().toString());
                }
                if (localId[0] == 0) {
                    localId[0] = asientoDao.insertar(borrador);
                } else {
                    asientoDao.actualizar(borrador);
                }
                if (confirmar) encolar(localId[0], borrador, ahora);
            });

            if (confirmar) {
                // Envío inmediato si hay red; si no, queda PENDIENTE («S/N — pendiente de envío»)
                // y WorkManager lo enviará al recuperar la conexión.
                procesador.procesar();
            }

            AsientoConEnvio resultado = asientoDao.obtenerConEnvio(localId[0]);
            callback.onResult(Resource.success(new ResultadoGuardado(resultado, confirmar)));
        });
    }

    private void encolar(long localId, AsientoEntity borrador, long ahora) {
        OperacionPendienteEntity op = operacionDao.obtenerPorAsiento(localId);
        if (op == null) {
            op = new OperacionPendienteEntity();
            op.setAsientoLocalId(localId);
            op.setUuidOperacion(borrador.getUuidOperacion());
            op.setIdObra(borrador.getIdObra());
            op.setFechaCreacion(ahora);
            op.setEstadoSync(EstadoSync.PENDIENTE.name());
            op.setFechaActualizacion(ahora);
            operacionDao.insertar(op);
        } else {
            // Reconfirmación tras un rechazo: mismo uuid, vuelve al final de la cola.
            op.setEstadoSync(EstadoSync.PENDIENTE.name());
            op.setUltimoError(null);
            op.setFechaCreacion(ahora);
            op.setFechaActualizacion(ahora);
            operacionDao.actualizar(op);
        }
    }

    public void eliminarBorrador(long localId, @NonNull ResultCallback<Boolean> callback) {
        executors.syncIO().execute(() -> {
            AsientoConEnvio actual = asientoDao.obtenerConEnvio(localId);
            if (actual == null || !actual.esEditable()) {
                callback.onResult(Resource.success(false));
                return;
            }
            callback.onResult(Resource.success(asientoDao.eliminarBorrador(localId) > 0));
        });
    }

    /** Reintento manual de la cola (por ejemplo, desde el detalle de un asiento pendiente). */
    public void reintentarEnvios(@NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            ResultadoCola r = procesador.procesar();
            if (r.estado == ResultadoCola.Estado.SIN_CONEXION) {
                callback.onResult(Resource.error(new AppError(AppError.Tipo.SIN_CONEXION, -1, null, null)));
            } else if (r.estado == ResultadoCola.Estado.ERROR_SERVIDOR) {
                callback.onResult(Resource.error(new AppError(AppError.Tipo.SERVIDOR, 500, null, null)));
            } else {
                callback.onResult(Resource.success(null));
            }
        });
    }

    /**
     * Solo en builds de depuración: reenvía un asiento YA registrado con su mismo uuid_operacion
     * para demostrar la idempotencia del reto R1 (el servidor debe responder 200 sin duplicar).
     */
    public void probarIdempotencia(long localId, @NonNull ResultCallback<PruebaIdempotencia> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            AsientoEntity asiento = asientoDao.obtener(localId);
            if (asiento == null || asiento.getUuidOperacion() == null || asiento.getIdServidor() == null) {
                callback.onResult(Resource.error(new AppError(AppError.Tipo.SOLICITUD_INVALIDA, 400, null, null)));
                return;
            }
            try {
                Response<ApiResponse<AsientoResponse>> r = api.registrarAsiento(AsientoMapper.aRequest(asiento)).execute();
                if (!r.isSuccessful() || r.body() == null || r.body().getData() == null) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeRespuesta(r)));
                    return;
                }
                AsientoResponse remoto = r.body().getData();
                callback.onResult(Resource.success(new PruebaIdempotencia(r.code(), remoto.id,
                        remoto.numeroCorrelativo, asiento.getIdServidor(), asiento.getNumeroCorrelativo())));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    // ------------------------------------------------------------------
    // Detalle y transiciones (requieren conexión)
    // ------------------------------------------------------------------

    public void cargarDetalle(int idServidor, @NonNull ResultCallback<DetalleAsiento> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<AsientoResponse>> r = api.getAsiento(idServidor).execute();
                if (!r.isSuccessful() || r.body() == null || r.body().getData() == null) {
                    callback.onResult(Resource.error(r.isSuccessful()
                            ? ApiErrorMapper.desdeCuerpo(r.code(), r.body())
                            : ApiErrorMapper.desdeRespuesta(r)));
                    return;
                }
                AsientoResponse remoto = r.body().getData();
                actualizarCache(remoto);
                // Incidencias del asiento (con sus evidencias) a Room: se ven también sin conexión.
                List<IncidenciaEntity> incidencias = new ArrayList<>();
                if (remoto.incidencias != null) {
                    for (IncidenciaResponse i : remoto.incidencias) {
                        incidencias.add(IncidenciaMapper.aEntity(i, remoto.idObra));
                    }
                }
                db.incidenciaDao().sincronizarDesdeServidor(idServidor, incidencias);

                List<HistorialResponse> historial = new ArrayList<>();
                Response<ApiResponse<List<HistorialResponse>>> rh = api.getHistorial(idServidor).execute();
                if (rh.isSuccessful() && rh.body() != null && rh.body().getData() != null) {
                    historial = rh.body().getData();
                }
                callback.onResult(Resource.success(new DetalleAsiento(r.body().getData(), historial)));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /**
     * Deep link de una notificación (reto R4): ubica el asiento por su id de servidor. Si aún no
     * está en Room (por ejemplo, una Consulta recién registrada por otro usuario) lo descarga.
     */
    public void resolverDeepLink(int idServidor, @NonNull ResultCallback<DestinoDeepLink> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            AsientoEntity local = asientoDao.obtenerPorIdServidor(idServidor);
            String codigoRemoto = null;
            if (local == null) {
                try {
                    Response<ApiResponse<AsientoResponse>> r = api.getAsiento(idServidor).execute();
                    if (!r.isSuccessful() || r.body() == null || r.body().getData() == null) {
                        callback.onResult(Resource.error(r.isSuccessful()
                                ? ApiErrorMapper.desdeCuerpo(r.code(), r.body())
                                : ApiErrorMapper.desdeRespuesta(r)));
                        return;
                    }
                    actualizarCache(r.body().getData());
                    codigoRemoto = r.body().getData().obraCodigo;
                    local = asientoDao.obtenerPorIdServidor(idServidor);
                } catch (IOException e) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
                    return;
                }
            }
            if (local == null) {
                callback.onResult(Resource.error(new AppError(AppError.Tipo.NO_ENCONTRADO, 404, null, null)));
                return;
            }
            pe.edu.usat.sitelog.data.model.ObraEntity obra = obraDao.obtenerObra(local.getIdObra());
            String codigo = obra != null ? obra.getCodigoContrato() : (codigoRemoto != null ? codigoRemoto : "");
            callback.onResult(Resource.success(new DestinoDeepLink(local.getIdObra(), codigo, local.getLocalId())));
        });
    }

    /** Ejecuta observar / absolver / conformidad. El servidor valida la transición (409 si no procede). */
    public void ejecutarAccion(int idServidor, @NonNull AccionAsiento accion, @Nullable String texto,
                               @NonNull ResultCallback<AsientoResponse> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            ComentarioRequest body = new ComentarioRequest(texto != null ? texto.trim() : null);
            Call<ApiResponse<AsientoResponse>> call;
            switch (accion) {
                case OBSERVAR: call = api.observar(idServidor, body); break;
                case ABSOLVER: call = api.absolver(idServidor, body); break;
                case CONFORMIDAD: call = api.conformidad(idServidor, body); break;
                default:
                    callback.onResult(Resource.error(new AppError(AppError.Tipo.DESCONOCIDO, -1, null, null)));
                    return;
            }
            try {
                Response<ApiResponse<AsientoResponse>> r = call.execute();
                if (!r.isSuccessful()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeRespuesta(r)));
                    return;
                }
                if (r.body() == null || r.body().getData() == null) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeCuerpo(r.code(), r.body())));
                    return;
                }
                actualizarCache(r.body().getData());
                callback.onResult(Resource.success(r.body().getData()));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    private void actualizarCache(AsientoResponse remoto) {
        AsientoEntity local = asientoDao.obtenerPorIdServidor(remoto.id);
        if (local == null) {
            asientoDao.insertar(AsientoMapper.aEntity(remoto));
        } else {
            AsientoMapper.copiarDelServidor(remoto, local);
            asientoDao.actualizar(local);
        }
    }

    // ------------------------------------------------------------------
    // Tipos de resultado
    // ------------------------------------------------------------------

    /** Filtros de la lista de asientos (Módulo 2). Todos opcionales. */
    public static final class FiltroAsientos {
        @Nullable public final pe.edu.usat.sitelog.data.model.TipoAsiento tipo;
        @Nullable public final EstadoAsiento estado;
        public final boolean soloPlazoVencido;
        @Nullable public final Long desde;
        @Nullable public final Long hasta;

        public FiltroAsientos(@Nullable pe.edu.usat.sitelog.data.model.TipoAsiento tipo, @Nullable EstadoAsiento estado,
                              boolean soloPlazoVencido, @Nullable Long desde, @Nullable Long hasta) {
            this.tipo = tipo;
            this.estado = estado;
            this.soloPlazoVencido = soloPlazoVencido;
            this.desde = desde;
            this.hasta = hasta;
        }

        public static FiltroAsientos ninguno() {
            return new FiltroAsientos(null, null, false, null, null);
        }

        public boolean estaActivo() {
            return tipo != null || estado != null || soloPlazoVencido || desde != null || hasta != null;
        }
    }

    /** Resultado de guardar/confirmar un borrador. */
    public static final class ResultadoGuardado {
        @Nullable public final AsientoConEnvio asiento;
        public final boolean confirmado;

        ResultadoGuardado(@Nullable AsientoConEnvio asiento, boolean confirmado) {
            this.asiento = asiento;
            this.confirmado = confirmado;
        }
    }

    /** Pantallas a abrir para un deep link: detalle de la obra y, encima, el del asiento. */
    public static final class DestinoDeepLink {
        public final int idObra;
        @NonNull public final String codigoObra;
        public final long asientoLocalId;

        DestinoDeepLink(int idObra, @NonNull String codigoObra, long asientoLocalId) {
            this.idObra = idObra;
            this.codigoObra = codigoObra;
            this.asientoLocalId = asientoLocalId;
        }
    }

        /** Resultado de reenviar un uuid_operacion ya registrado (prueba de idempotencia R1). */
    public static final class PruebaIdempotencia {
        public final int httpCode;
        public final int idDevuelto;
        @Nullable public final Integer correlativoDevuelto;
        public final int idOriginal;
        @Nullable public final Integer correlativoOriginal;

        PruebaIdempotencia(int httpCode, int idDevuelto, @Nullable Integer correlativoDevuelto,
                           int idOriginal, @Nullable Integer correlativoOriginal) {
            this.httpCode = httpCode;
            this.idDevuelto = idDevuelto;
            this.correlativoDevuelto = correlativoDevuelto;
            this.idOriginal = idOriginal;
            this.correlativoOriginal = correlativoOriginal;
        }

        /** Sin duplicado: el servidor devolvió el MISMO asiento. */
        public boolean sinDuplicado() {
            return idDevuelto == idOriginal;
        }
    }

    /** Detalle remoto: asiento con respuestas y vínculos, más su historial. */
    public static final class DetalleAsiento {
        @NonNull public final AsientoResponse asiento;
        @NonNull public final List<HistorialResponse> historial;

        DetalleAsiento(@NonNull AsientoResponse asiento, @NonNull List<HistorialResponse> historial) {
            this.asiento = asiento;
            this.historial = historial;
        }
    }
}
