package pe.edu.usat.sitelog.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;


/**
 * Asiento del Cuaderno de Obra guardado en Room (Módulo 5).
 *
 * <p>Convive en la misma tabla:</p>
 * <ul>
 *   <li><b>BORRADOR</b>: creado en el dispositivo; {@code idServidor} y {@code numeroCorrelativo}
 *       son {@code null} hasta que el servidor lo registre (sección 7).</li>
 *   <li><b>REGISTRADO / OBSERVADO / CERRADO</b>: copia en caché de lo que devuelve la API.</li>
 * </ul>
 *
 * <p>No tiene llave foránea a {@code obras}: así un refresco de la caché de obras nunca
 * borra en cascada borradores que aún no se enviaron. Las fechas se guardan en epoch (ms, UTC).</p>
 */
@Entity(
        tableName = "asientos",
        indices = {
                @Index(value = "uuidOperacion", unique = true),
                @Index(value = "idServidor", unique = true),
                @Index("idObra")
        }
)
public class AsientoEntity {

    @PrimaryKey(autoGenerate = true)
    private long localId;

    /** UUID v4 generado en el dispositivo al crear el borrador (idempotencia). */
    @Nullable
    private String uuidOperacion;
    @Nullable
    private Integer idServidor;
    private int idObra;
    private int idFrente;
    @Nullable
    private String frenteNombre;
    /** Asignado solo por el servidor; {@code null} mientras sea BORRADOR («S/N»). */
    @Nullable
    private Integer numeroCorrelativo;
    @NonNull
    private String tipo = "";
    @NonNull
    private String titulo = "";
    @NonNull
    private String descripcion = "";
    @Nullable
    private Integer idAsientoReferencia;

    @Nullable
    private Double latRegistro;
    @Nullable
    private Double lonRegistro;
    @Nullable
    private Double precisionM;
    private boolean esMock;
    /** Momento en que el GPS tomó la lectura (epoch ms). */
    @Nullable
    private Long timestampUbicacion;

    /** Fecha del dispositivo al redactar/confirmar (informativa). */
    private long fechaCaptura;
    /** Fecha oficial del servidor. */
    @Nullable
    private Long fechaRegistro;
    @Nullable
    private Long fechaLimiteAbsolucion;

    @NonNull
    private String estado = EstadoAsiento.BORRADOR.name();
    @Nullable
    private String tipoCierre;
    @Nullable
    private Long fechaFormalizacion;
    @Nullable
    private String tokenVerificacion;
    @Nullable
    private String hashContenido;

    private int idUsuario;
    @Nullable
    private String usuarioNombre;

    public AsientoEntity() {
    }

    public boolean esBorrador() {
        return EstadoAsiento.BORRADOR.name().equals(estado);
    }

    public long getLocalId() { return localId; }
    public void setLocalId(long localId) { this.localId = localId; }

    @Nullable public String getUuidOperacion() { return uuidOperacion; }
    public void setUuidOperacion(@Nullable String uuidOperacion) { this.uuidOperacion = uuidOperacion; }

    @Nullable public Integer getIdServidor() { return idServidor; }
    public void setIdServidor(@Nullable Integer idServidor) { this.idServidor = idServidor; }

    public int getIdObra() { return idObra; }
    public void setIdObra(int idObra) { this.idObra = idObra; }

    public int getIdFrente() { return idFrente; }
    public void setIdFrente(int idFrente) { this.idFrente = idFrente; }

    @Nullable public String getFrenteNombre() { return frenteNombre; }
    public void setFrenteNombre(@Nullable String frenteNombre) { this.frenteNombre = frenteNombre; }

    @Nullable public Integer getNumeroCorrelativo() { return numeroCorrelativo; }
    public void setNumeroCorrelativo(@Nullable Integer numeroCorrelativo) { this.numeroCorrelativo = numeroCorrelativo; }

    @NonNull public String getTipo() { return tipo; }
    public void setTipo(@NonNull String tipo) { this.tipo = tipo; }

    @NonNull public String getTitulo() { return titulo; }
    public void setTitulo(@NonNull String titulo) { this.titulo = titulo; }

    @NonNull public String getDescripcion() { return descripcion; }
    public void setDescripcion(@NonNull String descripcion) { this.descripcion = descripcion; }

    @Nullable public Integer getIdAsientoReferencia() { return idAsientoReferencia; }
    public void setIdAsientoReferencia(@Nullable Integer idAsientoReferencia) { this.idAsientoReferencia = idAsientoReferencia; }

    @Nullable public Double getLatRegistro() { return latRegistro; }
    public void setLatRegistro(@Nullable Double latRegistro) { this.latRegistro = latRegistro; }

    @Nullable public Double getLonRegistro() { return lonRegistro; }
    public void setLonRegistro(@Nullable Double lonRegistro) { this.lonRegistro = lonRegistro; }

    @Nullable public Double getPrecisionM() { return precisionM; }
    public void setPrecisionM(@Nullable Double precisionM) { this.precisionM = precisionM; }

    public boolean isEsMock() { return esMock; }
    public void setEsMock(boolean esMock) { this.esMock = esMock; }

    @Nullable public Long getTimestampUbicacion() { return timestampUbicacion; }
    public void setTimestampUbicacion(@Nullable Long timestampUbicacion) { this.timestampUbicacion = timestampUbicacion; }

    public long getFechaCaptura() { return fechaCaptura; }
    public void setFechaCaptura(long fechaCaptura) { this.fechaCaptura = fechaCaptura; }

    @Nullable public Long getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(@Nullable Long fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    @Nullable public Long getFechaLimiteAbsolucion() { return fechaLimiteAbsolucion; }
    public void setFechaLimiteAbsolucion(@Nullable Long fechaLimiteAbsolucion) { this.fechaLimiteAbsolucion = fechaLimiteAbsolucion; }

    @NonNull public String getEstado() { return estado; }
    public void setEstado(@NonNull String estado) { this.estado = estado; }

    @Nullable public String getTipoCierre() { return tipoCierre; }
    public void setTipoCierre(@Nullable String tipoCierre) { this.tipoCierre = tipoCierre; }

    @Nullable public Long getFechaFormalizacion() { return fechaFormalizacion; }
    public void setFechaFormalizacion(@Nullable Long fechaFormalizacion) { this.fechaFormalizacion = fechaFormalizacion; }

    @Nullable public String getTokenVerificacion() { return tokenVerificacion; }
    public void setTokenVerificacion(@Nullable String tokenVerificacion) { this.tokenVerificacion = tokenVerificacion; }

    @Nullable public String getHashContenido() { return hashContenido; }
    public void setHashContenido(@Nullable String hashContenido) { this.hashContenido = hashContenido; }

    public int getIdUsuario() { return idUsuario; }
    public void setIdUsuario(int idUsuario) { this.idUsuario = idUsuario; }

    @Nullable public String getUsuarioNombre() { return usuarioNombre; }
    public void setUsuarioNombre(@Nullable String usuarioNombre) { this.usuarioNombre = usuarioNombre; }
}
