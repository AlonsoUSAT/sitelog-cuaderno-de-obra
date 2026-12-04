package pe.edu.usat.sitelog.data.remote.dto.request;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/** Cuerpo de POST /obras (solo Administrador). Residente y Supervisor son opcionales. */
public class ObraRequest {

    @SerializedName("codigo_contrato") public final String codigoContrato;
    @SerializedName("nombre") public final String nombre;
    @SerializedName("lat_referencia") public final double latReferencia;
    @SerializedName("lon_referencia") public final double lonReferencia;
    @SerializedName("plazo_absolucion_dias") public final int plazoAbsolucionDias;
    @SerializedName("estado") public final String estado;
    @SerializedName("id_residente") @Nullable public final Integer idResidente;
    @SerializedName("id_supervisor") @Nullable public final Integer idSupervisor;

    public ObraRequest(@NonNull String codigoContrato, @NonNull String nombre, double latReferencia,
                       double lonReferencia, int plazoAbsolucionDias, @NonNull String estado,
                       @Nullable Integer idResidente, @Nullable Integer idSupervisor) {
        this.codigoContrato = codigoContrato;
        this.nombre = nombre;
        this.latReferencia = latReferencia;
        this.lonReferencia = lonReferencia;
        this.plazoAbsolucionDias = plazoAbsolucionDias;
        this.estado = estado;
        this.idResidente = idResidente;
        this.idSupervisor = idSupervisor;
    }
}
