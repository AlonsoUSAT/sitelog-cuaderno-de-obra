package pe.edu.usat.sitelog.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Upsert;

import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.model.ObraEntity;

@Dao
public abstract class ObraDao {

    @Query("SELECT * FROM obras ORDER BY codigoContrato ASC")
    public abstract LiveData<List<ObraEntity>> observarObras();

    @Query("SELECT * FROM obras WHERE id = :obraId LIMIT 1")
    public abstract LiveData<ObraEntity> observarObra(int obraId);

    @Query("SELECT * FROM obras WHERE id = :obraId LIMIT 1")
    public abstract ObraEntity obtenerObra(int obraId);

    /** Ids de las obras en caché (para refrescar los asientos de todas en «Pendientes»). */
    @Query("SELECT id FROM obras")
    public abstract List<Integer> obtenerIds();

    @Upsert
    public abstract void upsertObras(List<ObraEntity> obras);

    @Upsert
    public abstract void upsertFrentes(List<FrenteEntity> frentes);

    @Query("DELETE FROM obras WHERE id NOT IN (:idsVigentes)")
    abstract void eliminarObrasExcepto(List<Integer> idsVigentes);

    @Query("DELETE FROM frentes_obra WHERE idObra IN (:idsObras) AND id NOT IN (:idsVigentes)")
    abstract void eliminarFrentesExcepto(List<Integer> idsObras, List<Integer> idsVigentes);

    @Query("DELETE FROM obras")
    public abstract void eliminarTodo();

    /** Actualiza una obra (GET /obras/{id}) y deja en Room exactamente sus frentes vigentes. */
    @Transaction
    public void actualizarObraYFrentes(ObraEntity obra, List<FrenteEntity> frentes) {
        List<Integer> idsObra = new ArrayList<>();
        idsObra.add(obra.getId());
        List<Integer> idsFrentes = new ArrayList<>();
        for (FrenteEntity frente : frentes) idsFrentes.add(frente.getId());

        List<ObraEntity> obras = new ArrayList<>();
        obras.add(obra);
        upsertObras(obras);
        eliminarFrentesExcepto(idsObra, idsFrentes);
        upsertFrentes(frentes);
    }

    /**
     * Sincroniza la caché con la respuesta del servidor en una sola transacción:
     * actualiza lo recibido y elimina las obras/frentes que ya no están asignados.
     * Se usa upsert (no REPLACE) para no disparar borrados en cascada sobre datos locales.
     */
    @Transaction
    public void reemplazarCache(List<ObraEntity> obras, List<FrenteEntity> frentes) {
        List<Integer> idsObras = new ArrayList<>();
        for (ObraEntity obra : obras) idsObras.add(obra.getId());
        List<Integer> idsFrentes = new ArrayList<>();
        for (FrenteEntity frente : frentes) idsFrentes.add(frente.getId());

        eliminarObrasExcepto(idsObras);
        upsertObras(obras);
        eliminarFrentesExcepto(idsObras, idsFrentes);
        upsertFrentes(frentes);
    }
}
