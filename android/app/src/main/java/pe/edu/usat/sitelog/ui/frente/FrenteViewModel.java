package pe.edu.usat.sitelog.ui.frente;

import android.app.Application;
import android.location.Location;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.Collections;
import java.util.Map;

import pe.edu.usat.sitelog.data.location.UbicacionActual;
import pe.edu.usat.sitelog.data.remote.dto.request.FrenteRequest;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.domain.ValidadorObra;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/** «Agregar frente» (Administrador): valida y envía POST /obras/{id}/frentes. */
public class FrenteViewModel extends AndroidViewModel {

    private final ObraRepository repository;
    private final MutableLiveData<Map<ValidadorObra.Campo, Integer>> errores =
            new MutableLiveData<>(Collections.emptyMap());
    private final MutableLiveData<Resource<Void>> guardado = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> terminado = new MutableLiveData<>();
    private final MutableLiveData<Boolean> buscandoUbicacion = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Location>> ubicacion = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> sinUbicacion = new MutableLiveData<>();

    public FrenteViewModel(@NonNull Application application) {
        super(application);
        repository = new ObraRepository(application);
    }

    public LiveData<Map<ValidadorObra.Campo, Integer>> getErrores() { return errores; }

    /** Quita el error de un campo apenas se corrige (al escribir o con «Usar mi ubicación»). */
    public void limpiarError(@NonNull ValidadorObra.Campo campo) {
        Map<ValidadorObra.Campo, Integer> actual = errores.getValue();
        if (actual == null || !actual.containsKey(campo)) return;
        Map<ValidadorObra.Campo, Integer> copia = new java.util.EnumMap<>(ValidadorObra.Campo.class);
        copia.putAll(actual);
        copia.remove(campo);
        errores.setValue(copia);
    }
    public LiveData<Resource<Void>> getGuardado() { return guardado; }
    public LiveData<Event<Boolean>> getTerminado() { return terminado; }
    public LiveData<Boolean> getBuscandoUbicacion() { return buscandoUbicacion; }
    public LiveData<Event<Location>> getUbicacion() { return ubicacion; }
    public LiveData<Event<Boolean>> getSinUbicacion() { return sinUbicacion; }

    public void usarMiUbicacion() {
        buscandoUbicacion.setValue(true);
        UbicacionActual.obtener(getApplication(), loc -> {
            buscandoUbicacion.postValue(false);
            if (loc == null) sinUbicacion.postValue(new Event<>(true));
            else ubicacion.postValue(new Event<>(loc));
        });
    }

    public void guardar(int idObra, @Nullable String nombre, @Nullable String radio,
                        @Nullable String lat, @Nullable String lon) {
        Map<ValidadorObra.Campo, Integer> e = ValidadorObra.validarFrente(nombre, radio, lat, lon);
        errores.setValue(e);
        if (!e.isEmpty()) return;
        Resource<Void> actual = guardado.getValue();
        if (actual != null && actual.isLoading()) return;
        FrenteRequest request = new FrenteRequest(nombre.trim(), ValidadorObra.numero(lat),
                ValidadorObra.numero(lon), ValidadorObra.numero(radio));
        repository.crearFrente(idObra, request, r -> {
            guardado.postValue(r);
            if (r.status == Resource.Status.SUCCESS) terminado.postValue(new Event<>(true));
        });
    }
}
