package pe.edu.usat.sitelog.ui.obras;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.data.model.EstadoObra;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.sharedpreferences.SyncPreferences;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.sync.SyncScheduler;
import pe.edu.usat.sitelog.data.remote.ServidorMonitor;
import pe.edu.usat.sitelog.fcm.CambiosDelServidor;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Lista de obras asignadas. Combina la caché de Room, el resultado del último refresco
 * y el estado de la red en un único {@link ObrasUiState}.
 */
public class ObrasViewModel extends AndroidViewModel {

    private final ObraRepository obraRepository;
    private final LiveData<List<ObraEntity>> obras;
    private final MutableLiveData<Resource<Void>> estadoRefresco = new MutableLiveData<>();
    /** true mientras la app llega al servidor (red del celular + latido a la API). */
    private final LiveData<Boolean> networkMonitor;
    private final MediatorLiveData<ObrasUiState> uiState = new MediatorLiveData<>();
    private final LiveData<Integer> pendientes;
    private final LiveData<Boolean> sincronizando;
    private final LiveData<SyncPreferences.UltimaSync> ultimaSync;
    /** Filtros de la lista (Flujo 3): estado de la obra e indicador de plazo vencido. */
    private final MutableLiveData<FiltroObras> filtro = new MutableLiveData<>(FiltroObras.NINGUNO);

    private long avisoAtendido;

    public ObrasViewModel(@NonNull Application application) {
        super(application);
        this.obraRepository = new ObraRepository(application);
        this.obras = obraRepository.observarObras();
        this.networkMonitor = ServidorMonitor.getInstance(application);

        uiState.addSource(obras, lista -> recalcular());
        uiState.addSource(estadoRefresco, estado -> recalcular());
        uiState.addSource(filtro, f -> recalcular());
        uiState.addSource(networkMonitor, conectado -> {
            // Al recuperar la red tras un fallo de conectividad se refresca automáticamente.
            Resource<Void> ultimo = estadoRefresco.getValue();
            if (Boolean.TRUE.equals(conectado) && ultimo != null && ultimo.error != null
                    && ultimo.error.esDeConectividad()) {
                refrescar();
            }
            recalcular();
        });

        // Notificación push con la app abierta: se recargan los contadores de las obras.
        long avisoAlAbrir = CambiosDelServidor.ultimo();
        uiState.addSource(CambiosDelServidor.observar(), t -> {
            if (t != null && t > avisoAlAbrir && t > avisoAtendido) {
                avisoAtendido = t;
                refrescar();
            }
        });

        AsientoRepository asientos = new AsientoRepository(application);
        this.pendientes = asientos.observarPendientesTotales();
        this.sincronizando = SyncScheduler.observarSincronizando(application);
        this.ultimaSync = SyncPreferences.getInstance(application).observar();

        refrescar();
    }

    public LiveData<ObrasUiState> getUiState() {
        return uiState;
    }

    /** Operaciones pendientes de todas las obras (Módulo 5: indicador de pendientes). */
    public LiveData<Integer> getPendientes() {
        return pendientes;
    }

    public LiveData<Boolean> getSincronizando() {
        return sincronizando;
    }

    public LiveData<SyncPreferences.UltimaSync> getUltimaSync() {
        return ultimaSync;
    }

    public LiveData<FiltroObras> getFiltro() {
        return filtro;
    }

    public void filtrarEstado(@Nullable EstadoObra estado) {
        filtro.setValue(new FiltroObras(estado, filtroActual().soloPlazoVencido));
    }

    public void filtrarPlazoVencido(boolean solo) {
        filtro.setValue(new FiltroObras(filtroActual().estado, solo));
    }

    public void limpiarFiltros() {
        filtro.setValue(FiltroObras.NINGUNO);
    }

    @NonNull
    private FiltroObras filtroActual() {
        FiltroObras f = filtro.getValue();
        return f != null ? f : FiltroObras.NINGUNO;
    }

    public void refrescar() {
        Resource<Void> actual = estadoRefresco.getValue();
        if (actual != null && actual.isLoading()) return;
        estadoRefresco.setValue(Resource.loading());
        obraRepository.refrescarObras(estadoRefresco::postValue);
    }

    private void recalcular() {
        Resource<Void> refresco = estadoRefresco.getValue();
        boolean refrescando = refresco != null && refresco.isLoading();
        AppError error = refresco != null ? refresco.error : null;
        boolean sinRed = !Boolean.TRUE.equals(networkMonitor.getValue())
                || (error != null && error.esDeConectividad());

        List<ObraEntity> todas = obras.getValue();
        FiltroObras f = filtroActual();
        List<ObraEntity> visibles = todas;
        if (todas != null && f.activo()) {
            visibles = new ArrayList<>();
            for (ObraEntity o : todas) {
                if (f.coincide(o)) visibles.add(o);
            }
        }
        boolean porFiltro = todas != null && !todas.isEmpty() && f.activo();
        uiState.setValue(new ObrasUiState(visibles, refrescando, sinRed, error, porFiltro));
    }
}
