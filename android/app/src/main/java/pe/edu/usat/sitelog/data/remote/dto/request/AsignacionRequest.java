package pe.edu.usat.sitelog.data.remote.dto.request;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/** Cuerpo de PUT /obras/{id}/asignacion (solo Administrador). */
public class AsignacionRequest {

    @SerializedName("id_residente")
    @Nullable
    public final Integer idResidente;

    @SerializedName("id_supervisor")
    @Nullable
    public final Integer idSupervisor;

    public AsignacionRequest(@Nullable Integer idResidente, @Nullable Integer idSupervisor) {
        this.idResidente = idResidente;
        this.idSupervisor = idSupervisor;
    }
}
