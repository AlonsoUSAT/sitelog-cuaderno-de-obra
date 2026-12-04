package pe.edu.usat.sitelog.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/**
 * Roles oficiales del sistema.
 * {@link #valorApi} coincide exactamente con la columna {@code usuarios.rol} del backend.
 */
public enum Rol {

    RESIDENTE("Residente", R.string.rol_residente),
    SUPERVISOR("Supervisor", R.string.rol_supervisor),
    ADMINISTRADOR("Administrador", R.string.rol_administrador);

    private final String valorApi;
    @StringRes
    private final int etiqueta;

    Rol(String valorApi, @StringRes int etiqueta) {
        this.valorApi = valorApi;
        this.etiqueta = etiqueta;
    }

    @NonNull
    public String getValorApi() {
        return valorApi;
    }

    @StringRes
    public int getEtiqueta() {
        return etiqueta;
    }

    /** Convierte el valor recibido de la API; devuelve {@code null} si no es un rol conocido. */
    @Nullable
    public static Rol desdeApi(@Nullable String valor) {
        if (valor == null) return null;
        for (Rol rol : values()) {
            if (rol.valorApi.equalsIgnoreCase(valor.trim())) {
                return rol;
            }
        }
        return null;
    }
}
