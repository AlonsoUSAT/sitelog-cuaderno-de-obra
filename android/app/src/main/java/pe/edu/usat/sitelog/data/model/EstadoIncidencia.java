package pe.edu.usat.sitelog.data.model;

import androidx.annotation.ColorRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/**
 * Ciclo propio de la incidencia, independiente del asiento (sección 5.4):
 * ABIERTA → EN_ATENCION → RESUELTA. Solo el Supervisor lo hace avanzar.
 */
public enum EstadoIncidencia {

    ABIERTA(R.string.incidencia_estado_abierta, R.color.plazo_vencido),
    EN_ATENCION(R.string.incidencia_estado_en_atencion, R.color.estado_observado),
    RESUELTA(R.string.incidencia_estado_resuelta, R.color.estado_cerrado);

    @StringRes private final int etiqueta;
    @ColorRes private final int color;

    EstadoIncidencia(@StringRes int etiqueta, @ColorRes int color) {
        this.etiqueta = etiqueta;
        this.color = color;
    }

    @StringRes public int getEtiqueta() { return etiqueta; }

    @ColorRes public int getColor() { return color; }

    /** Única transición permitida desde este estado, o {@code null} si es final. */
    @Nullable
    public EstadoIncidencia siguiente() {
        switch (this) {
            case ABIERTA: return EN_ATENCION;
            case EN_ATENCION: return RESUELTA;
            default: return null;
        }
    }

    @Nullable
    public static EstadoIncidencia desdeApi(@Nullable String valor) {
        if (valor == null) return null;
        try {
            return valueOf(valor.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
