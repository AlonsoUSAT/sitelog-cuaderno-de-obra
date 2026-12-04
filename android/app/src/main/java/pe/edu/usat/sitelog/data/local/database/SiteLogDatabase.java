package pe.edu.usat.sitelog.data.local.database;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import pe.edu.usat.sitelog.data.local.dao.AsientoDao;
import pe.edu.usat.sitelog.data.local.dao.FrenteDao;
import pe.edu.usat.sitelog.data.local.dao.IncidenciaDao;
import pe.edu.usat.sitelog.data.local.dao.ObraDao;
import pe.edu.usat.sitelog.data.local.dao.OperacionPendienteDao;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.model.OperacionPendienteEntity;
import pe.edu.usat.sitelog.util.Constants;

/**
 * Base de datos local (Room). Singleton por proceso.
 *
 * <p>Desde la versión 3 guarda borradores que todavía no existen en el servidor, por eso cada
 * cambio de esquema debe ir acompañado de una migración en {@link Migraciones}: nunca se
 * borra la base para actualizarla. El esquema de cada versión se exporta a {@code app/schemas}.</p>
 */
@Database(
        entities = {
                ObraEntity.class,
                FrenteEntity.class,
                AsientoEntity.class,
                IncidenciaEntity.class,
                OperacionPendienteEntity.class
        },
        version = 5,
        exportSchema = true
)
public abstract class SiteLogDatabase extends RoomDatabase {

    private static volatile SiteLogDatabase instance;

    public abstract ObraDao obraDao();

    public abstract FrenteDao frenteDao();

    public abstract AsientoDao asientoDao();

    public abstract OperacionPendienteDao operacionPendienteDao();

    public abstract IncidenciaDao incidenciaDao();

    public static SiteLogDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (SiteLogDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    SiteLogDatabase.class,
                                    Constants.DATABASE_NAME)
                            .addMigrations(Migraciones.TODAS)
                            // La versión 1 solo tenía caché descargable (sin borradores): puede recrearse.
                            .fallbackToDestructiveMigrationFrom(1)
                            .build();
                }
            }
        }
        return instance;
    }
}
