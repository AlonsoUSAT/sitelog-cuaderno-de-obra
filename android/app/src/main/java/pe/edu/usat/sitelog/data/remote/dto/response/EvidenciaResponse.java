package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

/** Foto de evidencia con la huella SHA-256 calculada por el servidor. */
public class EvidenciaResponse {

    @SerializedName("id") public int id;
    @SerializedName("hash_sha256") public String hashSha256;
    @SerializedName("tipo_mime") public String tipoMime;
    @SerializedName("tamano_bytes") public long tamanoBytes;
    @SerializedName("fecha") public String fecha;
}
