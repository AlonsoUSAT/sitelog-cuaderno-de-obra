package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

/** Asiento que referencia al actual (por ejemplo, una subsanación). */
public class AsientoVinculadoResponse {

    @SerializedName("id") public int id;
    @SerializedName("numero_correlativo") public Integer numeroCorrelativo;
    @SerializedName("tipo") public String tipo;
    @SerializedName("titulo") public String titulo;
    @SerializedName("estado") public String estado;
}
