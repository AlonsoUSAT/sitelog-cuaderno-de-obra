package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

/** Fila de historial_cambios (solo inserción en el servidor). */
public class HistorialResponse {

    @SerializedName("id") public int id;
    @SerializedName("estado_anterior") public String estadoAnterior;
    @SerializedName("estado_nuevo") public String estadoNuevo;
    @SerializedName("comentario") public String comentario;
    @SerializedName("usuario_nombre") public String usuarioNombre;
    @SerializedName("fecha") public String fecha;
}
