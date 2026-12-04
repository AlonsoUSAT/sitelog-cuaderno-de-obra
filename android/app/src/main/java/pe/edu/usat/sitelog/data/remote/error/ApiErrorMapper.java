package pe.edu.usat.sitelog.data.remote.error;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;

import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import retrofit2.Response;

/**
 * Traduce respuestas HTTP fallidas y excepciones de red a {@link AppError}.
 * Centraliza el manejo de errores para que ningún repositorio lo repita.
 */
public final class ApiErrorMapper {

    private static final Gson GSON = new Gson();

    private ApiErrorMapper() {
    }

    @NonNull
    public static AppError desdeRespuesta(@NonNull Response<?> response) {
        String mensaje = null;
        String codigo = null;
        try (okhttp3.ResponseBody cuerpo = response.errorBody()) {
            if (cuerpo != null) {
                ApiResponse<?> error = GSON.fromJson(cuerpo.charStream(), ApiResponse.class);
                if (error != null) {
                    mensaje = error.getMessage();
                    codigo = error.getCodigo();
                }
            }
        } catch (Exception ignorado) {
            // El cuerpo no era JSON: se usa el mensaje por defecto del tipo de error.
        }
        return new AppError(tipoPorCodigo(response.code()), response.code(), mensaje, codigo);
    }

    /** Para respuestas 2xx cuyo cuerpo indica {@code success = false}. */
    @NonNull
    public static AppError desdeCuerpo(int httpCode, @Nullable ApiResponse<?> cuerpo) {
        String mensaje = cuerpo != null ? cuerpo.getMessage() : null;
        String codigo = cuerpo != null ? cuerpo.getCodigo() : null;
        return new AppError(AppError.Tipo.DESCONOCIDO, httpCode, mensaje, codigo);
    }

    @NonNull
    public static AppError desdeExcepcion(@NonNull Throwable t) {
        if (t instanceof SocketTimeoutException || t instanceof InterruptedIOException) {
            return new AppError(AppError.Tipo.TIMEOUT, -1, null, null);
        }
        if (t instanceof IOException) {
            return new AppError(AppError.Tipo.SIN_CONEXION, -1, null, null);
        }
        return new AppError(AppError.Tipo.DESCONOCIDO, -1, null, null);
    }

    /**
     * Texto que se muestra al usuario: para errores de negocio (4xx o success=false) se prefiere el mensaje
     * del servidor; para red y 5xx se usa el texto genérico de {@code strings.xml}.
     */
    @NonNull
    public static String mensajeParaUsuario(@NonNull Context context, @NonNull AppError error) {
        boolean usarMensajeServidor = error.mensajeServidor != null
                && !error.mensajeServidor.trim().isEmpty()
                && error.httpCode > 0 && error.httpCode < 500;
        return usarMensajeServidor ? error.mensajeServidor : context.getString(error.tipo.mensajePorDefecto);
    }

    @NonNull
    static AppError.Tipo tipoPorCodigo(int code) {
        switch (code) {
            case 400: return AppError.Tipo.SOLICITUD_INVALIDA;
            case 401: return AppError.Tipo.NO_AUTORIZADO;
            case 403: return AppError.Tipo.PROHIBIDO;
            case 404: return AppError.Tipo.NO_ENCONTRADO;
            case 409: return AppError.Tipo.CONFLICTO;
            case 422: return AppError.Tipo.VALIDACION;
            default:
                return code >= 500 ? AppError.Tipo.SERVIDOR : AppError.Tipo.DESCONOCIDO;
        }
    }
}
