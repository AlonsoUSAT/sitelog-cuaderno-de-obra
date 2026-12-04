package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class ObraResponse {
    @SerializedName("id")
    private int id;

    @SerializedName("codigo_contrato")
    private String codigoContrato;

    @SerializedName("nombre")
    private String nombre;

    @SerializedName("lat_referencia")
    private double latReferencia;

    @SerializedName("lon_referencia")
    private double lonReferencia;

    @SerializedName("ultimo_correlativo")
    private int ultimoCorrelativo;

    @SerializedName("plazo_absolucion_dias")
    private int plazoAbsolucionDias;

    @SerializedName("estado")
    private String estado;

    @SerializedName("id_residente")
    private Integer idResidente;

    @SerializedName("residente_nombre")
    private String residenteNombre;

    @SerializedName("id_supervisor")
    private Integer idSupervisor;

    @SerializedName("supervisor_nombre")
    private String supervisorNombre;

    @SerializedName("id_administrador")
    private Integer idAdministrador;

    @SerializedName("administrador_nombre")
    private String administradorNombre;

    /** null en respuestas antiguas: se interpreta como vigente. */
    @SerializedName("asignacion_vigente")
    private Boolean asignacionVigente;

    @SerializedName("asignacion_fin")
    private String asignacionFin;

    @SerializedName("frentes")
    private List<FrenteResponse> frentes;

    @SerializedName("resumen")
    private ResumenMetricas resumen;

    /** Solo en GET /obras/{id}: cambios de estado con su motivo, del más reciente al más antiguo. */
    @SerializedName("historial_estados")
    private List<CambioEstadoResponse> historialEstados;

    public static class ResumenMetricas {
        @SerializedName("total_asientos")
        private int totalAsientos;

        @SerializedName("registrados")
        private int registrados;

        @SerializedName("observados")
        private int observados;

        @SerializedName("cerrados")
        private int cerrados;

        @SerializedName("consultas_sin_absolver")
        private int consultasSinAbsolver;

        @SerializedName("plazo_vencido")
        private int plazosVencidos;

        @SerializedName("incidencias_abiertas")
        private int incidenciasAbiertas;

        public int getTotalAsientos() { return totalAsientos; }
        public int getRegistrados() { return registrados; }
        public int getObservados() { return observados; }
        public int getCerrados() { return cerrados; }
        public int getConsultasSinAbsolver() { return consultasSinAbsolver; }
        public int getPlazosVencidos() { return plazosVencidos; }
        public int getIncidenciasAbiertas() { return incidenciasAbiertas; }
    }

    public int getId() { return id; }
    public String getCodigoContrato() { return codigoContrato; }
    public String getNombre() { return nombre; }
    public double getLatReferencia() { return latReferencia; }
    public double getLonReferencia() { return lonReferencia; }
    public int getUltimoCorrelativo() { return ultimoCorrelativo; }
    public int getPlazoAbsolucionDias() { return plazoAbsolucionDias; }
    public String getEstado() { return estado; }
    public Integer getIdResidente() { return idResidente; }
    public String getResidenteNombre() { return residenteNombre; }
    public Integer getIdSupervisor() { return idSupervisor; }
    public String getSupervisorNombre() { return supervisorNombre; }
    public List<FrenteResponse> getFrentes() { return frentes; }
    public List<CambioEstadoResponse> getHistorialEstados() { return historialEstados; }
    public Integer getIdAdministrador() { return idAdministrador; }
    public String getAdministradorNombre() { return administradorNombre; }
    public boolean isAsignacionVigente() { return asignacionVigente == null || asignacionVigente; }
    public String getAsignacionFin() { return asignacionFin; }
    public ResumenMetricas getResumen() { return resumen; }
}
