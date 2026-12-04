package pe.edu.usat.sitelog.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;


/**
 * Cola de envío al servidor (Módulos 5 y 6). «Pendiente de envío» es el estado de esta
 * operación, NO del asiento ni de la incidencia (sección 5.1).
 *
 * <p>Cada operación apunta a un asiento ({@link #TIPO_CREAR_ASIENTO}) o a una incidencia
 * ({@link #TIPO_CREAR_INCIDENCIA}). Se procesa en orden de {@link #fechaCreacion}; al eliminar el
 * registro local se elimina su operación (CASCADE).</p>
 */
@Entity(
        tableName = "operaciones_pendientes",
        foreignKeys = {
                @ForeignKey(
                        entity = AsientoEntity.class,
                        parentColumns = "localId",
                        childColumns = "asientoLocalId",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(
                        entity = IncidenciaEntity.class,
                        parentColumns = "localId",
                        childColumns = "incidenciaLocalId",
                        onDelete = ForeignKey.CASCADE)
        },
        indices = {
                @Index(value = "uuidOperacion", unique = true),
                @Index("asientoLocalId"),
                @Index(value = "incidenciaLocalId", unique = true)
        }
)
public class OperacionPendienteEntity {

    public static final String TIPO_CREAR_ASIENTO = "CREAR_ASIENTO";
    public static final String TIPO_CREAR_INCIDENCIA = "CREAR_INCIDENCIA";

    @PrimaryKey(autoGenerate = true)
    private long id;
    @NonNull
    private String uuidOperacion = "";
    @NonNull
    private String tipoOperacion = TIPO_CREAR_ASIENTO;
    /** Asiento a registrar (CREAR_ASIENTO). */
    @Nullable
    private Long asientoLocalId;
    /** Incidencia a registrar (CREAR_INCIDENCIA). */
    @Nullable
    private Long incidenciaLocalId;
    private int idObra;
    @NonNull
    private String estadoSync = EstadoSync.PENDIENTE.name();
    private int intentos;
    @Nullable
    private String ultimoError;
    private long fechaCreacion;
    private long fechaActualizacion;

    public OperacionPendienteEntity() {
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    @NonNull public String getUuidOperacion() { return uuidOperacion; }
    public void setUuidOperacion(@NonNull String uuidOperacion) { this.uuidOperacion = uuidOperacion; }

    @NonNull public String getTipoOperacion() { return tipoOperacion; }
    public void setTipoOperacion(@NonNull String tipoOperacion) { this.tipoOperacion = tipoOperacion; }

    @Nullable public Long getAsientoLocalId() { return asientoLocalId; }
    public void setAsientoLocalId(@Nullable Long asientoLocalId) { this.asientoLocalId = asientoLocalId; }

    @Nullable public Long getIncidenciaLocalId() { return incidenciaLocalId; }
    public void setIncidenciaLocalId(@Nullable Long incidenciaLocalId) { this.incidenciaLocalId = incidenciaLocalId; }

    public int getIdObra() { return idObra; }
    public void setIdObra(int idObra) { this.idObra = idObra; }

    @NonNull public String getEstadoSync() { return estadoSync; }
    public void setEstadoSync(@NonNull String estadoSync) { this.estadoSync = estadoSync; }

    public int getIntentos() { return intentos; }
    public void setIntentos(int intentos) { this.intentos = intentos; }

    @Nullable public String getUltimoError() { return ultimoError; }
    public void setUltimoError(@Nullable String ultimoError) { this.ultimoError = ultimoError; }

    public long getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(long fechaCreacion) { this.fechaCreacion = fechaCreacion; }

    public long getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(long fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }
}
