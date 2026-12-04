package pe.edu.usat.sitelog.data.local.relation;

import androidx.annotation.Nullable;

/**
 * Asiento abierto (REGISTRADO u OBSERVADO) con el código de su obra, para la pestaña «Pendientes»,
 * que junta asientos de todas las obras asignadas. Solo lectura: no es una tabla.
 */
public class PendienteConObra extends AsientoConEnvio {

    @Nullable
    public String codigoObra;

    /** Hay un asiento REGISTRADO o CERRADO que lo subsana (lo referencia). */
    public boolean tieneSubsanacion;
}
