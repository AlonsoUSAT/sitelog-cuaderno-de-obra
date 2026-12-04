package pe.edu.usat.sitelog.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

import pe.edu.usat.sitelog.data.model.OperacionPendienteEntity;

@Dao
public interface OperacionPendienteDao {

    @Insert
    long insertar(OperacionPendienteEntity operacion);

    @Update
    void actualizar(OperacionPendienteEntity operacion);

    @Query("SELECT * FROM operaciones_pendientes WHERE asientoLocalId = :asientoLocalId "
            + "AND tipoOperacion = 'CREAR_ASIENTO' LIMIT 1")
    OperacionPendienteEntity obtenerPorAsiento(long asientoLocalId);

    @Query("SELECT * FROM operaciones_pendientes WHERE incidenciaLocalId = :incidenciaLocalId LIMIT 1")
    OperacionPendienteEntity obtenerPorIncidencia(long incidenciaLocalId);

    /** Cola en el orden en que el autor confirmó cada envío (Módulo 6). */
    @Query("SELECT * FROM operaciones_pendientes WHERE estadoSync = 'PENDIENTE' ORDER BY fechaCreacion ASC")
    List<OperacionPendienteEntity> obtenerPendientesEnOrden();

    @Query("SELECT COUNT(*) FROM operaciones_pendientes WHERE estadoSync = 'PENDIENTE'")
    LiveData<Integer> observarCantidadPendientes();

    @Query("SELECT COUNT(*) FROM operaciones_pendientes WHERE estadoSync = 'PENDIENTE'")
    int contarPendientes();

    @Query("SELECT COUNT(*) FROM operaciones_pendientes WHERE estadoSync = 'PENDIENTE' AND idObra = :idObra")
    LiveData<Integer> observarCantidadPendientesDeObra(int idObra);
}
