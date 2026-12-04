package pe.edu.usat.sitelog.data.local.dao;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.local.relation.ConteoAsientos;
import pe.edu.usat.sitelog.data.local.relation.PendienteConObra;

@Dao
public abstract class AsientoDao {

    private static final String SELECT_CON_ENVIO =
            "SELECT a.*, o.estadoSync AS estadoSync, o.ultimoError AS ultimoError "
                    + "FROM asientos a LEFT JOIN operaciones_pendientes o "
                    + "ON o.asientoLocalId = a.localId AND o.tipoOperacion = 'CREAR_ASIENTO' ";

    /**
     * Lista cronológica de una obra con filtros opcionales (Módulo 2). Se filtra en Room para
     * que funcione igual sin conexión. «Plazo vencido» se calcula con {@code ahora}: no es un estado.
     * Primero los borradores (S/N), luego los registrados del correlativo más alto al más bajo.
     */
    @Transaction
    @Query(SELECT_CON_ENVIO
            + "WHERE a.idObra = :idObra "
            + "AND (:tipo IS NULL OR a.tipo = :tipo) "
            + "AND (:estado IS NULL OR a.estado = :estado) "
            + "AND (:soloVencidos = 0 OR (a.fechaLimiteAbsolucion IS NOT NULL "
            + "     AND a.fechaLimiteAbsolucion < :ahora AND a.estado IN ('REGISTRADO', 'OBSERVADO'))) "
            + "AND (:desde IS NULL OR COALESCE(a.fechaRegistro, a.fechaCaptura) >= :desde) "
            + "AND (:hasta IS NULL OR COALESCE(a.fechaRegistro, a.fechaCaptura) <= :hasta) "
            + "ORDER BY (a.numeroCorrelativo IS NULL) DESC, a.numeroCorrelativo DESC, a.fechaCaptura DESC")
    public abstract LiveData<List<AsientoConEnvio>> observarAsientos(
            int idObra, @Nullable String tipo, @Nullable String estado, boolean soloVencidos,
            long ahora, @Nullable Long desde, @Nullable Long hasta);

    /**
     * Pestaña «Pendientes»: asientos abiertos (REGISTRADO u OBSERVADO) de las obras asignadas que
     * están en caché. Qué requiere acción de cada rol se decide en ClasificadorPendientes.
     */
    @Transaction
    @Query("SELECT a.*, o.estadoSync AS estadoSync, o.ultimoError AS ultimoError, "
            + "ob.codigoContrato AS codigoObra, "
            // ¿Ya existe su subsanación (registrada o cerrada)? Así un observado subsanado no figura
            // «por subsanar» para el Residente y sí «por absolver» para el Supervisor.
            + "EXISTS (SELECT 1 FROM asientos s WHERE s.idAsientoReferencia = a.idServidor "
            + "        AND s.estado IN ('REGISTRADO', 'CERRADO')) AS tieneSubsanacion "
            + "FROM asientos a "
            + "INNER JOIN obras ob ON ob.id = a.idObra "
            + "LEFT JOIN operaciones_pendientes o "
            + "ON o.asientoLocalId = a.localId AND o.tipoOperacion = 'CREAR_ASIENTO' "
            + "WHERE a.estado IN ('REGISTRADO', 'OBSERVADO') AND ob.asignacionVigente = 1")
    public abstract LiveData<List<PendienteConObra>> observarAsientosAbiertos();

    @Transaction
    @Query(SELECT_CON_ENVIO + "WHERE a.localId = :localId LIMIT 1")
    public abstract LiveData<AsientoConEnvio> observarAsiento(long localId);

    /**
     * Resumen de la cabecera de la obra contado en Room: siempre coincide con la lista (también sin
     * conexión y justo después de registrar o cerrar un asiento). Los borradores (sin id) no cuentan.
     */
    @Query("SELECT COALESCE(SUM(estado = 'REGISTRADO'), 0) AS registrados, "
            + "COALESCE(SUM(estado = 'OBSERVADO'), 0) AS observados, "
            + "COALESCE(SUM(estado = 'CERRADO'), 0) AS cerrados "
            + "FROM asientos WHERE idObra = :idObra AND idServidor IS NOT NULL")
    public abstract LiveData<ConteoAsientos> observarConteo(int idObra);

    @Transaction
    @Query(SELECT_CON_ENVIO + "WHERE a.localId = :localId LIMIT 1")
    public abstract AsientoConEnvio obtenerConEnvio(long localId);

    @Query("SELECT * FROM asientos WHERE localId = :localId LIMIT 1")
    public abstract AsientoEntity obtener(long localId);

    @Query("SELECT * FROM asientos WHERE idServidor = :idServidor LIMIT 1")
    public abstract AsientoEntity obtenerPorIdServidor(int idServidor);

    @Query("SELECT * FROM asientos WHERE idServidor = :idServidor LIMIT 1")
    public abstract LiveData<AsientoEntity> observarPorIdServidor(int idServidor);

    @Query("SELECT * FROM asientos WHERE uuidOperacion = :uuid LIMIT 1")
    public abstract AsientoEntity obtenerPorUuid(String uuid);

    /** Asientos ya registrados que pueden citarse como referencia (subsanación o corrección). */
    @Query("SELECT * FROM asientos WHERE idObra = :idObra AND idServidor IS NOT NULL "
            + "ORDER BY numeroCorrelativo DESC")
    public abstract LiveData<List<AsientoEntity>> observarReferenciables(int idObra);

    /**
     * Trabajo que aún no existe en el servidor (asientos BORRADOR e incidencias locales):
     * se perdería al cerrar sesión.
     */
    @Query("SELECT (SELECT COUNT(*) FROM asientos WHERE estado = 'BORRADOR') "
            + "+ (SELECT COUNT(*) FROM incidencias WHERE idServidor IS NULL)")
    public abstract LiveData<Integer> observarCantidadSinEnviar();

    @Insert
    public abstract long insertar(AsientoEntity asiento);

    @Update
    public abstract void actualizar(AsientoEntity asiento);

    @Query("DELETE FROM asientos WHERE localId = :localId AND estado = 'BORRADOR'")
    public abstract int eliminarBorrador(long localId);

    @Query("DELETE FROM asientos WHERE idObra = :idObra AND idServidor IS NOT NULL "
            + "AND idServidor NOT IN (:idsVigentes)")
    abstract void eliminarRegistradosExcepto(int idObra, List<Integer> idsVigentes);

    /**
     * Fusiona la lista del servidor con la caché local en una transacción. Un asiento enviado
     * desde este dispositivo se reconoce por su {@code uuidOperacion} y conserva su fila local.
     */
    @Transaction
    public void sincronizarDesdeServidor(int idObra, List<AsientoEntity> remotos) {
        List<Integer> ids = new ArrayList<>();
        for (AsientoEntity remoto : remotos) {
            if (remoto.getIdServidor() == null) continue;
            ids.add(remoto.getIdServidor());

            AsientoEntity local = obtenerPorIdServidor(remoto.getIdServidor());
            if (local == null && remoto.getUuidOperacion() != null) {
                local = obtenerPorUuid(remoto.getUuidOperacion());
            }
            if (local == null) {
                insertar(remoto);
            } else {
                remoto.setLocalId(local.getLocalId());
                actualizar(remoto);
            }
        }
        eliminarRegistradosExcepto(idObra, ids);
    }
}
