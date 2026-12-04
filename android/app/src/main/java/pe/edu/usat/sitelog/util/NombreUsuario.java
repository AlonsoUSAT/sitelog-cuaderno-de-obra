package pe.edu.usat.sitelog.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Formato del nombre que se muestra en la barra superior junto al rol. */
public final class NombreUsuario {

    private NombreUsuario() {
    }

    /**
     * Quita un paréntesis al final del nombre, p. ej. «Ing. Carlos Mendoza (Administrador)» → «Ing. Carlos
     * Mendoza». La barra ya muestra el rol a continuación («· Administrador Contractual»), así no se repite.
     */
    @NonNull
    public static String sinRolAlFinal(@Nullable String nombre) {
        if (nombre == null) return "";
        String texto = nombre.trim();
        if (texto.endsWith(")")) {
            int abre = texto.lastIndexOf('(');
            String limpio = abre > 0 ? texto.substring(0, abre).trim() : "";
            if (!limpio.isEmpty()) return limpio;
        }
        return texto;
    }
}
