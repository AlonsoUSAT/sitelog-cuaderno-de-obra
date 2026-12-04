package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Incidencia técnica tal como la serializa el backend ({@code IncidenciaObra.to_dict}). */
public class IncidenciaResponse {

    @SerializedName("id") public int id;
    @SerializedName("uuid_operacion") public String uuidOperacion;
    @SerializedName("id_asiento") public int idAsiento;
    @SerializedName("tipo_incidencia") public String tipoIncidencia;
    @SerializedName("descripcion") public String descripcion;
    @SerializedName("impacto_contractual") public String impactoContractual;
    /** Impacto que evaluó el Supervisor al resolverla (null si aún no lo evalúa). */
    @SerializedName("impacto_evaluado") public String impactoEvaluado;
    @SerializedName("estado") public String estado;
    @SerializedName("fecha_registro") public String fechaRegistro;
    @SerializedName("id_usuario") public int idUsuario;
    @SerializedName("usuario_nombre") public String usuarioNombre;
    @SerializedName("evidencias") public List<EvidenciaResponse> evidencias;
}
