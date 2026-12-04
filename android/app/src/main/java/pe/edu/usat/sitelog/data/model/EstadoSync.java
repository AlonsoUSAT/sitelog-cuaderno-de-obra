package pe.edu.usat.sitelog.data.model;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/**
 * Estado de sincronización de una operación en Room (sección 7.2). No es un estado del asiento.
 */
public enum EstadoSync {

    /** Confirmada por el autor y en cola; se reintenta ante errores temporales (5xx, timeout, sin red). */
    PENDIENTE(R.string.sync_pendiente),
    /** El servidor la registró: el asiento ya tiene id, correlativo y estado REGISTRADO. */
    SINCRONIZADO(R.string.sync_sincronizado),
    /** Rechazo definitivo (4xx): el borrador vuelve a ser editable y se informa la causa. */
    RECHAZADO(R.string.sync_rechazado);

    @StringRes
    private final int etiqueta;

    EstadoSync(@StringRes int etiqueta) {
        this.etiqueta = etiqueta;
    }

    @StringRes
    public int getEtiqueta() {
        return etiqueta;
    }

    @Nullable
    public static EstadoSync desde(@Nullable String valor) {
        if (valor == null) return null;
        try {
            return valueOf(valor);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
