package pe.edu.usat.sitelog.ui.verificacion;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.dto.response.VerificacionResponse;
import pe.edu.usat.sitelog.domain.TokenQr;
import pe.edu.usat.sitelog.data.repository.VerificacionRepository;
import pe.edu.usat.sitelog.util.Resource;

/** Verificación de la ficha impresa a partir de su QR o del token (Flujo 4 / reto R5). */
public class VerificacionViewModel extends AndroidViewModel {

    private final VerificacionRepository repository;
    private final MutableLiveData<Resource<VerificacionResponse>> estado = new MutableLiveData<>();
    private final MutableLiveData<Integer> errorToken = new MutableLiveData<>();
    private final MutableLiveData<String> token = new MutableLiveData<>();

    public VerificacionViewModel(@NonNull Application app) {
        super(app);
        this.repository = new VerificacionRepository(app);
    }

    public LiveData<Resource<VerificacionResponse>> getEstado() { return estado; }
    public LiveData<Integer> getErrorToken() { return errorToken; }
    /** Token reconocido (para mostrarlo en el campo tras escanear). */
    public LiveData<String> getToken() { return token; }

    /** @param contenido texto leído del QR (URL de verificación) o escrito por el usuario */
    public void verificar(@Nullable String contenido) {
        Resource<VerificacionResponse> actual = estado.getValue();
        if (actual != null && actual.isLoading()) return;
        String t = TokenQr.extraer(contenido);
        if (t == null) {
            errorToken.setValue(R.string.verificar_error_token);
            return;
        }
        errorToken.setValue(null);
        token.setValue(t);
        estado.setValue(Resource.loading());
        repository.verificar(t, estado::postValue);
    }
}
