package pe.edu.usat.sitelog.data.local.relation;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Embedded;

import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.EstadoSync;

/**
 * Asiento junto con el estado de su operación de envío (LEFT JOIN con operaciones_pendientes).
 */
public class AsientoConEnvio {

    @Embedded
    @NonNull
    public AsientoEntity asiento = new AsientoEntity();

    /** {@code null} si el borrador aún no se confirmó o si el asiento vino del servidor. */
    @Nullable
    public String estadoSync;

    @Nullable
    public String ultimoError;

    @Nullable
    public EstadoSync getEstadoSync() {
        return EstadoSync.desde(estadoSync);
    }

    /**
     * Solo se edita un BORRADOR que no esté en la cola de envío (sección 5.1):
     * nunca confirmado, o rechazado definitivamente por el servidor.
     */
    public boolean esEditable() {
        EstadoSync sync = getEstadoSync();
        return asiento.esBorrador() && (sync == null || sync == EstadoSync.RECHAZADO);
    }

    public boolean estaEnCola() {
        return asiento.esBorrador() && getEstadoSync() == EstadoSync.PENDIENTE;
    }

    @Nullable
    public EstadoAsiento getEstado() {
        return EstadoAsiento.desdeApi(asiento.getEstado());
    }
}
