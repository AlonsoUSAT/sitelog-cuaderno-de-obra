package pe.edu.usat.sitelog.ui.auth;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.snackbar.Snackbar;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.dto.response.LoginResponse;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.FragmentLoginBinding;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.util.Resource;

/** Pantalla de acceso con correo y contraseña (Módulo 1). */
public class LoginFragment extends Fragment {

    private FragmentLoginBinding binding;
    private LoginViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLoginBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(LoginViewModel.class);

        binding.btnLogin.setOnClickListener(v -> enviar());
        // Verificar una ficha impresa no requiere iniciar sesión (endpoint público).
        binding.btnVerificarQr.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_global_verificacion));
        // El error de un campo desaparece apenas el usuario vuelve a escribir en él.
        AlCambiarTexto.en(binding.etEmail, viewModel::limpiarErrorCorreo);
        AlCambiarTexto.en(binding.etPassword, viewModel::limpiarErrorPassword);
        binding.etPassword.setOnEditorActionListener((v, actionId, event) -> {
            boolean esEnter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER;
            if (actionId == EditorInfo.IME_ACTION_DONE || esEnter) {
                enviar();
                return true;
            }
            return false;
        });

        viewModel.getErrorCorreo().observe(getViewLifecycleOwner(), err ->
                binding.tilEmail.setError(err != null ? getString(err) : null));
        viewModel.getErrorPassword().observe(getViewLifecycleOwner(), err ->
                binding.tilPassword.setError(err != null ? getString(err) : null));
        viewModel.getEstadoLogin().observe(getViewLifecycleOwner(), this::renderEstado);
        viewModel.getLoginExitoso().observe(getViewLifecycleOwner(), evento -> {
            LoginResponse usuario = evento.consumir();
            if (usuario != null) irAObras();
        });
        viewModel.getErrorLogin().observe(getViewLifecycleOwner(), evento -> {
            AppError error = evento.consumir();
            if (error != null) {
                Snackbar.make(binding.getRoot(),
                        ApiErrorMapper.mensajeParaUsuario(requireContext(), error),
                        Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void enviar() {
        viewModel.iniciarSesion(
                String.valueOf(binding.etEmail.getText()),
                String.valueOf(binding.etPassword.getText()));
    }

    private void renderEstado(Resource<LoginResponse> estado) {
        boolean cargando = estado != null && estado.isLoading();
        binding.pbLoading.setVisibility(cargando ? View.VISIBLE : View.GONE);
        binding.btnLogin.setEnabled(!cargando);
        binding.btnLogin.setText(cargando ? R.string.login_verificando : R.string.login_ingresar);
        binding.etEmail.setEnabled(!cargando);
        binding.etPassword.setEnabled(!cargando);
    }

    private void irAObras() {
        NavHostFragment.findNavController(this).navigate(R.id.action_login_to_obras);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
