package pe.edu.usat.sitelog.sync;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * Worker de WorkManager que envía los asientos pendientes cuando hay conexión (Módulo 6).
 *
 * <ul>
 *   <li>{@code success}: la cola quedó procesada (SINCRONIZADO o RECHAZADO).</li>
 *   <li>{@code retry}: sin red, timeout o 5xx; WorkManager reintenta con backoff exponencial.</li>
 *   <li>{@code failure}: el JWT expiró (401); se reprograma al volver a iniciar sesión.</li>
 * </ul>
 */
public class SyncAsientosWorker extends Worker {

    private static final String TAG = "SyncAsientosWorker";
    public static final String SALIDA_ENVIADOS = "enviados";
    public static final String SALIDA_RECHAZADOS = "rechazados";

    public SyncAsientosWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        ResultadoCola r = ProcesadorCola.getInstance(getApplicationContext()).procesarDesdeWorker();
        Log.i(TAG, "Intento " + (getRunAttemptCount() + 1) + ": " + r.estado
                + " enviados=" + r.enviados + " rechazados=" + r.rechazados
                + " pendientes=" + r.pendientesRestantes);

        Data salida = new Data.Builder()
                .putInt(SALIDA_ENVIADOS, r.enviados)
                .putInt(SALIDA_RECHAZADOS, r.rechazados)
                .build();
        switch (r.estado) {
            case SIN_CONEXION:
            case ERROR_SERVIDOR:
                return Result.retry();
            case SESION_EXPIRADA:
                return Result.failure(salida);
            default:
                return Result.success(salida);
        }
    }
}
