package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import pe.edu.usat.sitelog.R;

/** Validación local de «Nuevo usuario» y «Editar usuario» (el servidor aplica las mismas reglas: 422 / 409). */
public final class ValidadorUsuario {

    public static final int PASSWORD_MIN = 8;
    /** Colegiatura (CIP): opcional; si se ingresa, de 6 a 10 caracteres (número y posibles sufijos). */
    public static final int COLEGIATURA_MIN = 6;
    public static final int COLEGIATURA_MAX = 10;
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    /** Letras mayúsculas, números y guion; por ejemplo CIP-245890. */
    private static final Pattern COLEGIATURA = Pattern.compile("^[A-Z0-9-]{" + COLEGIATURA_MIN + "," + COLEGIATURA_MAX + "}$");

    public enum Campo { NOMBRE, CORREO, ROL, COLEGIATURA, PASSWORD }

    private ValidadorUsuario() {
    }

    /** Alta: la contraseña inicial es obligatoria. */
    @NonNull
    public static Map<Campo, Integer> validar(@Nullable String nombre, @Nullable String correo,
                                              @Nullable String rol, @Nullable String password) {
        return validar(nombre, correo, rol, null, password, true);
    }

    /** Edición: con passwordObligatoria = false, una contraseña vacía significa «no cambiarla». */
    @NonNull
    public static Map<Campo, Integer> validar(@Nullable String nombre, @Nullable String correo,
                                              @Nullable String rol, @Nullable String password,
                                              boolean passwordObligatoria) {
        return validar(nombre, correo, rol, null, password, passwordObligatoria);
    }

    /** Formulario completo, incluida la colegiatura (vacía = sin colegiatura). */
    @NonNull
    public static Map<Campo, Integer> validar(@Nullable String nombre, @Nullable String correo,
                                              @Nullable String rol, @Nullable String colegiatura,
                                              @Nullable String password, boolean passwordObligatoria) {
        Map<Campo, Integer> errores = new EnumMap<>(Campo.class);
        if (nombre == null || nombre.trim().isEmpty()) errores.put(Campo.NOMBRE, R.string.usuario_error_nombre);
        else if (!ReglasTexto.nombrePersonaValido(nombre)) errores.put(Campo.NOMBRE, R.string.usuario_error_nombre_formato);
        if (correo == null || !CORREO.matcher(correo.trim()).matches()) {
            errores.put(Campo.CORREO, R.string.usuario_error_correo);
        }
        if (rol == null || rol.trim().isEmpty()) errores.put(Campo.ROL, R.string.usuario_error_rol);
        String cip = normalizarColegiatura(colegiatura);
        if (!cip.isEmpty() && !COLEGIATURA.matcher(cip).matches()) {
            errores.put(Campo.COLEGIATURA, R.string.usuario_error_colegiatura);
        }
        boolean vacia = password == null || password.isEmpty();
        if (vacia && !passwordObligatoria) return errores;
        if (!ReglasTexto.passwordValida(password)) errores.put(Campo.PASSWORD, R.string.usuario_error_password);
        return errores;
    }

    /** Colegiatura tal como se guarda: sin espacios al borde y en mayúsculas («cip-245890» → «CIP-245890»). */
    @NonNull
    public static String normalizarColegiatura(@Nullable String colegiatura) {
        return colegiatura == null ? "" : colegiatura.trim().toUpperCase(Locale.ROOT);
    }
}
