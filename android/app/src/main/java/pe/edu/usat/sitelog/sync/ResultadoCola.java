package pe.edu.usat.sitelog.sync;

import androidx.annotation.NonNull;

/** Resultado de procesar la cola de operaciones pendientes (Módulo 6). */
public final class ResultadoCola {

    public enum Estado {
        /** No había nada que enviar. */
        SIN_PENDIENTES,
        /** Se procesó toda la cola (cada operación quedó SINCRONIZADA o RECHAZADA). */
        COMPLETADA,
        /** Sin red o timeout: lo pendiente se reintentará con backoff. */
        SIN_CONEXION,
        /** 5xx, 408 o 429: error temporal del servidor, se reintentará con backoff. */
        ERROR_SERVIDOR,
        /** 401: el JWT expiró; se reanuda tras volver a iniciar sesión. */
        SESION_EXPIRADA
    }

    @NonNull public final Estado estado;
    public final int enviados;
    public final int rechazados;
    public final int pendientesRestantes;

    public ResultadoCola(@NonNull Estado estado, int enviados, int rechazados, int pendientesRestantes) {
        this.estado = estado;
        this.enviados = enviados;
        this.rechazados = rechazados;
        this.pendientesRestantes = pendientesRestantes;
    }

    /** Si conviene que WorkManager vuelva a intentarlo más tarde. */
    public boolean debeReintentar() {
        return estado == Estado.SIN_CONEXION || estado == Estado.ERROR_SERVIDOR;
    }

    /** Si hubo intento real de envío (para registrar «última sincronización»). */
    public boolean huboIntento() {
        return estado != Estado.SIN_PENDIENTES;
    }
}
