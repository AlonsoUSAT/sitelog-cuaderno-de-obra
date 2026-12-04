package pe.edu.usat.sitelog.ui.auth;

import android.app.Application;
import android.util.Patterns;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.dto.response.LoginResponse;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.data.repository.AuthRepository;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Valida el formulario localmente antes de consumir la API (Módulo 1) y expone
 * el estado Loading / Success / Error del inicio de sesión.
 */
public class LoginViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;

    private final MutableLiveData<Integer> errorCorreo = new MutableLiveData<>();
    private final MutableLiveData<Integer> errorPassword = new MutableLiveData<>();

    /** Quitan el error del campo apenas el usuario vuelve a escribir en él. */
    public void limpiarErrorCorreo() {
        if (errorCorreo.getValue() != null) errorCorreo.setValue(null);
    }

    public void limpiarErrorPassword() {
        if (errorPassword.getValue() != null) errorPassword.setValue(null);
    }
    private final MutableLiveData<Resource<LoginResponse>> estadoLogin = new MutableLiveData<>();
    private final MutableLiveData<Event<LoginResponse>> loginExitoso = new MutableLiveData<>();
    private final MutableLiveData<Event<AppError>> errorLogin = new MutableLiveData<>();

    public LoginViewModel(@NonNull Application application) {
        super(application);
        this.authRepository = new AuthRepository(application);
    }

    public void iniciarSesion(@Nullable String correo, @Nullable String password) {
        Resource<LoginResponse> actual = estadoLogin.getValue();
        if (actual != null && actual.isLoading()) return;

        String correoLimpio = correo != null ? correo.trim() : "";
        String passwordLimpio = password != null ? password : "";

        @StringRes Integer errCorreo = null;
        if (correoLimpio.isEmpty()) {
            errCorreo = R.string.error_correo_vacio;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(correoLimpio).matches()) {
            errCorreo = R.string.error_correo_invalido;
        }
        @StringRes Integer errPassword = passwordLimpio.isEmpty() ? R.string.error_password_vacio : null;

        errorCorreo.setValue(errCorreo);
        errorPassword.setValue(errPassword);
        if (errCorreo != null || errPassword != null) return;

        estadoLogin.setValue(Resource.loading());
        authRepository.login(correoLimpio, passwordLimpio, resultado -> {
            estadoLogin.postValue(resultado);
            if (resultado.status == Resource.Status.SUCCESS) {
                loginExitoso.postValue(new Event<>(resultado.data));
            } else if (resultado.status == Resource.Status.ERROR && resultado.error != null) {
                errorLogin.postValue(new Event<>(resultado.error));
            }
        });
    }

    public LiveData<Integer> getErrorCorreo() {
        return errorCorreo;
    }

    public LiveData<Integer> getErrorPassword() {
        return errorPassword;
    }

    public LiveData<Resource<LoginResponse>> getEstadoLogin() {
        return estadoLogin;
    }

    public LiveData<Event<LoginResponse>> getLoginExitoso() {
        return loginExitoso;
    }

    /** Error de un solo consumo: no se repite al rotar la pantalla. */
    public LiveData<Event<AppError>> getErrorLogin() {
        return errorLogin;
    }
}
