package pe.edu.usat.sitelog.data.remote.dto.request;

import androidx.annotation.NonNull;

import com.google.gson.annotations.SerializedName;

/** Cuerpo de POST /obras/{id}/frentes: nombre y geocerca circular (centro + radio). */
public class FrenteRequest {

    @SerializedName("nombre_sector") public final String nombreSector;
    @SerializedName("latitud") public final double latitud;
    @SerializedName("longitud") public final double longitud;
    @SerializedName("radio_metros") public final double radioMetros;

    public FrenteRequest(@NonNull String nombreSector, double latitud, double longitud, double radioMetros) {
        this.nombreSector = nombreSector;
        this.latitud = latitud;
        this.longitud = longitud;
        this.radioMetros = radioMetros;
    }
}
