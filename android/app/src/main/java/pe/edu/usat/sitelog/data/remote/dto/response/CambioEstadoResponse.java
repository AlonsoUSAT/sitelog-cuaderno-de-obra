package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

/** Un cambio de estado de la obra con su motivo (historial_obra; GET /obras/{id} → historial_estados). */
public class CambioEstadoResponse {

    @SerializedName("estado_anterior")
    private String estadoAnterior;

    @SerializedName("estado_nuevo")
    private String estadoNuevo;

    @SerializedName("comentario")
    private String comentario;

    @SerializedName("usuario_nombre")
    private String usuarioNombre;

    @SerializedName("fecha")
    private String fecha;

    public String getEstadoAnterior() { return estadoAnterior; }
    public String getEstadoNuevo() { return estadoNuevo; }
    public String getComentario() { return comentario; }
    public String getUsuarioNombre() { return usuarioNombre; }
    public String getFecha() { return fecha; }
}
