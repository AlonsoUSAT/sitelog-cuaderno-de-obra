package pe.edu.usat.sitelog.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import java.util.List;
import java.util.concurrent.TimeUnit;

import pe.edu.usat.sitelog.data.local.database.SiteLogDatabase;
import pe.edu.usat.sitelog.util.AppExecutors;

/**
 * Programa la sincronización en segundo plano con WorkManager (Módulo 6 / reto R1).
 *
 * <p>Trabajo único: {@code NetworkType.CONNECTED} (solo corre con red) y backoff exponencial
 * desde 30 s. WorkManager lo persiste, así que sobrevive al cierre de la app y a reinicios.</p>
 */
public final class SyncScheduler {

    public static final String NOMBRE_TRABAJO = "sync_operaciones_pendientes";
    static final long BACKOFF_INICIAL_S = 30;

    private SyncScheduler() {
    }

    /**
     * Encola el envío. REPLACE reinicia el backoff: si el usuario confirma un asiento nuevo
     * o vuelve a iniciar sesión, se intenta de inmediato en lugar de esperar el siguiente reintento.
     * Nunca se duplica nada: el procesador usa un lock y cada operación su uuid_operacion.
     */
    public static void programar(@NonNull Context context) {
        Constraints restricciones = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        OneTimeWorkRequest trabajo = new OneTimeWorkRequest.Builder(SyncAsientosWorker.class)
                .setConstraints(restricciones)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_INICIAL_S, TimeUnit.SECONDS)
                .addTag(NOMBRE_TRABAJO)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(NOMBRE_TRABAJO, ExistingWorkPolicy.REPLACE, trabajo);
    }

    /** Al abrir la app o iniciar sesión: programa el envío solo si quedó algo en la cola. */
    public static void programarSiHayPendientes(@NonNull Context context) {
        Context app = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            if (SiteLogDatabase.getInstance(app).operacionPendienteDao().contarPendientes() > 0) {
                programar(app);
            }
        });
    }

    /** Al cerrar sesión: la cola local se borra, no hay nada que enviar. */
    public static void cancelar(@NonNull Context context) {
        WorkManager.getInstance(context.getApplicationContext()).cancelUniqueWork(NOMBRE_TRABAJO);
    }

    /** {@code true} mientras el Worker está enviando (para mostrar «Sincronizando…»). */
    public static LiveData<Boolean> observarSincronizando(@NonNull Context context) {
        LiveData<List<WorkInfo>> infos = WorkManager.getInstance(context.getApplicationContext())
                .getWorkInfosForUniqueWorkLiveData(NOMBRE_TRABAJO);
        return Transformations.map(infos, lista -> {
            if (lista == null) return false;
            for (WorkInfo info : lista) {
                if (info.getState() == WorkInfo.State.RUNNING) return true;
            }
            return false;
        });
    }
}
