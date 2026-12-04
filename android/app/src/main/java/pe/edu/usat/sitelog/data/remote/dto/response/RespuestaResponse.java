package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

/** Absolución, observación o conformidad de un asiento. */
public class RespuestaResponse {

    @SerializedName("id") public int id;
    @SerializedName("usuario_nombre") public String usuarioNombre;
    @SerializedName("tipo_respuesta") public String tipoRespuesta;
    @SerializedName("descripcion") public String descripcion;
    @SerializedName("fecha_respuesta") public String fechaRespuesta;
}
