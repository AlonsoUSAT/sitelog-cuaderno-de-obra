package pe.edu.usat.sitelog.sharedpreferences;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import pe.edu.usat.sitelog.sync.ResultadoCola;

/**
 * Resultado de la última sincronización (Módulo 6: «el usuario ve el resultado de la última
 * sincronización»). Se guarda en SharedPreferences para que sobreviva al cierre de la app,
 * ya que el envío puede ocurrir en segundo plano con WorkManager.
 */
public final class SyncPreferences {

    private static final String PREFS = "sitelog_sync_pref";
    private static final String KEY_FECHA = "fecha";
    private static final String KEY_ESTADO = "estado";
    private static final String KEY_ENVIADOS = "enviados";
    private static final String KEY_RECHAZADOS = "rechazados";
    private static final String KEY_SEGUNDO_PLANO = "segundo_plano";

    /** Instantánea inmutable de la última sincronización. */
    public static final class UltimaSync {
        public final long fecha;
        @NonNull public final ResultadoCola.Estado estado;
        public final int enviados;
        public final int rechazados;
        /** true si la envió WorkManager (no la acción directa del usuario). */
        public final boolean enSegundoPlano;

        UltimaSync(long fecha, @NonNull ResultadoCola.Estado estado, int enviados, int rechazados,
                   boolean enSegundoPlano) {
            this.fecha = fecha;
            this.estado = estado;
            this.enviados = enviados;
            this.rechazados = rechazados;
            this.enSegundoPlano = enSegundoPlano;
        }
    }

    private static volatile SyncPreferences instance;
    private final SharedPreferences prefs;

    private SyncPreferences(@NonNull Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static SyncPreferences getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (SyncPreferences.class) {
                if (instance == null) instance = new SyncPreferences(context);
            }
        }
        return instance;
    }

    public void registrar(@NonNull ResultadoCola resultado, long fecha, boolean enSegundoPlano) {
        prefs.edit()
                .putLong(KEY_FECHA, fecha)
                .putString(KEY_ESTADO, resultado.estado.name())
                .putInt(KEY_ENVIADOS, resultado.enviados)
                .putInt(KEY_RECHAZADOS, resultado.rechazados)
                .putBoolean(KEY_SEGUNDO_PLANO, enSegundoPlano)
                .apply();
    }

    @Nullable
    public UltimaSync leer() {
        long fecha = prefs.getLong(KEY_FECHA, 0);
        String estado = prefs.getString(KEY_ESTADO, null);
        if (fecha == 0 || estado == null) return null;
        try {
            return new UltimaSync(fecha, ResultadoCola.Estado.valueOf(estado),
                    prefs.getInt(KEY_ENVIADOS, 0), prefs.getInt(KEY_RECHAZADOS, 0),
                    prefs.getBoolean(KEY_SEGUNDO_PLANO, false));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void limpiar() {
        prefs.edit().clear().apply();
    }

    /** LiveData que se actualiza cada vez que se registra una sincronización. */
    public LiveData<UltimaSync> observar() {
        return new LiveData<UltimaSync>() {
            private final SharedPreferences.OnSharedPreferenceChangeListener listener =
                    (p, key) -> postValue(leer());

            @Override
            protected void onActive() {
                setValue(leer());
                prefs.registerOnSharedPreferenceChangeListener(listener);
            }

            @Override
            protected void onInactive() {
                prefs.unregisterOnSharedPreferenceChangeListener(listener);
            }
        };
    }
}
