package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

/**
 * {@code data} de {@code GET /supervision/kpis-contractuales} (Supervisor / Administrador).
 * El Supervisor solo ve sus obras; el Administrador, todas.
 */
public class KpisResponse {
    @SerializedName("total_obras") public int totalObras;
    @SerializedName("obras_en_ejecucion") public int obrasEnEjecucion;
    @SerializedName("obras_con_observaciones") public int obrasConObservaciones;
    @SerializedName("obras_paralizadas") public int obrasParalizadas;
    @SerializedName("obras_concluidas") public int obrasConcluidas;
    @SerializedName("total_asientos") public int totalAsientos;
    @SerializedName("asientos_registrados") public int asientosRegistrados;
    @SerializedName("asientos_observados") public int asientosObservados;
    @SerializedName("asientos_cerrados") public int asientosCerrados;
    @SerializedName("consultas_sin_absolver") public int consultasSinAbsolver;
    @SerializedName("plazos_vencidos") public int plazosVencidos;
    @SerializedName("plazos_por_vencer_48h") public int plazosPorVencer48h;
    @SerializedName("incidencias_abiertas") public int incidenciasAbiertas;
    @SerializedName("total_incidencias") public int totalIncidencias;

    // Calculados en la app con otras APIs existentes (no los envía este endpoint). Se guardan junto con
    // la copia del panel para mostrarlos también sin conexión (ver SupervisionRepository).
    /** Supervisor: asientos cerrados con sello en el mes actual ({@code GET /obras/{id}/asientos}). */
    @SerializedName("app_cerrados_mes") public int cerradosEsteMes;
    /** Supervisor: asientos registrados en los últimos 7 días ({@code GET /obras/{id}/asientos}). */
    @SerializedName("app_nuevos_7_dias") public int nuevosUltimos7Dias;
    /** Administrador: Residentes activos sin obra ({@code GET /usuarios/residentes}). */
    @SerializedName("app_residentes_libres") public int residentesLibres;
    /** Administrador: Supervisores activos sin obra ({@code GET /usuarios/supervisores}). */
    @SerializedName("app_supervisores_libres") public int supervisoresLibres;

    /** Obras en marcha: todas las del alcance menos las concluidas. */
    public int obrasActivas() {
        return Math.max(0, totalObras - obrasConcluidas);
    }
}
