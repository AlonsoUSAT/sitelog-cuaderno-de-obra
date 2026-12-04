package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * ¿El usuario cambió algo en un formulario? Compara los valores con los que se abrió (vacíos al crear,
 * los datos actuales al editar). Los espacios al inicio y al final no cuentan como cambio.
 */
public final class CamposFormulario {

    private CamposFormulario() {
    }

    public static boolean cambiaron(@NonNull String[] iniciales, @NonNull String[] actuales) {
        if (iniciales.length != actuales.length) return true;
        for (int i = 0; i < iniciales.length; i++) {
            if (!limpio(iniciales[i]).equals(limpio(actuales[i]))) return true;
        }
        return false;
    }

    @NonNull
    private static String limpio(@Nullable String valor) {
        return valor == null ? "" : valor.trim();
    }
}
