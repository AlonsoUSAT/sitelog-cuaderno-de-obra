package pe.edu.usat.sitelog.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/** Catálogo de incidencias técnicas (Módulo 4). Valores idénticos a CATALOGO_TIPOS_INCIDENCIA. */
public enum TipoIncidencia {

    RETRASO_PROVEEDOR("Retraso de proveedor", R.string.incidencia_tipo_retraso),
    VICIO_OCULTO("Vicio oculto", R.string.incidencia_tipo_vicio),
    CLIMA_ADVERSO("Clima adverso", R.string.incidencia_tipo_clima),
    INTERFERENCIA_TERCEROS("Interferencia de terceros", R.string.incidencia_tipo_terceros),
    OTRO("Otro", R.string.incidencia_tipo_otro);

    private final String valorApi;
    @StringRes private final int etiqueta;

    TipoIncidencia(String valorApi, @StringRes int etiqueta) {
        this.valorApi = valorApi;
        this.etiqueta = etiqueta;
    }

    @NonNull public String getValorApi() { return valorApi; }

    @StringRes public int getEtiqueta() { return etiqueta; }

    @Nullable
    public static TipoIncidencia desdeApi(@Nullable String valor) {
        if (valor == null) return null;
        for (TipoIncidencia t : values()) {
            if (t.valorApi.equalsIgnoreCase(valor.trim())) return t;
        }
        return null;
    }
}
