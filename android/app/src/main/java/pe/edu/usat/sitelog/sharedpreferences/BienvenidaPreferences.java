package pe.edu.usat.sitelog.sharedpreferences;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

/**
 * Recuerda si ya se mostró la pantalla de bienvenida. Es del dispositivo, no del usuario: cerrar
 * sesión no la vuelve a mostrar. Solo se reinicia al borrar los datos o reinstalar la app.
 */
public final class BienvenidaPreferences {

    private static final String PREFS = "sitelog_bienvenida";
    private static final String KEY_VISTA = "bienvenida_vista";

    private BienvenidaPreferences() {
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean yaSeMostro(@NonNull Context context) {
        return prefs(context).getBoolean(KEY_VISTA, false);
    }

    public static void marcarMostrada(@NonNull Context context) {
        prefs(context).edit().putBoolean(KEY_VISTA, true).apply();
    }
}
