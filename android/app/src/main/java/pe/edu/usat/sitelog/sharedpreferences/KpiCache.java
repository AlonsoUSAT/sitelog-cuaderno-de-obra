package pe.edu.usat.sitelog.sharedpreferences;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;

import pe.edu.usat.sitelog.data.remote.dto.response.KpisResponse;

/**
 * Última copia de los KPIs contractuales, para mostrar el panel sin conexión (Módulo 5:
 * «si la API falla, la información local sigue disponible»). Se borra al cerrar sesión.
 */
public final class KpiCache {

    private static final String PREFS = "sitelog_kpis_pref";
    private static final String KEY_JSON = "kpis_json";
    private static final String KEY_FECHA = "kpis_fecha";
    private static final Gson GSON = new Gson();

    /** KPIs con la fecha en que se obtuvieron. */
    public static final class Copia {
        @NonNull public final KpisResponse kpis;
        public final long fecha;

        public Copia(@NonNull KpisResponse kpis, long fecha) {
            this.kpis = kpis;
            this.fecha = fecha;
        }
    }

    private static volatile KpiCache instance;
    private final SharedPreferences prefs;

    private KpiCache(@NonNull Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static KpiCache getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (KpiCache.class) {
                if (instance == null) instance = new KpiCache(context);
            }
        }
        return instance;
    }

    public void guardar(@NonNull KpisResponse kpis, long fecha) {
        prefs.edit().putString(KEY_JSON, GSON.toJson(kpis)).putLong(KEY_FECHA, fecha).apply();
    }

    @Nullable
    public Copia leer() {
        String json = prefs.getString(KEY_JSON, null);
        if (json == null) return null;
        try {
            KpisResponse kpis = GSON.fromJson(json, KpisResponse.class);
            return kpis != null ? new Copia(kpis, prefs.getLong(KEY_FECHA, 0)) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    public void limpiar() {
        prefs.edit().clear().apply();
    }
}
