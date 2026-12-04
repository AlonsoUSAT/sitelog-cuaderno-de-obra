package pe.edu.usat.sitelog.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import pe.edu.usat.sitelog.data.local.database.SiteLogDatabase;
import pe.edu.usat.sitelog.sharedpreferences.KpiCache;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.sharedpreferences.SyncPreferences;
import pe.edu.usat.sitelog.sharedpreferences.FcmTokenManager;
import pe.edu.usat.sitelog.sync.SyncScheduler;
import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.dto.request.LoginRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.LoginResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.util.AppExecutors;
import pe.edu.usat.sitelog.util.ImagenUtils;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Autenticación JWT y ciclo de vida de la sesión (Módulo 1). */
public class AuthRepository {

    private final Context appContext;
    private final ApiService apiService;
    private final SessionManager sessionManager;

    public AuthRepository(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.apiService = RetrofitClient.getApiService(context);
        this.sessionManager = SessionManager.getInstance(context);
    }

    public void login(@NonNull String correo, @NonNull String password,
                      @NonNull ResultCallback<LoginResponse> callback) {
        callback.onResult(Resource.loading());

        apiService.login(new LoginRequest(correo, password)).enqueue(new Callback<ApiResponse<LoginResponse>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<LoginResponse>> call,
                                   @NonNull Response<ApiResponse<LoginResponse>> response) {
                ApiResponse<LoginResponse> cuerpo = response.body();
                if (!response.isSuccessful()) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeRespuesta(response)));
                    return;
                }
                LoginResponse sesion = cuerpo != null ? cuerpo.getData() : null;
                if (cuerpo == null || !cuerpo.isStatus() || sesion == null || sesion.token == null
                        || sesion.usuario == null) {
                    callback.onResult(Resource.error(ApiErrorMapper.desdeCuerpo(response.code(), cuerpo)));
                    return;
                }
                // En segundo plano: si los datos locales son de otro usuario se borran ANTES de
                // abrir la sesión, para que nadie vea ni envíe borradores ajenos.
                AppExecutors.getInstance().diskIO().execute(() -> {
                    int duenoAnterior = sessionManager.getDuenoDatosLocales();
                    if (duenoAnterior != -1 && duenoAnterior != sesion.usuario.id) {
                        borrarDatosLocales();
                    }
                    sessionManager.guardarSesion(
                            sesion.token,
                            sesion.usuario.id,
                            sesion.usuario.nombre,
                            sesion.usuario.correo,
                            sesion.usuario.rol,
                            sesion.usuario.colegiatura);
                    // Si quedaron asientos pendientes (p. ej. tras un JWT expirado) se reanuda el envío.
                    SyncScheduler.programarSiHayPendientes(appContext);
                    // Módulo 1: al iniciar sesión se registra el token FCM del dispositivo.
                    FcmTokenManager.sincronizar(appContext);
                    callback.onResult(Resource.success(sesion));
                });
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<LoginResponse>> call, @NonNull Throwable t) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(t)));
            }
        });
    }

    /**
     * Cierra la sesión: desasocia el token FCM en el servidor (sin bloquear si no hay red),
     * borra las credenciales y limpia la caché local para que otro usuario no vea datos ajenos.
     */
    public void logout() {
        String token = sessionManager.getToken();
        if (token != null) {
            apiService.desasociarFcmToken("Bearer " + token).enqueue(new Callback<ApiResponse<Void>>() {
                @Override
                public void onResponse(@NonNull Call<ApiResponse<Void>> call,
                                       @NonNull Response<ApiResponse<Void>> response) {
                    // Sin acción: el cierre local ya se realizó.
                }

                @Override
                public void onFailure(@NonNull Call<ApiResponse<Void>> call, @NonNull Throwable t) {
                    // Sin red: el servidor reemplazará el token en el próximo inicio de sesión.
                }
            });
        }
        sessionManager.cerrarSesion();
        AppExecutors.getInstance().diskIO().execute(this::borrarDatosLocales);
    }

    /**
     * JWT expirado (401): solo se borran las credenciales. Los borradores y la cola se conservan
     * para no perder el trabajo del Residente; el envío se reanuda al volver a iniciar sesión.
     */
    public void onSesionExpirada() {
        sessionManager.cerrarSesion();
        SyncScheduler.cancelar(appContext);
    }

    /** Borra caché, borradores, incidencias, fotos locales, cola de envío y estado de sync. Hilo de fondo. */
    private void borrarDatosLocales() {
        SyncScheduler.cancelar(appContext);
        SiteLogDatabase.getInstance(appContext).clearAllTables();
        SyncPreferences.getInstance(appContext).limpiar();
        KpiCache.getInstance(appContext).limpiar();
        ImagenUtils.borrarEvidenciasLocales(appContext);
        sessionManager.setDuenoDatosLocales(-1);
    }

    public boolean haySesionActiva() {
        return sessionManager.haySesionActiva();
    }

    @Nullable
    public Rol getRol() {
        return sessionManager.getRol();
    }

    @NonNull
    public String getNombre() {
        return sessionManager.getNombre();
    }
}
