package pe.edu.usat.sitelog.util;

/**
 * Constantes técnicas de la aplicación.
 *
 * <p>La URL del backend NO se define aquí: se lee de {@code local_env.properties}
 * y se expone como {@code BuildConfig.BASE_URL}. Los roles, estados y tipos de asiento
 * viven en los enums del paquete {@code model}.</p>
 */
public final class Constants {

    private Constants() {
    }

    // --- Red ---
    public static final long CONNECT_TIMEOUT_SECONDS = 15;
    public static final long READ_TIMEOUT_SECONDS = 20;
    public static final long WRITE_TIMEOUT_SECONDS = 20;

    // --- Base de datos local ---
    public static final String DATABASE_NAME = "sitelog_local.db";

    // --- SharedPreferences de sesión ---
    public static final String PREF_NAME = "sitelog_session_pref";
    public static final String KEY_TOKEN = "key_jwt_token";
    public static final String KEY_USER_ID = "key_user_id";
    public static final String KEY_USER_NAME = "key_user_name";
    public static final String KEY_USER_EMAIL = "key_user_email";
    public static final String KEY_USER_ROLE = "key_user_role";
    public static final String KEY_USER_COLEGIATURA = "key_user_colegiatura";
    public static final String KEY_FCM_TOKEN = "key_fcm_token";
    public static final String KEY_DUENO_DATOS = "key_dueno_datos_locales";

    // --- Geocerca (sección 8) ---
    public static final double RADIO_GEOCERCA_POR_DEFECTO_M = 50.0;
    public static final long MAX_ANTIGUEDAD_UBICACION_MS = 60_000L;
}
