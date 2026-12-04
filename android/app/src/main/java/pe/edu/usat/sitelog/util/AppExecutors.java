package pe.edu.usat.sitelog.util;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Hilos compartidos de la aplicación. Toda operación de Room se ejecuta fuera del hilo principal.
 * <ul>
 *   <li>{@link #diskIO()}: escrituras cortas en Room.</li>
 *   <li>{@link #syncIO()}: un solo hilo para la cola de envío, así las operaciones salen
 *       en el orden en que fueron confirmadas y nunca dos veces en paralelo.</li>
 * </ul>
 */
public final class AppExecutors {

    private static volatile AppExecutors instance;

    private final Executor diskIO;
    private final Executor syncIO;

    private AppExecutors() {
        this.diskIO = Executors.newSingleThreadExecutor();
        this.syncIO = Executors.newSingleThreadExecutor();
    }

    public static AppExecutors getInstance() {
        if (instance == null) {
            synchronized (AppExecutors.class) {
                if (instance == null) {
                    instance = new AppExecutors();
                }
            }
        }
        return instance;
    }

    public Executor diskIO() {
        return diskIO;
    }

    public Executor syncIO() {
        return syncIO;
    }
}
