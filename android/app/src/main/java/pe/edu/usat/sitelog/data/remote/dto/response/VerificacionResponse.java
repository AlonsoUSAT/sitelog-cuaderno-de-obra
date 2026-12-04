package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;

/**
 * {@code data} de {@code GET /verificar/{token}} (sección 9.3). El texto del veredicto llega en
 * {@code message}; si el token no existe la API responde 404 con {@code codigo = NO_ENCONTRADO}.
 */
public class VerificacionResponse {

    public static final String VALIDO = "VÁLIDO";
    public static final String ALTERADO = "ALTERADO";
    public static final String NO_ENCONTRADO = "NO_ENCONTRADO";

    @SerializedName("resultado") public String resultado;
    @SerializedName("token") public String token;
    @SerializedName("numero_correlativo") public Integer numeroCorrelativo;
    @SerializedName("obra_codigo") public String obraCodigo;
    @SerializedName("tipo") public String tipo;
    @SerializedName("tipo_cierre") public String tipoCierre;
    @SerializedName("fecha_formalizacion") public String fechaFormalizacion;
    @SerializedName("hash_guardado") public String hashGuardado;
    @SerializedName("hash_recalculado") public String hashRecalculado;
    @SerializedName("hash_coincide") public Boolean hashCoincide;
    @SerializedName("sello_coincide") public Boolean selloCoincide;
    /** Documento canónico sellado al cerrar el asiento (para comparar con el papel). */
    @SerializedName("version_sellada") public JsonObject versionSellada;
    @SerializedName("verificado_en") public String verificadoEn;
    /** Se completa con el {@code message} de la respuesta (no viene dentro de {@code data}). */
    public transient String mensaje;
}
