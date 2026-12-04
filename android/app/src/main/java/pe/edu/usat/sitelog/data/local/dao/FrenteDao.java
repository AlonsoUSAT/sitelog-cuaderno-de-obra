package pe.edu.usat.sitelog.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;

import java.util.List;

import pe.edu.usat.sitelog.data.model.FrenteEntity;

@Dao
public interface FrenteDao {

    @Query("SELECT * FROM frentes_obra WHERE idObra = :obraId AND activo = 1 ORDER BY id ASC")
    LiveData<List<FrenteEntity>> observarFrentesDeObra(int obraId);

    /** Lectura directa para validar la geocerca sin conexión (llamar fuera del hilo principal). */
    @Query("SELECT * FROM frentes_obra WHERE idObra = :obraId AND activo = 1 ORDER BY id ASC")
    List<FrenteEntity> obtenerFrentesDeObra(int obraId);

    @Query("SELECT * FROM frentes_obra WHERE id = :frenteId LIMIT 1")
    FrenteEntity obtenerFrente(int frenteId);
}
