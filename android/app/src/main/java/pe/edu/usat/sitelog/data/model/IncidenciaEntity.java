package pe.edu.usat.sitelog.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Incidencia técnica asociada a un asiento (Módulo 4).
 *
 * <p>Convive la incidencia creada sin conexión (sin {@code idServidor}, con la foto guardada en
 * {@code rutaFotoLocal}) y la copia en caché de las que devuelve el servidor (con sus evidencias
 * serializadas en {@code evidenciasJson}). Su ciclo propio es ABIERTA → EN_ATENCION → RESUELTA;
 * mientras no se envía, {@code estado} es {@code null}.</p>
 */
@Entity(
        tableName = "incidencias",
        indices = {
                @Index(value = "uuidOperacion", unique = true),
                @Index(value = "idServidor", unique = true),
                @Index("idAsientoServidor")
        }
)
public class IncidenciaEntity {

    @PrimaryKey(autoGenerate = true)
    private long localId;
    @Nullable private String uuidOperacion;
    @Nullable private Integer idServidor;
    /** Asiento (ya registrado en el servidor) al que pertenece. */
    private int idAsientoServidor;
    private int idObra;
    @NonNull private String tipoIncidencia = "";
    @NonNull private String descripcion = "";
    @NonNull private String impactoContractual = "";
    @Nullable private String estado;
    private long fechaCaptura;
    @Nullable private Long fechaRegistro;
    private int idUsuario;
    @Nullable private String usuarioNombre;
    /** Foto comprimida en el almacenamiento privado de la app (pendiente de subir). */
    @Nullable private String rutaFotoLocal;
    /** Evidencias del servidor: lista JSON de {id, hash_sha256, tamano_bytes, tipo_mime}. */
    @Nullable private String evidenciasJson;

    public IncidenciaEntity() {
    }

    public long getLocalId() { return localId; }
    public void setLocalId(long localId) { this.localId = localId; }

    @Nullable public String getUuidOperacion() { return uuidOperacion; }
    public void setUuidOperacion(@Nullable String uuidOperacion) { this.uuidOperacion = uuidOperacion; }

    @Nullable public Integer getIdServidor() { return idServidor; }
    public void setIdServidor(@Nullable Integer idServidor) { this.idServidor = idServidor; }

    public int getIdAsientoServidor() { return idAsientoServidor; }
    public void setIdAsientoServidor(int idAsientoServidor) { this.idAsientoServidor = idAsientoServidor; }

    public int getIdObra() { return idObra; }
    public void setIdObra(int idObra) { this.idObra = idObra; }

    @NonNull public String getTipoIncidencia() { return tipoIncidencia; }
    public void setTipoIncidencia(@NonNull String tipoIncidencia) { this.tipoIncidencia = tipoIncidencia; }

    @NonNull public String getDescripcion() { return descripcion; }
    public void setDescripcion(@NonNull String descripcion) { this.descripcion = descripcion; }

    @NonNull public String getImpactoContractual() { return impactoContractual; }
    public void setImpactoContractual(@NonNull String impactoContractual) { this.impactoContractual = impactoContractual; }

    @Nullable public String getEstado() { return estado; }
    public void setEstado(@Nullable String estado) { this.estado = estado; }

    public long getFechaCaptura() { return fechaCaptura; }
    public void setFechaCaptura(long fechaCaptura) { this.fechaCaptura = fechaCaptura; }

    @Nullable public Long getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(@Nullable Long fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    public int getIdUsuario() { return idUsuario; }
    public void setIdUsuario(int idUsuario) { this.idUsuario = idUsuario; }

    @Nullable public String getUsuarioNombre() { return usuarioNombre; }
    public void setUsuarioNombre(@Nullable String usuarioNombre) { this.usuarioNombre = usuarioNombre; }

    @Nullable public String getRutaFotoLocal() { return rutaFotoLocal; }
    public void setRutaFotoLocal(@Nullable String rutaFotoLocal) { this.rutaFotoLocal = rutaFotoLocal; }

    @Nullable public String getEvidenciasJson() { return evidenciasJson; }
    public void setEvidenciasJson(@Nullable String evidenciasJson) { this.evidenciasJson = evidenciasJson; }
}
