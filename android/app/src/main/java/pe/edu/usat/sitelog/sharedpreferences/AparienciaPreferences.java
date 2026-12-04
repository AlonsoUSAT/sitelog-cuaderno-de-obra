package pe.edu.usat.sitelog.sharedpreferences;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Tema elegido en Perfil (Claro / Oscuro / Sistema). Es del dispositivo, no del usuario:
 * se conserva al cerrar sesión. Por defecto sigue el tema del sistema, como antes.
 */
public final class AparienciaPreferences {

    private static final String PREFS = "sitelog_apariencia";
    private static final String KEY_MODO = "modo_noche";

    private AparienciaPreferences() {
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Uno de AppCompatDelegate.MODE_NIGHT_NO / MODE_NIGHT_YES / MODE_NIGHT_FOLLOW_SYSTEM. */
    public static int getModo(@NonNull Context context) {
        return prefs(context).getInt(KEY_MODO, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    /** Guarda y aplica el modo (AppCompat recrea la pantalla si cambia). */
    public static void setModo(@NonNull Context context, int modo) {
        prefs(context).edit().putInt(KEY_MODO, modo).apply();
        AppCompatDelegate.setDefaultNightMode(modo);
    }

    /** Se llama al abrir la app, antes de crear la Activity. */
    public static void aplicar(@NonNull Context context) {
        int modo = getModo(context);
        if (AppCompatDelegate.getDefaultNightMode() != modo) AppCompatDelegate.setDefaultNightMode(modo);
    }
}
