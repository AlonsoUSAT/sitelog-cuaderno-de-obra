package pe.edu.usat.sitelog.ui.usuarios;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.List;

import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.data.repository.UsuarioRepository;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/** Lista de cuentas del Administrador y activación / desactivación (Loading, Content, Empty, Error). */
public class UsuariosViewModel extends AndroidViewModel {

    private final UsuarioRepository repository;
    private final MutableLiveData<Resource<List<UsuarioResponse>>> usuarios = new MutableLiveData<>();
    private final MutableLiveData<Resource<UsuarioResponse>> cambio = new MutableLiveData<>();
    private final MutableLiveData<Event<UsuarioResponse>> cambioHecho = new MutableLiveData<>();
    private final MutableLiveData<Event<UsuarioResponse>> eliminado = new MutableLiveData<>();

    public UsuariosViewModel(@NonNull Application application) {
        super(application);
        repository = new UsuarioRepository(application);
        cargar();
    }

    public LiveData<Resource<List<UsuarioResponse>>> getUsuarios() { return usuarios; }
    public LiveData<Resource<UsuarioResponse>> getCambio() { return cambio; }
    public LiveData<Event<UsuarioResponse>> getCambioHecho() { return cambioHecho; }

    public void cargar() {
        Resource<List<UsuarioResponse>> actual = usuarios.getValue();
        if (actual != null && actual.isLoading()) return;
        repository.listar(usuarios::postValue);
    }

    public LiveData<Event<UsuarioResponse>> getEliminado() { return eliminado; }

    /** DELETE /usuarios/{id}; un 409 (tiene registros) llega por {@link #getCambio()} como error. */
    public void eliminar(@NonNull UsuarioResponse usuario) {
        repository.eliminar(usuario.id, r -> {
            if (r.status == Resource.Status.ERROR) cambio.postValue(Resource.error(r.error));
            if (r.status == Resource.Status.SUCCESS) {
                eliminado.postValue(new Event<>(usuario));
                repository.listar(usuarios::postValue);
            }
        });
    }

    public void cambiarEstado(@NonNull UsuarioResponse usuario, boolean activo) {
        repository.cambiarEstado(usuario.id, activo, r -> {
            cambio.postValue(r);
            if (r.status == Resource.Status.SUCCESS && r.data != null) {
                cambioHecho.postValue(new Event<>(r.data));
                repository.listar(usuarios::postValue);
            }
        });
    }
}
