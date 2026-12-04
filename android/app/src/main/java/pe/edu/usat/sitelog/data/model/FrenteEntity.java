package pe.edu.usat.sitelog.data.model;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Frente de obra con su geocerca circular (centro + radio). Se guarda en Room para
 * validar la regla d + a &lt;= r también sin conexión (sección 8.3).
 */
@Entity(
    tableName = "frentes_obra",
    foreignKeys = @ForeignKey(
        entity = ObraEntity.class,
        parentColumns = "id",
        childColumns = "idObra",
        onDelete = ForeignKey.CASCADE
    ),
    indices = {@Index("idObra")}
)
public class FrenteEntity {
    @PrimaryKey
    private int id;
    private int idObra;
    private String nombreSector;
    private double latitud;
    private double longitud;
    private double radioMetros;
    private boolean activo;

    public FrenteEntity() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getIdObra() { return idObra; }
    public void setIdObra(int idObra) { this.idObra = idObra; }

    public String getNombreSector() { return nombreSector; }
    public void setNombreSector(String nombreSector) { this.nombreSector = nombreSector; }

    public double getLatitud() { return latitud; }
    public void setLatitud(double latitud) { this.latitud = latitud; }

    public double getLongitud() { return longitud; }
    public void setLongitud(double longitud) { this.longitud = longitud; }

    public double getRadioMetros() { return radioMetros; }
    public void setRadioMetros(double radioMetros) { this.radioMetros = radioMetros; }

    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
