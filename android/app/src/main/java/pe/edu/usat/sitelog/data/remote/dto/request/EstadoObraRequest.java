package pe.edu.usat.sitelog.data.remote.dto.request;

import androidx.annotation.NonNull;

import com.google.gson.annotations.SerializedName;

/** Cuerpo de PUT /obras/{id}/estado (Administrador): nuevo estado y motivo obligatorio. */
public class EstadoObraRequest {

    @SerializedName("estado") public final String estado;
    @SerializedName("comentario") public final String comentario;

    public EstadoObraRequest(@NonNull String estado, @NonNull String comentario) {
        this.estado = estado;
        this.comentario = comentario;
    }
}
