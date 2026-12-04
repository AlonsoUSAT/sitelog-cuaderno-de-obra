package pe.edu.usat.sitelog.data.model;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Caché local de una obra asignada al usuario (Módulo 5).
 * Incluye el resumen de asientos que devuelve {@code GET /obras}.
 */
@Entity(tableName = "obras")
public class ObraEntity {
    @PrimaryKey
    private int id;
    private String codigoContrato;
    private String nombre;
    private double latReferencia;
    private double lonReferencia;
    private int ultimoCorrelativo;
    private int plazoAbsolucionDias;
    private String estado;
    private Integer idResidente;
    private String residenteNombre;
    private Integer idSupervisor;
    private String supervisorNombre;
    private Integer idAdministrador;
    private String administradorNombre;
    /**
     * true si el usuario es hoy el responsable de la obra (puede registrar y responder);
     * false si es una obra en la que estuvo antes y solo puede consultar.
     */
    @ColumnInfo(defaultValue = "1")
    private boolean asignacionVigente = true;
    /** Fecha (ISO) en que terminó la asignación del usuario, para las obras anteriores. */
    private String asignacionFin;

    // Métricas y contadores cacheados
    private int totalAsientos;
    private int registrados;
    private int observados;
    private int cerrados;
    private int consultasSinAbsolver;
    private int plazosVencidos;
    private int incidenciasAbiertas;
    private int frentesActivos;

    public ObraEntity() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getCodigoContrato() { return codigoContrato; }
    public void setCodigoContrato(String codigoContrato) { this.codigoContrato = codigoContrato; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public double getLatReferencia() { return latReferencia; }
    public void setLatReferencia(double latReferencia) { this.latReferencia = latReferencia; }

    public double getLonReferencia() { return lonReferencia; }
    public void setLonReferencia(double lonReferencia) { this.lonReferencia = lonReferencia; }

    public int getUltimoCorrelativo() { return ultimoCorrelativo; }
    public void setUltimoCorrelativo(int ultimoCorrelativo) { this.ultimoCorrelativo = ultimoCorrelativo; }

    public int getPlazoAbsolucionDias() { return plazoAbsolucionDias; }
    public void setPlazoAbsolucionDias(int plazoAbsolucionDias) { this.plazoAbsolucionDias = plazoAbsolucionDias; }

    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }

    public Integer getIdResidente() { return idResidente; }
    public void setIdResidente(Integer idResidente) { this.idResidente = idResidente; }

    public String getResidenteNombre() { return residenteNombre; }
    public void setResidenteNombre(String residenteNombre) { this.residenteNombre = residenteNombre; }

    public Integer getIdSupervisor() { return idSupervisor; }
    public void setIdSupervisor(Integer idSupervisor) { this.idSupervisor = idSupervisor; }

    public String getSupervisorNombre() { return supervisorNombre; }
    public void setSupervisorNombre(String supervisorNombre) { this.supervisorNombre = supervisorNombre; }

    public Integer getIdAdministrador() { return idAdministrador; }
    public void setIdAdministrador(Integer idAdministrador) { this.idAdministrador = idAdministrador; }

    public String getAdministradorNombre() { return administradorNombre; }
    public void setAdministradorNombre(String administradorNombre) { this.administradorNombre = administradorNombre; }

    public boolean isAsignacionVigente() { return asignacionVigente; }
    public void setAsignacionVigente(boolean asignacionVigente) { this.asignacionVigente = asignacionVigente; }

    public String getAsignacionFin() { return asignacionFin; }
    public void setAsignacionFin(String asignacionFin) { this.asignacionFin = asignacionFin; }

    public int getTotalAsientos() { return totalAsientos; }
    public void setTotalAsientos(int totalAsientos) { this.totalAsientos = totalAsientos; }

    public int getRegistrados() { return registrados; }
    public void setRegistrados(int registrados) { this.registrados = registrados; }

    public int getObservados() { return observados; }
    public void setObservados(int observados) { this.observados = observados; }

    public int getCerrados() { return cerrados; }
    public void setCerrados(int cerrados) { this.cerrados = cerrados; }

    public int getConsultasSinAbsolver() { return consultasSinAbsolver; }
    public void setConsultasSinAbsolver(int consultasSinAbsolver) { this.consultasSinAbsolver = consultasSinAbsolver; }

    public int getPlazosVencidos() { return plazosVencidos; }
    public void setPlazosVencidos(int plazosVencidos) { this.plazosVencidos = plazosVencidos; }

    public int getIncidenciasAbiertas() { return incidenciasAbiertas; }
    public void setIncidenciasAbiertas(int incidenciasAbiertas) { this.incidenciasAbiertas = incidenciasAbiertas; }

    public int getFrentesActivos() { return frentesActivos; }
    public void setFrentesActivos(int frentesActivos) { this.frentesActivos = frentesActivos; }
}
