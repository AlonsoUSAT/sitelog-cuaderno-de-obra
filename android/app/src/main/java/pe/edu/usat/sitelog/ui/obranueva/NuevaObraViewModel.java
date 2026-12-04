package pe.edu.usat.sitelog.ui.obranueva;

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
import pe.edu.usat.sitelog.data.remote.dto.request.ObraRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.ObraResponse;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.domain.ValidadorObra;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/**
 * «Nueva obra» (Administrador): valida el formulario, carga los responsables disponibles y registra
 * la obra con POST /obras. La regla «un Residente o Supervisor solo en una obra a la vez» la
 * aplica el servidor; aquí solo se evita ofrecer a quien ya está ocupado.
 */
public class NuevaObraViewModel extends AndroidViewModel {

    private final ObraRepository repository;
    private final MutableLiveData<Resource<ObraRepository.Responsables>> responsables = new MutableLiveData<>();
    private final MutableLiveData<Map<ValidadorObra.Campo, Integer>> errores =
            new MutableLiveData<>(Collections.emptyMap());
    private final MutableLiveData<Resource<ObraResponse>> guardado = new MutableLiveData<>();
    private final MutableLiveData<Event<ObraResponse>> creada = new MutableLiveData<>();
    private final MutableLiveData<Boolean> buscandoUbicacion = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Location>> ubicacion = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> sinUbicacion = new MutableLiveData<>();

    public NuevaObraViewModel(@NonNull Application application) {
        super(application);
        repository = new ObraRepository(application);
    }

    public LiveData<Resource<ObraRepository.Responsables>> getResponsables() { return responsables; }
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
    public LiveData<Resource<ObraResponse>> getGuardado() { return guardado; }
    public LiveData<Event<ObraResponse>> getCreada() { return creada; }
    public LiveData<Boolean> getBuscandoUbicacion() { return buscandoUbicacion; }
    public LiveData<Event<Location>> getUbicacion() { return ubicacion; }
    public LiveData<Event<Boolean>> getSinUbicacion() { return sinUbicacion; }

    /** Solo la primera vez (no se repite al girar la pantalla) o tras un error. */
    public void cargarResponsablesSiHaceFalta() {
        Resource<ObraRepository.Responsables> actual = responsables.getValue();
        if (actual == null || actual.status == Resource.Status.ERROR) {
            repository.cargarResponsables(responsables::postValue);
        }
    }

    public void usarMiUbicacion() {
        buscandoUbicacion.setValue(true);
        UbicacionActual.obtener(getApplication(), loc -> {
            buscandoUbicacion.postValue(false);
            if (loc == null) sinUbicacion.postValue(new Event<>(true));
            else ubicacion.postValue(new Event<>(loc));
        });
    }

    public void registrar(@Nullable String codigo, @Nullable String nombre, @NonNull String estado,
                          @Nullable String plazo, @Nullable String lat, @Nullable String lon,
                          @Nullable Integer idResidente, @Nullable Integer idSupervisor) {
        Map<ValidadorObra.Campo, Integer> e = ValidadorObra.validarObra(codigo, nombre, plazo, lat, lon);
        errores.setValue(e);
        if (!e.isEmpty()) return;
        Resource<ObraResponse> actual = guardado.getValue();
        if (actual != null && actual.isLoading()) return;

        ObraRequest request = new ObraRequest(codigo.trim().toUpperCase(java.util.Locale.ROOT), nombre.trim(),
                ValidadorObra.numero(lat), ValidadorObra.numero(lon),
                (int) Math.round(ValidadorObra.numero(plazo)), estado, idResidente, idSupervisor);
        repository.crearObra(request, r -> {
            guardado.postValue(r);
            if (r.status == Resource.Status.SUCCESS && r.data != null) creada.postValue(new Event<>(r.data));
        });
    }
}
