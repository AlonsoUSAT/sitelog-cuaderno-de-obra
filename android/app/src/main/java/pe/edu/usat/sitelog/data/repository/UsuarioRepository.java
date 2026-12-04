package pe.edu.usat.sitelog.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.dto.request.EstadoUsuarioRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.UsuarioRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.util.AppExecutors;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;
import retrofit2.Call;
import retrofit2.Response;

/**
 * Cuentas de usuario (solo Administrador). Es una función en línea: las cuentas viven en el servidor
 * y no se guardan en Room (sin red, la pantalla muestra el error con «Reintentar»).
 */
public class UsuarioRepository {

    private final ApiService api;
    private final AppExecutors executors;
    private final SessionManager sesion;

    public UsuarioRepository(@NonNull Context context) {
        this.api = RetrofitClient.getApiService(context);
        this.executors = AppExecutors.getInstance();
        this.sesion = SessionManager.getInstance(context);
    }

    /** GET /usuarios. */
    public void listar(@NonNull ResultCallback<List<UsuarioResponse>> callback) {
        ejecutar(api.getUsuarios(), callback, Collections.emptyList());
    }

    /** POST /usuarios. */
    public void crear(@NonNull UsuarioRequest request, @NonNull ResultCallback<UsuarioResponse> callback) {
        ejecutar(api.crearUsuario(request), callback, null);
    }

    /** PUT /usuarios/{id}/estado. */
    public void cambiarEstado(int idUsuario, boolean activo, @NonNull ResultCallback<UsuarioResponse> callback) {
        ejecutar(api.cambiarEstadoUsuario(idUsuario, new EstadoUsuarioRequest(activo)), callback, null);
    }

    /**
     * PUT /usuarios/{id}: nombre, colegiatura, correo, rol y, si se envía, la contraseña. Si es la propia
     * cuenta, también actualiza la sesión para que Perfil y la barra superior muestren los datos nuevos.
     */
    public void actualizar(int idUsuario, @NonNull UsuarioRequest request,
                           @NonNull ResultCallback<UsuarioResponse> callback) {
        ejecutar(api.actualizarUsuario(idUsuario, request), r -> {
            if (r.status == Resource.Status.SUCCESS && r.data != null && r.data.id == sesion.getUserId()) {
                sesion.actualizarDatosUsuario(r.data.nombre, r.data.correo, r.data.colegiatura);
            }
            callback.onResult(r);
        }, null);
    }

    /** DELETE /usuarios/{id}: solo cuentas sin registros (si no, 409 USUARIO_CON_REGISTROS). */
    public void eliminar(int idUsuario, @NonNull ResultCallback<Object> callback) {
        ejecutar(api.eliminarUsuario(idUsuario), callback, null);
    }

    private <T> void ejecutar(@NonNull Call<ApiResponse<T>> llamada, @NonNull ResultCallback<T> callback,
                              @Nullable T vacio) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<T>> r = llamada.execute();
                AppError error = errorDe(r);
                if (error != null) {
                    callback.onResult(Resource.error(error));
                    return;
                }
                T datos = r.body() != null ? r.body().getData() : null;
                callback.onResult(Resource.success(datos != null ? datos : vacio));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    @Nullable
    private static AppError errorDe(@NonNull Response<? extends ApiResponse<?>> r) {
        if (!r.isSuccessful()) return ApiErrorMapper.desdeRespuesta(r);
        ApiResponse<?> cuerpo = r.body();
        if (cuerpo == null || !cuerpo.isStatus()) return ApiErrorMapper.desdeCuerpo(r.code(), cuerpo);
        return null;
    }
}
