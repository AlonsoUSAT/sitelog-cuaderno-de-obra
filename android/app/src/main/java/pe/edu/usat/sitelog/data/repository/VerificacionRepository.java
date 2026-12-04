package pe.edu.usat.sitelog.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;

import java.io.IOException;

import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.VerificacionResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.util.AppExecutors;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;
import retrofit2.Response;

/**
 * Verificación pública del sello de un asiento cerrado (sección 9.3 / Flujo 4). No requiere sesión:
 * el servidor recalcula hash y sello HMAC y responde VÁLIDO, ALTERADO o NO_ENCONTRADO.
 */
public class VerificacionRepository {

    private final ApiService api;
    private final AppExecutors executors;

    public VerificacionRepository(@NonNull Context context) {
        this.api = RetrofitClient.getApiService(context);
        this.executors = AppExecutors.getInstance();
    }

    public void verificar(@NonNull String token, @NonNull ResultCallback<VerificacionResponse> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                Response<ApiResponse<VerificacionResponse>> r = api.verificar(token).execute();
                ApiResponse<VerificacionResponse> cuerpo = r.body();
                if (r.isSuccessful() && cuerpo != null && cuerpo.getData() != null) {
                    VerificacionResponse v = cuerpo.getData();
                    v.mensaje = cuerpo.getMessage(); // el veredicto legible viaja en "message"
                    callback.onResult(Resource.success(v));
                    return;
                }
                AppError error = r.isSuccessful()
                        ? ApiErrorMapper.desdeCuerpo(r.code(), cuerpo)
                        : ApiErrorMapper.desdeRespuesta(r);
                if (VerificacionResponse.NO_ENCONTRADO.equals(error.codigoServidor)) {
                    // Un 404 NO_ENCONTRADO es un resultado válido de la verificación, no un fallo.
                    VerificacionResponse noEncontrado = new VerificacionResponse();
                    noEncontrado.resultado = VerificacionResponse.NO_ENCONTRADO;
                    noEncontrado.token = token;
                    noEncontrado.mensaje = error.mensajeServidor;
                    callback.onResult(Resource.success(noEncontrado));
                    return;
                }
                callback.onResult(Resource.error(error));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }
}
