package pe.edu.usat.sitelog.data.remote;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import pe.edu.usat.sitelog.BuildConfig;
import pe.edu.usat.sitelog.domain.EstadoConexion;
import pe.edu.usat.sitelog.sync.SyncScheduler;
import pe.edu.usat.sitelog.util.NetworkMonitor;

/**
 * LiveData que emite {@code true} mientras la app llega al servidor y {@code false} apenas deja de hacerlo,
 * sin que el usuario tenga que actualizar la pantalla:
 * <ul>
 *   <li>al perder la red del celular (Android lo avisa al instante);</li>
 *   <li>cuando una petición de la app no llega a la API ({@link RetrofitClient} lo reporta);</li>
 *   <li>con un latido a {@code /api/health} cada 10 s (cada 3 s mientras no hay conexión), que detecta
 *       una API o una PC apagadas aunque el celular siga con red y que quita el aviso apenas vuelven.</li>
 * </ul>
 * Además, al actualizar una pantalla o tocar el aviso se comprueba en el acto ({@link #comprobarAhora()}).
 * El latido solo corre mientras alguna pantalla observa este LiveData (la app abierta); al volver la
 * conexión se envían los pendientes.
 */
public final class ServidorMonitor extends LiveData<Boolean> {

    private static final int ESPERA_SEGUNDOS = 3;

    private static volatile ServidorMonitor instancia;

    private final Context app;
    private final EstadoConexion estado = new EstadoConexion();
    private final NetworkMonitor red;
    private final OkHttpClient cliente;
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final Observer<Boolean> alCambiarRed = hay -> {
        publicar(estado.cambioDeRed(Boolean.TRUE.equals(hay)));
        if (Boolean.TRUE.equals(hay)) comprobarAhora();
    };
    private final Runnable latido = new Runnable() {
        @Override
        public void run() {
            comprobarAhora();
            principal.postDelayed(this, TimeUnit.SECONDS.toMillis(estado.segundosHastaSiguienteLatido()));
        }
    };

    private ServidorMonitor(@NonNull Context context) {
        app = context.getApplicationContext();
        red = new NetworkMonitor(app);
        cliente = new OkHttpClient.Builder()
                .connectTimeout(ESPERA_SEGUNDOS, TimeUnit.SECONDS)
                .readTimeout(ESPERA_SEGUNDOS, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build();
        setValue(true);
    }

    @NonNull
    public static ServidorMonitor getInstance(@NonNull Context context) {
        if (instancia == null) {
            synchronized (ServidorMonitor.class) {
                if (instancia == null) instancia = new ServidorMonitor(context);
            }
        }
        return instancia;
    }

    /** Monitor ya creado, o null (lo usa el interceptor HTTP, que no tiene un Context a mano). */
    static ServidorMonitor siExiste() {
        return instancia;
    }

    @Override
    protected void onActive() {
        red.observeForever(alCambiarRed);
        principal.post(latido);
    }

    @Override
    protected void onInactive() {
        principal.removeCallbacks(latido);
        red.removeObserver(alCambiarRed);
    }

    /** El servidor contestó una petición de la app. */
    void reportarRespuesta() {
        publicar(estado.respondio());
    }

    /** Una petición de la app no llegó al servidor. */
    void reportarFalla() {
        publicar(estado.noRespondio());
    }

    /** Consulta /api/health en segundo plano. */
    public void comprobarAhora() {
        hilo.execute(() -> {
            Request pedido = new Request.Builder().url(BuildConfig.BASE_URL + "api/health").get().build();
            try (Response r = cliente.newCall(pedido).execute()) {
                publicar(r.code() < 500 ? estado.respondio() : estado.noRespondio());
            } catch (IOException e) {
                publicar(estado.noRespondio());
            }
        });
    }

    private void publicar(boolean disponible) {
        Boolean antes = getValue();
        if (antes != null && antes == disponible) return;
        postValue(disponible);
        // Se perdió la conexión: el próximo latido va a los 3 s en vez de esperar los 10 s del ciclo normal.
        if (!disponible && hasActiveObservers()) {
            principal.removeCallbacks(latido);
            principal.postDelayed(latido, TimeUnit.SECONDS.toMillis(EstadoConexion.LATIDO_SIN_CONEXION));
        }
        // Volvió la conexión: se envían los asientos e incidencias que quedaron pendientes.
        if (disponible) SyncScheduler.programarSiHayPendientes(app);
    }
}
