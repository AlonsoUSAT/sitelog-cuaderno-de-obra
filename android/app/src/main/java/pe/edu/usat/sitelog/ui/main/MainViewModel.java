package pe.edu.usat.sitelog.ui.main;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import pe.edu.usat.sitelog.data.repository.PendientesRepository;
import pe.edu.usat.sitelog.domain.ClasificadorPendientes;

import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.data.repository.AuthRepository;
import pe.edu.usat.sitelog.sharedpreferences.FcmTokenManager;
import pe.edu.usat.sitelog.sync.SyncScheduler;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.Event;

/** Estado global de la sesión compartido por la Activity contenedora. */
public class MainViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;
    private final LiveData<Event<Boolean>> sesionExpirada;
    private final LiveData<Integer> borradores;
    private final AsientoRepository asientoRepository;
    private final androidx.lifecycle.MutableLiveData<Event<AsientoRepository.DestinoDeepLink>> destinoDeepLink =
            new androidx.lifecycle.MutableLiveData<>();
    private final androidx.lifecycle.MutableLiveData<Event<Boolean>> errorDeepLink =
            new androidx.lifecycle.MutableLiveData<>();
    @Nullable private Integer deepLinkPendiente;
    private final PendientesRepository pendientesRepository;
    /** Pedido de cierre de sesión desde una pantalla (Perfil); la Activity muestra la confirmación. */
    private final androidx.lifecycle.MutableLiveData<Event<Boolean>> cierreSolicitado =
            new androidx.lifecycle.MutableLiveData<>();
    private final LiveData<Integer> cantidadPendientes;
    private boolean pendientesRefrescados;

    public MainViewModel(@NonNull Application application) {
        super(application);
        this.authRepository = new AuthRepository(application);
        this.sesionExpirada = SessionManager.getInstance(application).getSesionExpirada();
        this.asientoRepository = new AsientoRepository(application);
        this.borradores = asientoRepository.observarBorradores();
        this.pendientesRepository = new PendientesRepository(application);
        SessionManager sesion = SessionManager.getInstance(application);
        this.cantidadPendientes = Transformations.map(pendientesRepository.observarAsientosAbiertos(),
                abiertos -> ClasificadorPendientes.contar(ClasificadorPendientes.clasificar(
                        abiertos, sesion.getRol(), sesion.getUserId(), System.currentTimeMillis())));
        // Al abrir la app: si quedó algo en la cola (p. ej. tras reiniciar el teléfono) se programa.
        if (authRepository.haySesionActiva()) {
            SyncScheduler.programarSiHayPendientes(application);
            FcmTokenManager.sincronizar(application);
        }
    }

    public boolean haySesionActiva() {
        return authRepository.haySesionActiva();
    }

    public LiveData<Event<Boolean>> getSesionExpirada() {
        return sesionExpirada;
    }

    /** Asientos que aún no existen en el servidor; se advierte antes de cerrar sesión. */
    public LiveData<Integer> getBorradores() {
        return borradores;
    }

    /** Deep link de una notificación (reto R4); si aún no hay sesión, se abre tras el login. */
    public void abrirAsientoDesdeNotificacion(int idAsientoServidor) {
        if (!haySesionActiva()) {
            deepLinkPendiente = idAsientoServidor;
            return;
        }
        deepLinkPendiente = null;
        asientoRepository.resolverDeepLink(idAsientoServidor, r -> {
            if (r.status == Resource.Status.SUCCESS && r.data != null) {
                destinoDeepLink.postValue(new Event<>(r.data));
            } else if (r.status == Resource.Status.ERROR) {
                errorDeepLink.postValue(new Event<>(true));
            }
        });
    }

    /** Llamado al llegar a «Mis obras» tras iniciar sesión. */
    public void procesarDeepLinkPendiente() {
        if (deepLinkPendiente != null && haySesionActiva()) abrirAsientoDesdeNotificacion(deepLinkPendiente);
    }

    public LiveData<Event<AsientoRepository.DestinoDeepLink>> getDestinoDeepLink() { return destinoDeepLink; }

    public LiveData<Event<Boolean>> getErrorDeepLink() { return errorDeepLink; }

    /** Número de la pestaña «Pendientes» (asientos que esperan una acción del usuario). */
    public LiveData<Integer> getCantidadPendientes() {
        return cantidadPendientes;
    }

    /**
     * Al entrar a «Mis obras» por primera vez en la sesión se descargan en segundo plano los
     * asientos de todas las obras, para que el número de «Pendientes» no dependa de abrir cada obra.
     */
    public void refrescarPendientesUnaVez() {
        if (pendientesRefrescados || !haySesionActiva()) return;
        pendientesRefrescados = true;
        pendientesRepository.refrescar(r -> { });
    }

    public LiveData<Event<Boolean>> getCierreSolicitado() {
        return cierreSolicitado;
    }

    /** Perfil pide cerrar sesión sin depender de la Activity concreta. */
    public void solicitarCierreSesion() {
        cierreSolicitado.setValue(new Event<>(true));
    }

    public void cerrarSesion() {
        pendientesRefrescados = false;
        authRepository.logout();
    }

    /** Solo se borran las credenciales: los borradores pendientes se conservan. */
    public void onSesionExpirada() {
        pendientesRefrescados = false;
        authRepository.onSesionExpirada();
    }

    @NonNull
    public String getNombreUsuario() {
        return authRepository.getNombre();
    }

    @Nullable
    public Rol getRol() {
        return authRepository.getRol();
    }
}
