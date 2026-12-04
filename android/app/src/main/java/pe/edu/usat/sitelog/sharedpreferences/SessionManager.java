package pe.edu.usat.sitelog.sharedpreferences;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.util.Constants;
import pe.edu.usat.sitelog.util.Event;

/**
 * Sesión del usuario autenticado (JWT y datos básicos) en SharedPreferences.
 * También publica el evento de "sesión expirada" cuando la API responde 401.
 */
public final class SessionManager {

    private static volatile SessionManager instance;

    private final SharedPreferences prefs;
    private final MutableLiveData<Event<Boolean>> sesionExpirada = new MutableLiveData<>();

    private SessionManager(@NonNull Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(Constants.PREF_NAME, Context.MODE_PRIVATE);
    }

    public static SessionManager getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (SessionManager.class) {
                if (instance == null) {
                    instance = new SessionManager(context);
                }
            }
        }
        return instance;
    }

    public void guardarSesion(@NonNull String token, int userId, String nombre, String correo,
                              String rol, String colegiatura) {
        prefs.edit()
                .putString(Constants.KEY_TOKEN, token)
                .putInt(Constants.KEY_USER_ID, userId)
                .putString(Constants.KEY_USER_NAME, nombre)
                .putString(Constants.KEY_USER_EMAIL, correo)
                .putString(Constants.KEY_USER_ROLE, rol)
                .putString(Constants.KEY_USER_COLEGIATURA, colegiatura)
                .putInt(Constants.KEY_DUENO_DATOS, userId)
                .apply();
    }

    /**
     * Usuario al que pertenecen los datos guardados en Room (caché, borradores y cola).
     * Se conserva tras un JWT expirado; {@code -1} si no hay datos locales.
     */
    public int getDuenoDatosLocales() {
        return prefs.getInt(Constants.KEY_DUENO_DATOS, -1);
    }

    public void setDuenoDatosLocales(int userId) {
        prefs.edit().putInt(Constants.KEY_DUENO_DATOS, userId).apply();
    }

    public boolean haySesionActiva() {
        String token = getToken();
        return token != null && !token.trim().isEmpty();
    }

    @Nullable
    public String getToken() {
        return prefs.getString(Constants.KEY_TOKEN, null);
    }

    public int getUserId() {
        return prefs.getInt(Constants.KEY_USER_ID, -1);
    }

    @NonNull
    public String getNombre() {
        return prefs.getString(Constants.KEY_USER_NAME, "");
    }

    @NonNull
    public String getCorreo() {
        return prefs.getString(Constants.KEY_USER_EMAIL, "");
    }

    @Nullable
    public Rol getRol() {
        return Rol.desdeApi(prefs.getString(Constants.KEY_USER_ROLE, null));
    }

    @NonNull
    public String getColegiatura() {
        return prefs.getString(Constants.KEY_USER_COLEGIATURA, "");
    }

    /**
     * Actualiza los datos visibles de la cuenta en sesión (nombre, correo y colegiatura) cuando el
     * Administrador edita su propia cuenta: Perfil y la barra superior los leen de aquí, sin volver a iniciar sesión.
     */
    public void actualizarDatosUsuario(@Nullable String nombre, @Nullable String correo, @Nullable String colegiatura) {
        prefs.edit()
                .putString(Constants.KEY_USER_NAME, nombre)
                .putString(Constants.KEY_USER_EMAIL, correo)
                .putString(Constants.KEY_USER_COLEGIATURA, colegiatura)
                .apply();
    }

    public void guardarFcmToken(@Nullable String fcmToken) {
        prefs.edit().putString(Constants.KEY_FCM_TOKEN, fcmToken).apply();
    }

    @Nullable
    public String getFcmToken() {
        return prefs.getString(Constants.KEY_FCM_TOKEN, null);
    }

    /** Elimina credenciales y datos del usuario (el token FCM del dispositivo se conserva). */
    public void cerrarSesion() {
        prefs.edit()
                .remove(Constants.KEY_TOKEN)
                .remove(Constants.KEY_USER_ID)
                .remove(Constants.KEY_USER_NAME)
                .remove(Constants.KEY_USER_EMAIL)
                .remove(Constants.KEY_USER_ROLE)
                .remove(Constants.KEY_USER_COLEGIATURA)
                .apply();
    }

    /** Llamado por el interceptor HTTP cuando el servidor rechaza el JWT (401). */
    public void notificarSesionExpirada() {
        cerrarSesion();
        sesionExpirada.postValue(new Event<>(true));
    }

    public LiveData<Event<Boolean>> getSesionExpirada() {
        return sesionExpirada;
    }
}
