package pe.edu.usat.sitelog.data.model;

import androidx.annotation.ColorRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/**
 * Ciclo de vida oficial del asiento.
 * Los nombres del enum son exactamente los valores usados en MySQL y en la API.
 *
 * <p>BORRADOR existe solo en Room; nunca se envía como estado al servidor.
 * "Pendiente de envío" y "Plazo vencido" NO son estados del asiento.</p>
 */
public enum EstadoAsiento {

    BORRADOR(R.string.estado_borrador, R.color.estado_borrador),
    REGISTRADO(R.string.estado_registrado, R.color.estado_registrado),
    OBSERVADO(R.string.estado_observado, R.color.estado_observado),
    CERRADO(R.string.estado_cerrado, R.color.estado_cerrado);

    @StringRes
    private final int etiqueta;
    @ColorRes
    private final int color;

    EstadoAsiento(@StringRes int etiqueta, @ColorRes int color) {
        this.etiqueta = etiqueta;
        this.color = color;
    }

    @StringRes
    public int getEtiqueta() {
        return etiqueta;
    }

    @ColorRes
    public int getColor() {
        return color;
    }

    /** Solo BORRADOR permite editar el contenido (sección 5.3). */
    public boolean esEditable() {
        return this == BORRADOR;
    }

    @Nullable
    public static EstadoAsiento desdeApi(@Nullable String valor) {
        if (valor == null) return null;
        try {
            return valueOf(valor.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
