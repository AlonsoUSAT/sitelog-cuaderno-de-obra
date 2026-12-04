package pe.edu.usat.sitelog.data.remote.dto.request;

import com.google.gson.annotations.SerializedName;

/** Cuerpo de {@code PUT /incidencias/{id}/estado}. */
public class EstadoIncidenciaRequest {

    @SerializedName("estado") public final String estado;
    /** Impacto contractual evaluado por el Supervisor (opcional; null no se envía). */
    @SerializedName("impacto_contractual") public final String impactoContractual;

    public EstadoIncidenciaRequest(String estado) {
        this(estado, null);
    }

    public EstadoIncidenciaRequest(String estado, String impactoContractual) {
        this.estado = estado;
        this.impactoContractual = impactoContractual;
    }
}
