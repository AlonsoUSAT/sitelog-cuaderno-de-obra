package pe.edu.usat.sitelog.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.local.relation.IncidenciaConEnvio;

@Dao
public abstract class IncidenciaDao {

    /** Incidencias de un asiento: primero las locales (pendientes), luego las del servidor. */
    @Transaction
    @Query("SELECT i.*, o.estadoSync AS estadoSync, o.ultimoError AS ultimoError "
            + "FROM incidencias i LEFT JOIN operaciones_pendientes o ON o.incidenciaLocalId = i.localId "
            + "WHERE i.idAsientoServidor = :idAsientoServidor "
            + "ORDER BY (i.idServidor IS NULL) DESC, COALESCE(i.fechaRegistro, i.fechaCaptura) DESC")
    public abstract LiveData<List<IncidenciaConEnvio>> observarDeAsiento(int idAsientoServidor);

    @Query("SELECT * FROM incidencias WHERE localId = :localId LIMIT 1")
    public abstract IncidenciaEntity obtener(long localId);

    @Query("SELECT * FROM incidencias WHERE idServidor = :idServidor LIMIT 1")
    public abstract IncidenciaEntity obtenerPorIdServidor(int idServidor);

    @Query("SELECT * FROM incidencias WHERE uuidOperacion = :uuid LIMIT 1")
    public abstract IncidenciaEntity obtenerPorUuid(String uuid);

    @Insert
    public abstract long insertar(IncidenciaEntity incidencia);

    @Update
    public abstract void actualizar(IncidenciaEntity incidencia);

    /** Solo se borra una incidencia local (las del servidor no se eliminan). */
    @Query("DELETE FROM incidencias WHERE localId = :localId AND idServidor IS NULL")
    public abstract int eliminarLocal(long localId);

    @Query("DELETE FROM incidencias WHERE idAsientoServidor = :idAsiento AND idServidor IS NOT NULL "
            + "AND idServidor NOT IN (:idsVigentes)")
    abstract void eliminarDelServidorExcepto(int idAsiento, List<Integer> idsVigentes);

    /**
     * Fusiona las incidencias que devuelve GET /asientos/{id}. Una incidencia enviada desde este
     * dispositivo se reconoce por su uuid_operacion y conserva su fila (y su foto local).
     */
    @Transaction
    public void sincronizarDesdeServidor(int idAsiento, List<IncidenciaEntity> remotas) {
        List<Integer> ids = new ArrayList<>();
        for (IncidenciaEntity remota : remotas) {
            if (remota.getIdServidor() == null) continue;
            ids.add(remota.getIdServidor());
            IncidenciaEntity local = obtenerPorIdServidor(remota.getIdServidor());
            if (local == null && remota.getUuidOperacion() != null) {
                local = obtenerPorUuid(remota.getUuidOperacion());
            }
            if (local == null) {
                insertar(remota);
            } else {
                remota.setLocalId(local.getLocalId());
                remota.setRutaFotoLocal(local.getRutaFotoLocal());
                actualizar(remota);
            }
        }
        eliminarDelServidorExcepto(idAsiento, ids);
    }
}
