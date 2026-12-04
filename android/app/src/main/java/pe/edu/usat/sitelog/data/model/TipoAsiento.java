package pe.edu.usat.sitelog.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/**
 * Tipos de asiento y el rol autorizado para crearlos.
 */
public enum TipoAsiento {

    CONSULTA("Consulta", R.string.tipo_consulta, Rol.RESIDENTE),
    NOTIFICACION("Notificación", R.string.tipo_notificacion, Rol.RESIDENTE),
    SOLICITUD_MODIFICACION("Solicitud de modificación", R.string.tipo_solicitud_modificacion, Rol.RESIDENTE),
    INSTRUCCION("Instrucción", R.string.tipo_instruccion, Rol.SUPERVISOR);

    private final String valorApi;
    @StringRes
    private final int etiqueta;
    private final Rol rolAutor;

    TipoAsiento(String valorApi, @StringRes int etiqueta, Rol rolAutor) {
        this.valorApi = valorApi;
        this.etiqueta = etiqueta;
        this.rolAutor = rolAutor;
    }

    @NonNull
    public String getValorApi() {
        return valorApi;
    }

    @StringRes
    public int getEtiqueta() {
        return etiqueta;
    }

    public boolean puedeSerCreadoPor(@Nullable Rol rol) {
        return rol == rolAutor;
    }

    @Nullable
    public static TipoAsiento desdeApi(@Nullable String valor) {
        if (valor == null) return null;
        for (TipoAsiento tipo : values()) {
            if (tipo.valorApi.equalsIgnoreCase(valor.trim())) {
                return tipo;
            }
        }
        return null;
    }
}
