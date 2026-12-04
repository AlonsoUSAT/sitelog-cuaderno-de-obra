package pe.edu.usat.sitelog.data.remote.dto.request;

import com.google.gson.annotations.SerializedName;

/** Cuerpo de PUT /usuarios/{id}/estado. */
public class EstadoUsuarioRequest {

    @SerializedName("activo") public final boolean activo;

    public EstadoUsuarioRequest(boolean activo) {
        this.activo = activo;
    }
}
