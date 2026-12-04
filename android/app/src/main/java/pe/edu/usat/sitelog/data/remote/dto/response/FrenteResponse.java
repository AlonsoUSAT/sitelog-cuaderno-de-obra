package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

public class FrenteResponse {
    @SerializedName("id")
    private int id;

    @SerializedName("id_obra")
    private int idObra;

    @SerializedName("nombre_sector")
    private String nombreSector;

    @SerializedName("latitud")
    private double latitud;

    @SerializedName("longitud")
    private double longitud;

    @SerializedName("radio_metros")
    private double radioMetros;

    @SerializedName("activo")
    private boolean activo;

    public int getId() { return id; }
    public int getIdObra() { return idObra; }
    public String getNombreSector() { return nombreSector; }
    public double getLatitud() { return latitud; }
    public double getLongitud() { return longitud; }
    public double getRadioMetros() { return radioMetros; }
    public boolean isActivo() { return activo; }
}
