package pe.edu.usat.sitelog.data.remote.dto.request;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de las transiciones observar, absolver y conformidad.
 * El servidor acepta el texto en {@code comentario} o en {@code descripcion}.
 */
public class ComentarioRequest {

    @SerializedName("comentario") public final String comentario;
    @SerializedName("descripcion") public final String descripcion;

    public ComentarioRequest(String texto) {
        this.comentario = texto;
        this.descripcion = texto;
    }
}
