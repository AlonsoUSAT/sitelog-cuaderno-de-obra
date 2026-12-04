package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Asiento tal como lo serializa el backend ({@code AsientoCuaderno.to_dict}). Fechas ISO UTC. */
public class AsientoResponse {

    @SerializedName("id") public int id;
    @SerializedName("uuid_operacion") public String uuidOperacion;
    @SerializedName("id_obra") public int idObra;
    @SerializedName("obra_codigo") public String obraCodigo;
    @SerializedName("id_frente") public int idFrente;
    @SerializedName("frente_nombre") public String frenteNombre;
    @SerializedName("numero_correlativo") public Integer numeroCorrelativo;
    @SerializedName("tipo") public String tipo;
    @SerializedName("titulo") public String titulo;
    @SerializedName("descripcion") public String descripcion;
    @SerializedName("id_asiento_referencia") public Integer idAsientoReferencia;
    @SerializedName("lat_registro") public Double latRegistro;
    @SerializedName("lon_registro") public Double lonRegistro;
    @SerializedName("precision_m") public Double precisionM;
    @SerializedName("fecha_captura") public String fechaCaptura;
    @SerializedName("fecha_registro") public String fechaRegistro;
    @SerializedName("fecha_limite_absolucion") public String fechaLimiteAbsolucion;
    @SerializedName("plazo_vencido") public boolean plazoVencido;
    @SerializedName("estado") public String estado;
    @SerializedName("tipo_cierre") public String tipoCierre;
    @SerializedName("fecha_formalizacion") public String fechaFormalizacion;
    @SerializedName("hash_contenido") public String hashContenido;
    @SerializedName("token_verificacion") public String tokenVerificacion;
    @SerializedName("id_usuario") public int idUsuario;
    @SerializedName("usuario_nombre") public String usuarioNombre;

    // Solo en GET /asientos/{id}
    @SerializedName("respuestas") public List<RespuestaResponse> respuestas;
    @SerializedName("asientos_vinculados") public List<AsientoVinculadoResponse> asientosVinculados;
    @SerializedName("incidencias") public List<IncidenciaResponse> incidencias;
}
