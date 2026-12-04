package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.EnumMap;
import java.util.Map;

import pe.edu.usat.sitelog.R;

/**
 * Validación local de los formularios del Administrador («Nueva obra» y «Agregar frente») antes de
 * llamar a la API. Las mismas reglas las vuelve a aplicar el servidor (422 / 409).
 */
public final class ValidadorObra {

    public static final double RADIO_MIN = 10.0;
    public static final double RADIO_MAX = 500.0;
    public static final int PLAZO_MIN = 1;
    public static final int PLAZO_MAX = 60;

    public enum Campo { CODIGO, NOMBRE, PLAZO, LATITUD, LONGITUD, RADIO }

    private ValidadorObra() {
    }

    /** Errores por campo (vacío si todo es válido). */
    @NonNull
    public static Map<Campo, Integer> validarObra(@Nullable String codigo, @Nullable String nombre,
                                                 @Nullable String plazo, @Nullable String lat,
                                                 @Nullable String lon) {
        Map<Campo, Integer> errores = new EnumMap<>(Campo.class);
        if (vacio(codigo)) errores.put(Campo.CODIGO, R.string.obra_error_codigo);
        else if (!ReglasTexto.codigoObraValido(codigo)) errores.put(Campo.CODIGO, R.string.obra_error_codigo_formato);
        if (vacio(nombre)) errores.put(Campo.NOMBRE, R.string.obra_error_nombre);
        else if (!ReglasTexto.largoEntre(nombre, ReglasTexto.NOMBRE_OBRA_MIN, ReglasTexto.NOMBRE_OBRA_MAX)) {
            errores.put(Campo.NOMBRE, R.string.obra_error_nombre_largo);
        }
        Double dias = numero(plazo);
        if (dias == null || dias != Math.floor(dias) || dias < PLAZO_MIN || dias > PLAZO_MAX) {
            errores.put(Campo.PLAZO, R.string.obra_error_plazo);
        }
        validarCoordenadas(lat, lon, errores);
        return errores;
    }

    @NonNull
    public static Map<Campo, Integer> validarFrente(@Nullable String nombre, @Nullable String radio,
                                                   @Nullable String lat, @Nullable String lon) {
        Map<Campo, Integer> errores = new EnumMap<>(Campo.class);
        if (vacio(nombre)) errores.put(Campo.NOMBRE, R.string.frente_error_nombre);
        else if (!ReglasTexto.largoEntre(nombre, ReglasTexto.NOMBRE_FRENTE_MIN, ReglasTexto.NOMBRE_FRENTE_MAX)) {
            errores.put(Campo.NOMBRE, R.string.frente_error_nombre_largo);
        }
        Double r = numero(radio);
        if (r == null || r < RADIO_MIN || r > RADIO_MAX) errores.put(Campo.RADIO, R.string.frente_error_radio);
        validarCoordenadas(lat, lon, errores);
        return errores;
    }

    private static void validarCoordenadas(@Nullable String lat, @Nullable String lon,
                                           @NonNull Map<Campo, Integer> errores) {
        Double la = numero(lat);
        if (la == null || la < -90 || la > 90) errores.put(Campo.LATITUD, R.string.obra_error_latitud);
        Double lo = numero(lon);
        if (lo == null || lo < -180 || lo > 180) errores.put(Campo.LONGITUD, R.string.obra_error_longitud);
    }

    /** Acepta coma o punto decimal. */
    @Nullable
    public static Double numero(@Nullable String texto) {
        if (vacio(texto)) return null;
        try {
            return Double.parseDouble(texto.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean vacio(@Nullable String s) {
        return s == null || s.trim().isEmpty();
    }
}
