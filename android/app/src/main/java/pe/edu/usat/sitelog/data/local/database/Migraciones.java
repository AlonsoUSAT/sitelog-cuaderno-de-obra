package pe.edu.usat.sitelog.data.local.database;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** Migraciones de esquema de Room. Nunca se modifica una migración ya publicada. */
final class Migraciones {

    private Migraciones() {
    }

    /** v2 → v3: asientos del Cuaderno de Obra y cola de operaciones pendientes. */
    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            // SQL tomado del esquema exportado app/schemas/.../3.json
            db.execSQL("CREATE TABLE IF NOT EXISTS `asientos` (`localId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`uuidOperacion` TEXT, `idServidor` INTEGER, `idObra` INTEGER NOT NULL, `idFrente` INTEGER NOT NULL, "
                    + "`frenteNombre` TEXT, `numeroCorrelativo` INTEGER, `tipo` TEXT NOT NULL, `titulo` TEXT NOT NULL, "
                    + "`descripcion` TEXT NOT NULL, `idAsientoReferencia` INTEGER, `latRegistro` REAL, `lonRegistro` REAL, "
                    + "`precisionM` REAL, `esMock` INTEGER NOT NULL, `timestampUbicacion` INTEGER, `fechaCaptura` INTEGER NOT NULL, "
                    + "`fechaRegistro` INTEGER, `fechaLimiteAbsolucion` INTEGER, `estado` TEXT NOT NULL, `tipoCierre` TEXT, "
                    + "`fechaFormalizacion` INTEGER, `tokenVerificacion` TEXT, `hashContenido` TEXT, "
                    + "`idUsuario` INTEGER NOT NULL, `usuarioNombre` TEXT)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_asientos_uuidOperacion` ON `asientos` (`uuidOperacion`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_asientos_idServidor` ON `asientos` (`idServidor`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_asientos_idObra` ON `asientos` (`idObra`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `operaciones_pendientes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`uuidOperacion` TEXT NOT NULL, `tipoOperacion` TEXT NOT NULL, `asientoLocalId` INTEGER NOT NULL, "
                    + "`idObra` INTEGER NOT NULL, `estadoSync` TEXT NOT NULL, `intentos` INTEGER NOT NULL, `ultimoError` TEXT, "
                    + "`fechaCreacion` INTEGER NOT NULL, `fechaActualizacion` INTEGER NOT NULL, "
                    + "FOREIGN KEY(`asientoLocalId`) REFERENCES `asientos`(`localId`) ON UPDATE NO ACTION ON DELETE CASCADE )");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_operaciones_pendientes_uuidOperacion` "
                    + "ON `operaciones_pendientes` (`uuidOperacion`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_operaciones_pendientes_asientoLocalId` "
                    + "ON `operaciones_pendientes` (`asientoLocalId`)");
        }
    };

    /** v3 → v4: incidencias y cola de envío genérica (asiento o incidencia). */
    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            // SQL tomado del esquema exportado app/schemas/.../4.json
            db.execSQL("CREATE TABLE IF NOT EXISTS `incidencias` (`localId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`uuidOperacion` TEXT, `idServidor` INTEGER, `idAsientoServidor` INTEGER NOT NULL, "
                    + "`idObra` INTEGER NOT NULL, `tipoIncidencia` TEXT NOT NULL, `descripcion` TEXT NOT NULL, "
                    + "`impactoContractual` TEXT NOT NULL, `estado` TEXT, `fechaCaptura` INTEGER NOT NULL, "
                    + "`fechaRegistro` INTEGER, `idUsuario` INTEGER NOT NULL, `usuarioNombre` TEXT, "
                    + "`rutaFotoLocal` TEXT, `evidenciasJson` TEXT)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_incidencias_uuidOperacion` ON `incidencias` (`uuidOperacion`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_incidencias_idServidor` ON `incidencias` (`idServidor`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_incidencias_idAsientoServidor` ON `incidencias` (`idAsientoServidor`)");

            // SQLite no permite cambiar llaves foráneas ni índices únicos con ALTER TABLE:
            // se recrea la cola y se copian las operaciones existentes (no se pierde nada pendiente).
            db.execSQL("CREATE TABLE IF NOT EXISTS `operaciones_pendientes_nueva` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`uuidOperacion` TEXT NOT NULL, `tipoOperacion` TEXT NOT NULL, `asientoLocalId` INTEGER, "
                    + "`incidenciaLocalId` INTEGER, `idObra` INTEGER NOT NULL, `estadoSync` TEXT NOT NULL, "
                    + "`intentos` INTEGER NOT NULL, `ultimoError` TEXT, `fechaCreacion` INTEGER NOT NULL, "
                    + "`fechaActualizacion` INTEGER NOT NULL, "
                    + "FOREIGN KEY(`asientoLocalId`) REFERENCES `asientos`(`localId`) ON UPDATE NO ACTION ON DELETE CASCADE , "
                    + "FOREIGN KEY(`incidenciaLocalId`) REFERENCES `incidencias`(`localId`) ON UPDATE NO ACTION ON DELETE CASCADE )");
            db.execSQL("INSERT INTO `operaciones_pendientes_nueva` (`id`, `uuidOperacion`, `tipoOperacion`, "
                    + "`asientoLocalId`, `incidenciaLocalId`, `idObra`, `estadoSync`, `intentos`, `ultimoError`, "
                    + "`fechaCreacion`, `fechaActualizacion`) "
                    + "SELECT `id`, `uuidOperacion`, `tipoOperacion`, `asientoLocalId`, NULL, `idObra`, `estadoSync`, "
                    + "`intentos`, `ultimoError`, `fechaCreacion`, `fechaActualizacion` FROM `operaciones_pendientes`");
            db.execSQL("DROP TABLE `operaciones_pendientes`");
            db.execSQL("ALTER TABLE `operaciones_pendientes_nueva` RENAME TO `operaciones_pendientes`");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_operaciones_pendientes_uuidOperacion` "
                    + "ON `operaciones_pendientes` (`uuidOperacion`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_operaciones_pendientes_asientoLocalId` "
                    + "ON `operaciones_pendientes` (`asientoLocalId`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_operaciones_pendientes_incidenciaLocalId` "
                    + "ON `operaciones_pendientes` (`incidenciaLocalId`)");
        }
    };

    /** v4 → v5: administrador de la obra y obras anteriores (solo lectura) del usuario. */
    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `obras` ADD COLUMN `idAdministrador` INTEGER");
            db.execSQL("ALTER TABLE `obras` ADD COLUMN `administradorNombre` TEXT");
            db.execSQL("ALTER TABLE `obras` ADD COLUMN `asignacionVigente` INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE `obras` ADD COLUMN `asignacionFin` TEXT");
        }
    };

    static final Migration[] TODAS = {MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5};
}
