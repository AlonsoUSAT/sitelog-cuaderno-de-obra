package pe.edu.usat.sitelog.data.remote.dto.request;

import com.google.gson.annotations.SerializedName;

/** Cuerpo de {@code POST /asientos} (CONTRATO_API.md 3.3). Fechas en ISO 8601 UTC. */
public class AsientoRequest {

    @SerializedName("uuid_operacion") public final String uuidOperacion;
    @SerializedName("id_obra") public final int idObra;
    @SerializedName("id_frente") public final int idFrente;
    @SerializedName("tipo") public final String tipo;
    @SerializedName("titulo") public final String titulo;
    @SerializedName("descripcion") public final String descripcion;
    @SerializedName("id_asiento_referencia") public final Integer idAsientoReferencia;
    @SerializedName("lat_registro") public final Double latRegistro;
    @SerializedName("lon_registro") public final Double lonRegistro;
    @SerializedName("precision_m") public final Double precisionM;
    @SerializedName("fecha_captura") public final String fechaCaptura;
    @SerializedName("timestamp_ubicacion") public final String timestampUbicacion;
    @SerializedName("es_mock") public final boolean esMock;

    public AsientoRequest(String uuidOperacion, int idObra, int idFrente, String tipo, String titulo,
                          String descripcion, Integer idAsientoReferencia, Double latRegistro,
                          Double lonRegistro, Double precisionM, String fechaCaptura,
                          String timestampUbicacion, boolean esMock) {
        this.uuidOperacion = uuidOperacion;
        this.idObra = idObra;
        this.idFrente = idFrente;
        this.tipo = tipo;
        this.titulo = titulo;
        this.descripcion = descripcion;
        this.idAsientoReferencia = idAsientoReferencia;
        this.latRegistro = latRegistro;
        this.lonRegistro = lonRegistro;
        this.precisionM = precisionM;
        this.fechaCaptura = fechaCaptura;
        this.timestampUbicacion = timestampUbicacion;
        this.esMock = esMock;
    }
}
