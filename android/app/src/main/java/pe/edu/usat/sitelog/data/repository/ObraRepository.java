package pe.edu.usat.sitelog.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.local.dao.FrenteDao;
import pe.edu.usat.sitelog.data.local.dao.ObraDao;
import pe.edu.usat.sitelog.data.local.database.SiteLogDatabase;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.mapper.ObraMapper;
import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.dto.request.AsignacionRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.EstadoObraRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.FrenteRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.ObraRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.FrenteResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.CambioEstadoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.ObraResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.util.AppExecutors;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Única puerta de acceso a los datos de obras y frentes.
 * La UI observa Room; la API solo actualiza Room (Offline-First).
 */
public class ObraRepository {

    private final ApiService apiService;
    private final ObraDao obraDao;
    private final FrenteDao frenteDao;
    private final AppExecutors executors;

    public ObraRepository(@NonNull Context context) {
        SiteLogDatabase db = SiteLogDatabase.getInstance(context);
        this.apiService = RetrofitClient.getApiService(context);
        this.obraDao = db.obraDao();
        this.frenteDao = db.frenteDao();
        this.executors = AppExecutors.getInstance();
    }

    public LiveData<List<ObraEntity>> observarObras() {
        return obraDao.observarObras();
    }

    public LiveData<ObraEntity> observarObra(int obraId) {
        return obraDao.observarObra(obraId);
    }

    public LiveData<List<FrenteEntity>> observarFrentes(int obraId) {
        return frenteDao.observarFrentesDeObra(obraId);
    }

    /**
     * Descarga las obras asignadas y reemplaza la caché local. Si falla, la caché
     * se conserva intacta y el callback recibe el error tipado.
     */
    public void refrescarObras(@NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());

        apiService.getObras(null, null).enqueue(new Callback<ApiResponse<List<ObraResponse>>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<List<ObraResponse>>> call,
                                   @NonNull Response<ApiResponse<List<ObraResponse>>> response) {
                ApiResponse<List<ObraResponse>> cuerpo = response.body();
                if (!response.isSuccessful()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeRespuesta(response)));
                    return;
                }
                if (cuerpo == null || !cuerpo.isStatus()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeCuerpo(response.code(), cuerpo)));
                    return;
                }
                guardarEnCache(cuerpo.getData(), callback);
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<ObraResponse>>> call, @NonNull Throwable t) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(t)));
            }
        });
    }

    private void guardarEnCache(List<ObraResponse> remotas, ResultCallback<Void> callback) {
        executors.diskIO().execute(() -> {
            List<ObraEntity> obras = new ArrayList<>();
            List<FrenteEntity> frentes = new ArrayList<>();
            if (remotas != null) {
                for (ObraResponse remota : remotas) {
                    obras.add(ObraMapper.aEntity(remota));
                    frentes.addAll(ObraMapper.frentesDe(remota));
                }
            }
            obraDao.reemplazarCache(obras, frentes);
            callback.onResult(Resource.success(null));
        });
    }

    // ------------------------------------------------------------------ Asignación (Módulo 2, Administrador)

    /** Residentes y supervisores activos que el Administrador puede asignar a una obra. */
    public static final class Responsables {
        @NonNull public final List<UsuarioResponse> residentes;
        @NonNull public final List<UsuarioResponse> supervisores;

        public Responsables(@NonNull List<UsuarioResponse> residentes, @NonNull List<UsuarioResponse> supervisores) {
            this.residentes = residentes;
            this.supervisores = supervisores;
        }
    }

    /** GET /usuarios/residentes y GET /usuarios/supervisores. */
    public void cargarResponsables(@NonNull ResultCallback<Responsables> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<List<UsuarioResponse>>> rr = apiService.getResidentes().execute();
                AppError error = errorDe(rr);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                Response<ApiResponse<List<UsuarioResponse>>> rs = apiService.getSupervisores().execute();
                error = errorDe(rs);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                callback.onResult(Resource.success(new Responsables(lista(rr), lista(rs))));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /**
     * PUT /obras/{id}/estado: En ejecución ↔ Paralizada, o Concluida (final). El servidor valida las reglas
     * (motivo obligatorio, sin asientos pendientes para concluir) y luego se refresca Room.
     */
    public void cambiarEstado(int idObra, @NonNull String estado, @NonNull String comentario,
                              @NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<ObraResponse>> r = apiService.cambiarEstadoObra(
                        idObra, new EstadoObraRequest(estado, comentario)).execute();
                AppError error = errorDe(r);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                refrescarObras(refresco -> {
                    if (!refresco.isLoading()) callback.onResult(Resource.success(null));
                });
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /** Cambios de estado de la obra con su motivo (GET /obras/{id} → historial_estados). */
    public void obtenerHistorialEstados(int idObra, @NonNull ResultCallback<List<CambioEstadoResponse>> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<ObraResponse>> r = apiService.getObraDetalle(idObra).execute();
                AppError error = errorDe(r);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                ObraResponse obra = r.body() != null ? r.body().getData() : null;
                List<CambioEstadoResponse> historial = obra != null ? obra.getHistorialEstados() : null;
                callback.onResult(Resource.success(historial != null ? historial : new ArrayList<>()));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /**
     * PUT /obras/{id}/asignacion. El servidor valida el rol de cada usuario; si todo va bien se
     * vuelve a descargar la lista de obras para que Room refleje los nuevos responsables.
     */
    public void asignarResponsables(int idObra, @Nullable Integer idResidente, @Nullable Integer idSupervisor,
                                    @NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<ObraResponse>> r = apiService.asignarResponsables(
                        idObra, new AsignacionRequest(idResidente, idSupervisor)).execute();
                AppError error = errorDe(r);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                // La asignación ya quedó guardada: aunque falle el refresco, se informa éxito.
                refrescarObras(refresco -> {
                    if (!refresco.isLoading()) callback.onResult(Resource.success(null));
                });
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    // ------------------------------------------------------------------ Alta de obras y frentes (Administrador)

    /**
     * POST /obras. El servidor valida el código único y la regla de una obra por persona; si todo va
     * bien se refresca la lista para que Room tenga la obra nueva. Devuelve la obra creada.
     */
    public void crearObra(@NonNull ObraRequest request, @NonNull ResultCallback<ObraResponse> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<ObraResponse>> r = apiService.crearObra(request).execute();
                AppError error = errorDe(r);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                ObraResponse creada = r.body().getData();
                refrescarObras(refresco -> {
                    if (!refresco.isLoading()) callback.onResult(Resource.success(creada));
                });
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /** POST /obras/{id}/frentes y refresco de Room (el frente queda disponible para validar offline). */
    public void crearFrente(int idObra, @NonNull FrenteRequest request, @NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<FrenteResponse>> r = apiService.crearFrente(idObra, request).execute();
                AppError error = errorDe(r);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                refrescarObras(refresco -> {
                    if (!refresco.isLoading()) callback.onResult(Resource.success(null));
                });
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /** Error tipado de la respuesta, o {@code null} si fue correcta. */
    @Nullable
    private static AppError errorDe(@NonNull Response<? extends ApiResponse<?>> r) {
        if (!r.isSuccessful()) return ApiErrorMapper.desdeRespuesta(r);
        ApiResponse<?> cuerpo = r.body();
        if (cuerpo == null || !cuerpo.isStatus()) return ApiErrorMapper.desdeCuerpo(r.code(), cuerpo);
        return null;
    }

    @NonNull
    private static List<UsuarioResponse> lista(@NonNull Response<ApiResponse<List<UsuarioResponse>>> r) {
        List<UsuarioResponse> datos = r.body() != null ? r.body().getData() : null;
        return datos != null ? datos : Collections.emptyList();
    }
}
