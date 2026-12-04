package pe.edu.usat.sitelog.domain;

import androidx.annotation.Nullable;

import java.util.regex.Pattern;

/**
 * Límites y formatos de los campos de texto. Son los mismos que valida la API (api/utils/validaciones.py),
 * así el usuario ve el error al escribir y el servidor rechaza lo mismo si alguien lo salta.
 */
public final class ReglasTexto {

    public static final int NOMBRE_PERSONA_MIN = 3;
    public static final int NOMBRE_PERSONA_MAX = 120;
    public static final int PASSWORD_MIN = 8;
    public static final int CODIGO_OBRA_MIN = 5;
    public static final int CODIGO_OBRA_MAX = 50;
    public static final int NOMBRE_OBRA_MIN = 5;
    public static final int NOMBRE_OBRA_MAX = 150;
    public static final int NOMBRE_FRENTE_MIN = 3;
    public static final int NOMBRE_FRENTE_MAX = 100;
    public static final int TITULO_MIN = 5;
    public static final int TITULO_MAX = 150;
    public static final int DESCRIPCION_ASIENTO_MIN = 10;
    public static final int DESCRIPCION_ASIENTO_MAX = 2000;
    public static final int DESCRIPCION_INCIDENCIA_MIN = 10;
    public static final int DESCRIPCION_INCIDENCIA_MAX = 1000;
    public static final int COMENTARIO_MIN = 5;
    public static final int COMENTARIO_MAX = 1000;

    private static final Pattern CODIGO_OBRA = Pattern.compile("^[A-Z0-9-]+$");
    private static final String SIMBOLOS_NOMBRE = " .'-()";

    private ReglasTexto() {
    }

    /** Letras (con tildes y ñ), espacios, punto, apóstrofo, guion y paréntesis; al menos 2 letras. */
    public static boolean nombrePersonaValido(@Nullable String nombre) {
        if (nombre == null) return false;
        String n = nombre.trim();
        if (n.length() < NOMBRE_PERSONA_MIN || n.length() > NOMBRE_PERSONA_MAX) return false;
        int letras = 0;
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.isLetter(c)) letras++;
            else if (SIMBOLOS_NOMBRE.indexOf(c) < 0) return false;
        }
        return letras >= 2;
    }

    /** Al menos 8 caracteres, con letras y números, sin espacios al borde. */
    public static boolean passwordValida(@Nullable String clave) {
        if (clave == null || clave.length() < PASSWORD_MIN || !clave.equals(clave.trim())) return false;
        boolean letra = false;
        boolean numero = false;
        for (int i = 0; i < clave.length(); i++) {
            char c = clave.charAt(i);
            if (Character.isLetter(c)) letra = true;
            if (Character.isDigit(c)) numero = true;
        }
        return letra && numero;
    }

    /** De 5 a 50 caracteres: letras, números y guiones (se compara en mayúsculas). */
    public static boolean codigoObraValido(@Nullable String codigo) {
        if (codigo == null) return false;
        String c = codigo.trim().toUpperCase(java.util.Locale.ROOT);
        return c.length() >= CODIGO_OBRA_MIN && c.length() <= CODIGO_OBRA_MAX && CODIGO_OBRA.matcher(c).matches();
    }

    /** Largo (sin espacios al borde) dentro de [min, max]. */
    public static boolean largoEntre(@Nullable String texto, int min, int max) {
        int n = texto == null ? 0 : texto.trim().length();
        return n >= min && n <= max;
    }
}
