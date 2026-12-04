package pe.edu.usat.sitelog.ui.obradetalle;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.util.List;

import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.domain.ReglasAsiento;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.TipoAsiento;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.data.repository.AsientoRepository.FiltroAsientos;
import pe.edu.usat.sitelog.sharedpreferences.SyncPreferences;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.sync.SyncScheduler;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.data.remote.ServidorMonitor;
import pe.edu.usat.sitelog.fcm.CambiosDelServidor;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Detalle de una obra con su lista cronológica de asientos y filtros (Módulo 2).
 * La lista se lee de Room y se filtra allí, por lo que funciona igual sin conexión.
 */
public class ObraDetalleViewModel extends AndroidViewModel {

    /** Estado que dibuja la lista. */
    public static final class EstadoLista {
        public enum Pantalla { CARGANDO, CONTENIDO, VACIO, SIN_RESULTADOS, ERROR }

        @NonNull public final List<AsientoConEnvio> asientos;
        @NonNull public final Pantalla pantalla;
        public final boolean refrescando;
        public final boolean sinConexion;
        @Nullable public final AppError error;

        EstadoLista(@Nullable List<AsientoConEnvio> asientos, boolean filtroActivo, boolean refrescando,
                    boolean sinConexion, @Nullable AppError error) {
            this.asientos = asientos != null ? asientos : java.util.Collections.emptyList();
            this.refrescando = refrescando;
            this.sinConexion = sinConexion;
            this.error = error;
            if (!this.asientos.isEmpty()) pantalla = Pantalla.CONTENIDO;
            else if (asientos == null || (refrescando && error == null)) pantalla = Pantalla.CARGANDO;
            else if (filtroActivo) pantalla = Pantalla.SIN_RESULTADOS;
            else if (error != null) pantalla = Pantalla.ERROR;
            else pantalla = Pantalla.VACIO;
        }
    }

    private final AsientoRepository asientoRepository;
    private final int idObra;
    private final boolean puedeRedactar;

    private final MutableLiveData<FiltroAsientos> filtro = new MutableLiveData<>(FiltroAsientos.ninguno());
    private final LiveData<List<AsientoConEnvio>> asientos;
    private final LiveData<ObraEntity> obra;
    private final LiveData<pe.edu.usat.sitelog.data.local.relation.ConteoAsientos> conteo;
    private final LiveData<Integer> pendientes;
    private final MutableLiveData<Resource<Void>> estadoRefresco = new MutableLiveData<>();
    /** true mientras la app llega al servidor (red del celular + latido a la API). */
    private final LiveData<Boolean> networkMonitor;
    private final MediatorLiveData<EstadoLista> estadoLista = new MediatorLiveData<>();
    private final LiveData<Boolean> sincronizando;
    private final LiveData<SyncPreferences.UltimaSync> ultimaSync;
    private final MediatorLiveData<Event<Integer>> enviadosEnSegundoPlano = new MediatorLiveData<>();
    /** Fecha de la última sincronización ya conocida al abrir la pantalla (-1 = aún no leída). */
    private long fechaSyncVista = -1;

    private long avisoAtendido;

    public ObraDetalleViewModel(@NonNull Application application, int idObra) {
        super(application);
        this.idObra = idObra;
        this.asientoRepository = new AsientoRepository(application);
        ObraRepository obraRepository = new ObraRepository(application);
        this.obra = obraRepository.observarObra(idObra);
        this.conteo = asientoRepository.observarConteo(idObra);
        this.pendientes = asientoRepository.observarPendientesDeObra(idObra);
        this.puedeRedactar = ReglasAsiento.puedeRedactar(SessionManager.getInstance(application).getRol());
        this.networkMonitor = ServidorMonitor.getInstance(application);
        this.asientos = Transformations.switchMap(filtro,
                f -> asientoRepository.observarAsientos(idObra, f));

        estadoLista.addSource(asientos, l -> recalcular());
        estadoLista.addSource(estadoRefresco, r -> recalcular());
        estadoLista.addSource(networkMonitor, conectado -> {
            Resource<Void> ultimo = estadoRefresco.getValue();
            if (Boolean.TRUE.equals(conectado) && ultimo != null && ultimo.error != null
                    && ultimo.error.esDeConectividad()) {
                refrescar(); // Al volver la red se envían los pendientes y se actualiza la lista.
            }
            recalcular();
        });

        // Notificación push con la app abierta (asiento observado, cerrado, instrucción…): se recarga sola.
        long avisoAlAbrir = CambiosDelServidor.ultimo();
        estadoLista.addSource(CambiosDelServidor.observar(), t -> {
            if (t != null && t > avisoAlAbrir && t > avisoAtendido) {
                avisoAtendido = t;
                refrescar();
            }
        });

        this.sincronizando = SyncScheduler.observarSincronizando(application);
        this.ultimaSync = SyncPreferences.getInstance(application).observar();
        // Si WorkManager envía asientos mientras la pantalla está abierta, se avisa y se
        // refrescan los contadores de la obra (la lista ya se actualiza sola desde Room).
        enviadosEnSegundoPlano.addSource(ultimaSync, u -> {
            if (u == null) return;
            if (fechaSyncVista >= 0 && u.fecha > fechaSyncVista && u.enSegundoPlano && u.enviados > 0) {
                enviadosEnSegundoPlano.setValue(new Event<>(u.enviados));
                refrescar();
            }
            fechaSyncVista = u.fecha;
        });

        refrescar();
    }

    public LiveData<Boolean> getSincronizando() { return sincronizando; }
    public LiveData<SyncPreferences.UltimaSync> getUltimaSync() { return ultimaSync; }
    public LiveData<Event<Integer>> getEnviadosEnSegundoPlano() { return enviadosEnSegundoPlano; }

    public LiveData<EstadoLista> getEstadoLista() { return estadoLista; }
    public LiveData<ObraEntity> getObra() { return obra; }

    /** Conteo por estado en Room: la cabecera se actualiza apenas cambia un asiento de la lista. */
    public LiveData<pe.edu.usat.sitelog.data.local.relation.ConteoAsientos> getConteo() { return conteo; }
    public LiveData<Integer> getPendientes() { return pendientes; }
    public LiveData<FiltroAsientos> getFiltro() { return filtro; }
    public boolean puedeRedactar() { return puedeRedactar; }
    public int getIdObra() { return idObra; }

    public void refrescar() {
        Resource<Void> actual = estadoRefresco.getValue();
        if (actual != null && actual.isLoading()) return;
        estadoRefresco.setValue(Resource.loading());
        asientoRepository.refrescarObra(idObra, estadoRefresco::postValue);
    }

    public void filtrarPorEstado(@Nullable EstadoAsiento estado) {
        FiltroAsientos f = actual();
        filtro.setValue(new FiltroAsientos(f.tipo, estado, f.soloPlazoVencido, f.desde, f.hasta));
    }

    public void filtrarPorTipo(@Nullable TipoAsiento tipo) {
        FiltroAsientos f = actual();
        filtro.setValue(new FiltroAsientos(tipo, f.estado, f.soloPlazoVencido, f.desde, f.hasta));
    }

    public void filtrarPlazoVencido(boolean soloVencidos) {
        FiltroAsientos f = actual();
        filtro.setValue(new FiltroAsientos(f.tipo, f.estado, soloVencidos, f.desde, f.hasta));
    }

    /** @param hasta fin del día incluido (epoch ms) */
    public void filtrarPorFechas(@Nullable Long desde, @Nullable Long hasta) {
        FiltroAsientos f = actual();
        filtro.setValue(new FiltroAsientos(f.tipo, f.estado, f.soloPlazoVencido, desde, hasta));
    }

    public void limpiarFiltros() {
        filtro.setValue(FiltroAsientos.ninguno());
    }

    @NonNull
    private FiltroAsientos actual() {
        FiltroAsientos f = filtro.getValue();
        return f != null ? f : FiltroAsientos.ninguno();
    }

    private void recalcular() {
        Resource<Void> refresco = estadoRefresco.getValue();
        boolean refrescando = refresco != null && refresco.isLoading();
        AppError error = refresco != null ? refresco.error : null;
        boolean sinRed = !Boolean.TRUE.equals(networkMonitor.getValue())
                || (error != null && error.esDeConectividad());
        estadoLista.setValue(new EstadoLista(asientos.getValue(), actual().estaActivo(),
                refrescando, sinRed, error));
    }
}
