package pe.edu.usat.sitelog.ui.estadoobra;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.List;

import pe.edu.usat.sitelog.data.remote.dto.response.CambioEstadoResponse;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/** «Cambiar estado» de una obra (Administrador): PUT /obras/{id}/estado y refresco de Room. */
public class EstadoObraViewModel extends AndroidViewModel {

    private final ObraRepository repository;
    private final MutableLiveData<Resource<Void>> guardado = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> terminado = new MutableLiveData<>();
    private final MutableLiveData<Resource<List<CambioEstadoResponse>>> historial = new MutableLiveData<>();

    public EstadoObraViewModel(@NonNull Application application) {
        super(application);
        repository = new ObraRepository(application);
    }

    public LiveData<Resource<Void>> getGuardado() { return guardado; }

    /** Cambios de estado anteriores con su motivo (se muestran en el diálogo). */
    public LiveData<Resource<List<CambioEstadoResponse>>> getHistorial() { return historial; }

    public void cargarHistorial(int idObra) {
        if (historial.getValue() != null) return; // ya cargado (p. ej., tras girar la pantalla)
        repository.obtenerHistorialEstados(idObra, historial::postValue);
    }

    /** Se emite una vez cuando el servidor confirmó el cambio: el diálogo se cierra. */
    public LiveData<Event<Boolean>> getTerminado() { return terminado; }

    public void guardar(int idObra, @NonNull String estado, @NonNull String motivo) {
        Resource<Void> actual = guardado.getValue();
        if (actual != null && actual.isLoading()) return;
        repository.cambiarEstado(idObra, estado, motivo.trim(), r -> {
            guardado.postValue(r);
            if (r.status == Resource.Status.SUCCESS) terminado.postValue(new Event<>(true));
        });
    }
}
