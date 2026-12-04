package pe.edu.usat.sitelog.ui.asignacion;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Módulo 2: el Administrador asigna Residente y Supervisor a una obra (PUT /obras/{id}/asignacion).
 * Carga los usuarios disponibles y expone los estados Loading / Content / Error de la operación.
 */
public class AsignacionViewModel extends AndroidViewModel {

    private final ObraRepository repository;
    private final MutableLiveData<Resource<ObraRepository.Responsables>> responsables = new MutableLiveData<>();
    private final MutableLiveData<Resource<Void>> guardado = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> terminado = new MutableLiveData<>();

    public AsignacionViewModel(@NonNull Application application) {
        super(application);
        repository = new ObraRepository(application);
    }

    public LiveData<Resource<ObraRepository.Responsables>> getResponsables() { return responsables; }

    public LiveData<Resource<Void>> getGuardado() { return guardado; }

    /** Se emite una sola vez cuando la asignación se guardó: la vista se cierra. */
    public LiveData<Event<Boolean>> getTerminado() { return terminado; }

    /** Carga los responsables solo la primera vez (no se repite al rotar la pantalla). */
    public void cargarSiHaceFalta() {
        Resource<ObraRepository.Responsables> actual = responsables.getValue();
        if (actual == null || actual.status == Resource.Status.ERROR) {
            repository.cargarResponsables(responsables::postValue);
        }
    }

    public void guardar(int idObra, @Nullable Integer idResidente, @Nullable Integer idSupervisor) {
        repository.asignarResponsables(idObra, idResidente, idSupervisor, resultado -> {
            guardado.postValue(resultado);
            if (resultado.status == Resource.Status.SUCCESS) terminado.postValue(new Event<>(true));
        });
    }
}
