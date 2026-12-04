package pe.edu.usat.sitelog.data.remote.error;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/**
 * Error de datos normalizado según su naturaleza (según su naturaleza:
 * 400, 401, 403, 404, 409, 422, 500 y timeout se tratan por separado).
 */
public final class AppError {

    public enum Tipo {
        SIN_CONEXION(R.string.error_sin_conexion),
        TIMEOUT(R.string.error_timeout),
        SOLICITUD_INVALIDA(R.string.error_400),
        NO_AUTORIZADO(R.string.error_401),
        PROHIBIDO(R.string.error_403),
        NO_ENCONTRADO(R.string.error_404),
        CONFLICTO(R.string.error_409),
        VALIDACION(R.string.error_422),
        SERVIDOR(R.string.error_500),
        DESCONOCIDO(R.string.error_desconocido);

        @StringRes
        public final int mensajePorDefecto;

        Tipo(@StringRes int mensajePorDefecto) {
            this.mensajePorDefecto = mensajePorDefecto;
        }
    }

    @NonNull
    public final Tipo tipo;
    /** Código HTTP, o -1 si la petición no llegó al servidor. */
    public final int httpCode;
    /** Mensaje legible enviado por la API en el campo {@code error}, si existe. */
    @Nullable
    public final String mensajeServidor;
    /** Código opcional enviado por la API (p. ej. {@code PRECISION_INSUFICIENTE}). */
    @Nullable
    public final String codigoServidor;

    public AppError(@NonNull Tipo tipo, int httpCode,
                    @Nullable String mensajeServidor, @Nullable String codigoServidor) {
        this.tipo = tipo;
        this.httpCode = httpCode;
        this.mensajeServidor = mensajeServidor;
        this.codigoServidor = codigoServidor;
    }

    /** {@code true} si el fallo es de conectividad y conviene mostrar la caché local. */
    public boolean esDeConectividad() {
        return tipo == Tipo.SIN_CONEXION || tipo == Tipo.TIMEOUT;
    }

    /** {@code true} si el error es temporal y la operación puede reintentarse (5xx, timeout, red). */
    public boolean esReintentable() {
        return esDeConectividad() || tipo == Tipo.SERVIDOR;
    }
}
