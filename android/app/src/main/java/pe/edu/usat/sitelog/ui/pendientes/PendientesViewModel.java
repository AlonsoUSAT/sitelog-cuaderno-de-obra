package pe.edu.usat.sitelog.ui.pendientes;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.Transformations;

import java.util.List;

import pe.edu.usat.sitelog.data.repository.PendientesRepository;
import pe.edu.usat.sitelog.domain.ClasificadorPendientes;
import pe.edu.usat.sitelog.fcm.CambiosDelServidor;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Pestaña «Pendientes»: asientos de todas las obras que esperan una acción del usuario,
 * agrupados por sección según su rol. Lee de Room (funciona sin conexión) y refresca con
 * los endpoints existentes {@code GET /obras} y {@code GET /obras/{id}/asientos}.
 */
public class PendientesViewModel extends AndroidViewModel {

    private final PendientesRepository repository;
    private final LiveData<List<ClasificadorPendientes.Grupo>> grupos;
    private final MutableLiveData<Resource<Void>> estadoRefresco = new MutableLiveData<>();

    public PendientesViewModel(@NonNull Application application) {
        super(application);
        repository = new PendientesRepository(application);
        SessionManager sesion = SessionManager.getInstance(application);
        grupos = Transformations.map(repository.observarAsientosAbiertos(),
                abiertos -> ClasificadorPendientes.clasificar(abiertos, sesion.getRol(),
                        sesion.getUserId(), System.currentTimeMillis()));
        // Notificación push con la app abierta: la lista se recarga sola.
        avisoAtendido = CambiosDelServidor.ultimo();
        CambiosDelServidor.observar().observeForever(alAvisar);
        refrescar();
    }

    private long avisoAtendido;
    private final Observer<Long> alAvisar = t -> {
        if (t != null && t > avisoAtendido) {
            avisoAtendido = t;
            refrescar();
        }
    };

    @Override
    protected void onCleared() {
        CambiosDelServidor.observar().removeObserver(alAvisar);
    }

    public LiveData<List<ClasificadorPendientes.Grupo>> getGrupos() {
        return grupos;
    }

    public LiveData<Resource<Void>> getEstadoRefresco() {
        return estadoRefresco;
    }

    public void refrescar() {
        Resource<Void> actual = estadoRefresco.getValue();
        if (actual != null && actual.isLoading()) return;
        estadoRefresco.setValue(Resource.loading());
        repository.refrescar(r -> {
            if (!r.isLoading()) estadoRefresco.postValue(r);
        });
    }
}
