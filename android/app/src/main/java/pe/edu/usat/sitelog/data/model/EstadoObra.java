package pe.edu.usat.sitelog.data.model;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import pe.edu.usat.sitelog.R;

/**
 * Estados de una obra tal como los define el backend ({@code ESTADOS_OBRA} en models/obra.py).
 */
public enum EstadoObra {

    EN_EJECUCION("En ejecución", R.color.estado_registrado),
    CON_OBSERVACIONES("Con observaciones", R.color.estado_observado),
    PARALIZADA("Paralizada", R.color.plazo_vencido),
    CONCLUIDA("Concluida", R.color.estado_cerrado);

    private final String valorApi;
    @ColorRes
    private final int color;

    EstadoObra(String valorApi, @ColorRes int color) {
        this.valorApi = valorApi;
        this.color = color;
    }

    @NonNull
    public String getValorApi() {
        return valorApi;
    }

    @ColorRes
    public int getColor() {
        return color;
    }

    @Nullable
    public static EstadoObra desdeApi(@Nullable String valor) {
        if (valor == null) return null;
        for (EstadoObra estado : values()) {
            if (estado.valorApi.equalsIgnoreCase(valor.trim())) {
                return estado;
            }
        }
        return null;
    }
}
