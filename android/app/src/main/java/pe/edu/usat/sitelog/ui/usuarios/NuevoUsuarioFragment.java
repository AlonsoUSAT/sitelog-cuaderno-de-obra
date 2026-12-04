package pe.edu.usat.sitelog.ui.usuarios;

import android.os.Bundle;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.textfield.TextInputLayout;

import java.util.Collections;
import java.util.Map;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.FragmentNuevoUsuarioBinding;
import pe.edu.usat.sitelog.domain.CamposFormulario;
import pe.edu.usat.sitelog.domain.ValidadorUsuario;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.ui.common.ConfirmarSalida;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Administrador: crear una cuenta (nombre, correo, rol, colegiatura y contraseña inicial) o, con los
 * argumentos de {@link #argumentosEdicion}, editar una existente (la contraseña pasa a ser opcional).
 */
public class NuevoUsuarioFragment extends Fragment {

    private static final String ARG_ID = "id_usuario";
    private static final String ARG_NOMBRE = "nombre";
    private static final String ARG_CORREO = "correo";
    private static final String ARG_ROL = "rol";
    private static final String ARG_COLEGIATURA = "colegiatura";
    /** 0 = rol editable; si no, el texto (R.string) que explica por qué no se puede cambiar. */
    private static final String ARG_ROL_BLOQUEADO = "rol_bloqueado";

    private FragmentNuevoUsuarioBinding binding;
    private NuevoUsuarioViewModel viewModel;
    @Nullable private Rol rol;
    /** 0 al crear; el id de la cuenta al editar. */
    private int idUsuario;

    /** Argumentos para abrir el formulario en modo edición con los datos actuales de la cuenta. */
    @NonNull
    public static Bundle argumentosEdicion(@NonNull UsuarioResponse u, @androidx.annotation.StringRes int rolBloqueado) {
        Bundle b = new Bundle();
        b.putInt(ARG_ID, u.id);
        b.putString(ARG_NOMBRE, u.nombre);
        b.putString(ARG_CORREO, u.correo);
        b.putString(ARG_ROL, u.rol);
        b.putString(ARG_COLEGIATURA, u.colegiatura);
        b.putInt(ARG_ROL_BLOQUEADO, rolBloqueado);
        return b;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentNuevoUsuarioBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(NuevoUsuarioViewModel.class);

        Rol[] roles = Rol.values();
        String[] etiquetas = new String[roles.length];
        for (int i = 0; i < roles.length; i++) etiquetas[i] = getString(roles[i].getEtiqueta());
        binding.actRol.setAdapter(new ArrayAdapter<>(requireContext(), R.layout.item_dropdown, etiquetas));
        binding.actRol.setOnItemClickListener((p, v, pos, id) -> {
            rol = roles[pos];
            viewModel.limpiarError(ValidadorUsuario.Campo.ROL);
        });
        // CIP siempre en mayúsculas y de 10 caracteres como máximo.
        binding.etColegiatura.setFilters(new InputFilter[]{
                new InputFilter.AllCaps(), new InputFilter.LengthFilter(ValidadorUsuario.COLEGIATURA_MAX)});
        // El error de un campo desaparece apenas se corrige.
        AlCambiarTexto.en(binding.etNombre, () -> viewModel.limpiarError(ValidadorUsuario.Campo.NOMBRE));
        AlCambiarTexto.en(binding.etCorreo, () -> viewModel.limpiarError(ValidadorUsuario.Campo.CORREO));
        AlCambiarTexto.en(binding.etColegiatura, () -> viewModel.limpiarError(ValidadorUsuario.Campo.COLEGIATURA));
        AlCambiarTexto.en(binding.etPassword, () -> viewModel.limpiarError(ValidadorUsuario.Campo.PASSWORD));

        Bundle args = getArguments();
        idUsuario = args != null ? args.getInt(ARG_ID, 0) : 0;
        if (idUsuario > 0 && savedInstanceState == null) llenarParaEditar(args);
        if (idUsuario > 0) configurarModoEdicion(args);
        ConfirmarSalida.registrar(this, () -> hayCambios(args));

        binding.btnCrear.setOnClickListener(v -> {
            String nombre = texto(binding.etNombre.getText());
            String correo = texto(binding.etCorreo.getText());
            String rolApi = rol != null ? rol.getValorApi() : null;
            String cip = texto(binding.etColegiatura.getText());
            String clave = binding.etPassword.getText() != null ? binding.etPassword.getText().toString() : "";
            if (idUsuario > 0) viewModel.editar(idUsuario, nombre, correo, rolApi, cip, clave);
            else viewModel.crear(nombre, correo, rolApi, cip, clave);
        });

        viewModel.getErrores().observe(getViewLifecycleOwner(), this::renderErrores);
        viewModel.getGuardado().observe(getViewLifecycleOwner(), this::renderGuardado);
        viewModel.getCreado().observe(getViewLifecycleOwner(), e -> {
            UsuarioResponse u = e.consumir();
            if (u != null) volver(u);
        });
    }

    /** Al crear se compara con un formulario vacío; al editar, con los datos actuales de la cuenta. */
    private boolean hayCambios(@Nullable Bundle args) {
        boolean editando = idUsuario > 0 && args != null;
        String[] iniciales = editando
                ? new String[]{args.getString(ARG_NOMBRE), args.getString(ARG_CORREO),
                               args.getString(ARG_COLEGIATURA), "", args.getString(ARG_ROL)}
                : new String[]{"", "", "", "", null};
        String[] actuales = {texto(binding.etNombre.getText()), texto(binding.etCorreo.getText()),
                texto(binding.etColegiatura.getText()),
                binding.etPassword.getText() != null ? binding.etPassword.getText().toString() : "",
                rol != null ? rol.getValorApi() : null};
        return CamposFormulario.cambiaron(iniciales, actuales);
    }

    /** Datos actuales de la cuenta (solo la primera vez: tras rotar, los campos ya conservan lo escrito). */
    private void llenarParaEditar(@NonNull Bundle args) {
        binding.etNombre.setText(args.getString(ARG_NOMBRE));
        binding.etCorreo.setText(args.getString(ARG_CORREO));
        binding.etColegiatura.setText(args.getString(ARG_COLEGIATURA));
        Rol actual = Rol.desdeApi(args.getString(ARG_ROL));
        if (actual != null) binding.actRol.setText(getString(actual.getEtiqueta()), false);
    }

    private void configurarModoEdicion(@NonNull Bundle args) {
        if (rol == null) rol = Rol.desdeApi(args.getString(ARG_ROL));
        ActionBar barra = ((AppCompatActivity) requireActivity()).getSupportActionBar();
        if (barra != null) barra.setTitle(R.string.usuario_editar_titulo);
        binding.tilPassword.setHint(getString(R.string.usuario_password_nueva));
        binding.tilPassword.setHelperText(getString(R.string.usuario_password_nueva_ayuda));
        int bloqueado = args.getInt(ARG_ROL_BLOQUEADO, 0);
        if (bloqueado != 0) {
            binding.tilRol.setEnabled(false);
            binding.tilRol.setHelperText(getString(bloqueado));
        }
        binding.btnCrear.setText(R.string.usuario_guardar);
        binding.btnCrear.setIcon(null); // el «+» es de «Crear usuario»
    }

    private void renderErrores(@Nullable Map<ValidadorUsuario.Campo, Integer> errores) {
        Map<ValidadorUsuario.Campo, Integer> e = errores != null ? errores : Collections.emptyMap();
        error(binding.tilNombre, e.get(ValidadorUsuario.Campo.NOMBRE));
        error(binding.tilCorreo, e.get(ValidadorUsuario.Campo.CORREO));
        error(binding.tilRol, e.get(ValidadorUsuario.Campo.ROL));
        error(binding.tilColegiatura, e.get(ValidadorUsuario.Campo.COLEGIATURA));
        error(binding.tilPassword, e.get(ValidadorUsuario.Campo.PASSWORD));
    }

    private void error(@NonNull TextInputLayout til, @Nullable Integer mensaje) {
        til.setError(mensaje != null ? getString(mensaje) : null);
    }

    private void renderGuardado(@Nullable Resource<UsuarioResponse> r) {
        boolean cargando = r != null && r.isLoading();
        binding.progreso.setVisibility(cargando ? View.VISIBLE : View.GONE);
        binding.btnCrear.setEnabled(!cargando);
        if (idUsuario > 0) binding.btnCrear.setText(cargando ? R.string.usuario_guardando : R.string.usuario_guardar);
        else binding.btnCrear.setText(cargando ? R.string.usuario_creando : R.string.usuario_crear);
        if (cargando) binding.tvError.setVisibility(View.GONE);
        if (r != null && r.status == Resource.Status.ERROR && r.error != null) {
            binding.tvError.setText(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
            binding.tvError.setVisibility(View.VISIBLE);
            binding.scroll.post(() -> {
                if (binding != null) binding.scroll.smoothScrollTo(0, 0);
            });
        }
    }

    /** Vuelve a la lista y deja el mensaje de éxito para mostrarlo allá. */
    private void volver(@NonNull UsuarioResponse u) {
        NavController nav = NavHostFragment.findNavController(this);
        NavBackStackEntry anterior = nav.getPreviousBackStackEntry();
        if (anterior != null) {
            anterior.getSavedStateHandle().set(UsuariosFragment.RESULTADO_MENSAJE, idUsuario > 0
                    ? getString(R.string.usuario_actualizado, u.nombre)
                    : getString(R.string.usuario_creado, u.nombre, u.correo));
        }
        nav.popBackStack();
    }

    @NonNull
    private static String texto(@Nullable CharSequence c) {
        return c != null ? c.toString() : "";
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
