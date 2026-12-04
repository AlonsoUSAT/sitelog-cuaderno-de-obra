package pe.edu.usat.sitelog.data.local.relation;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Embedded;

import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.model.EstadoSync;

/** Incidencia junto con el estado de su operación de envío (LEFT JOIN). */
public class IncidenciaConEnvio {

    @Embedded
    @NonNull
    public IncidenciaEntity incidencia = new IncidenciaEntity();

    @Nullable public String estadoSync;
    @Nullable public String ultimoError;

    @Nullable
    public EstadoSync getEstadoSync() {
        return EstadoSync.desde(estadoSync);
    }

    /** Aún no existe en el servidor (pendiente o rechazada). */
    public boolean esLocal() {
        return incidencia.getIdServidor() == null;
    }
}
