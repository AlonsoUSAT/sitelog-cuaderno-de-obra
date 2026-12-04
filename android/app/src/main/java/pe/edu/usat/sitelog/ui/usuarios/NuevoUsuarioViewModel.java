package pe.edu.usat.sitelog.ui.usuarios;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import pe.edu.usat.sitelog.data.remote.dto.request.UsuarioRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.data.repository.UsuarioRepository;
import pe.edu.usat.sitelog.domain.ValidadorUsuario;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/** «Nuevo usuario» y «Editar usuario» (Administrador): valida y envía POST o PUT /usuarios. */
public class NuevoUsuarioViewModel extends AndroidViewModel {

    private final UsuarioRepository repository;
    private final MutableLiveData<Map<ValidadorUsuario.Campo, Integer>> errores =
            new MutableLiveData<>(Collections.emptyMap());
    private final MutableLiveData<Resource<UsuarioResponse>> guardado = new MutableLiveData<>();
    private final MutableLiveData<Event<UsuarioResponse>> creado = new MutableLiveData<>();

    public NuevoUsuarioViewModel(@NonNull Application application) {
        super(application);
        repository = new UsuarioRepository(application);
    }

    public LiveData<Map<ValidadorUsuario.Campo, Integer>> getErrores() { return errores; }
    public LiveData<Resource<UsuarioResponse>> getGuardado() { return guardado; }
    public LiveData<Event<UsuarioResponse>> getCreado() { return creado; }

    /** Quita el error de un campo apenas el usuario lo corrige. */
    public void limpiarError(@NonNull ValidadorUsuario.Campo campo) {
        Map<ValidadorUsuario.Campo, Integer> actual = errores.getValue();
        if (actual == null || !actual.containsKey(campo)) return;
        Map<ValidadorUsuario.Campo, Integer> copia = new java.util.EnumMap<>(ValidadorUsuario.Campo.class);
        copia.putAll(actual);
        copia.remove(campo);
        errores.setValue(copia);
    }

    public void crear(@Nullable String nombre, @Nullable String correo, @Nullable String rolApi,
                      @Nullable String colegiatura, @Nullable String password) {
        Map<ValidadorUsuario.Campo, Integer> e = ValidadorUsuario.validar(nombre, correo, rolApi, colegiatura, password, true);
        errores.setValue(e);
        if (!e.isEmpty()) return;
        Resource<UsuarioResponse> actual = guardado.getValue();
        if (actual != null && actual.isLoading()) return;
        String cip = ValidadorUsuario.normalizarColegiatura(colegiatura);
        if (cip.isEmpty()) cip = null;
        UsuarioRequest request = new UsuarioRequest(nombre.trim(), correo.trim().toLowerCase(Locale.ROOT),
                rolApi, cip, password);
        repository.crear(request, r -> {
            guardado.postValue(r);
            if (r.status == Resource.Status.SUCCESS && r.data != null) creado.postValue(new Event<>(r.data));
        });
    }

    /**
     * «Editar usuario»: PUT /usuarios/{id}. La contraseña vacía no se envía (se mantiene la actual) y la
     * colegiatura vacía se envía como "" para poder borrarla.
     */
    public void editar(int idUsuario, @Nullable String nombre, @Nullable String correo, @Nullable String rolApi,
                       @Nullable String colegiatura, @Nullable String password) {
        Map<ValidadorUsuario.Campo, Integer> e = ValidadorUsuario.validar(nombre, correo, rolApi, colegiatura, password, false);
        errores.setValue(e);
        if (!e.isEmpty()) return;
        Resource<UsuarioResponse> actual = guardado.getValue();
        if (actual != null && actual.isLoading()) return;
        String cip = ValidadorUsuario.normalizarColegiatura(colegiatura);
        String clave = password != null && !password.isEmpty() ? password : null;
        UsuarioRequest request = new UsuarioRequest(nombre.trim(), correo.trim().toLowerCase(Locale.ROOT),
                rolApi, cip, clave);
        repository.actualizar(idUsuario, request, r -> {
            guardado.postValue(r);
            if (r.status == Resource.Status.SUCCESS && r.data != null) creado.postValue(new Event<>(r.data));
        });
    }
}
