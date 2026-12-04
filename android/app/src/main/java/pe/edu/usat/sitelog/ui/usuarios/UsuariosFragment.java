package pe.edu.usat.sitelog.ui.usuarios;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.adapter.UsuarioAdapter;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.DialogUsuarioBinding;
import pe.edu.usat.sitelog.databinding.FragmentUsuariosBinding;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.util.Resource;

/** Administrador: cuentas del sistema; alta, edición, activación / desactivación y baja (sin registros). */
public class UsuariosFragment extends Fragment {

    /** Clave con la que «Nuevo usuario» deja el mensaje de éxito al volver. */
    public static final String RESULTADO_MENSAJE = "usuario_creado";

    private FragmentUsuariosBinding binding;
    private UsuariosViewModel viewModel;
    private UsuarioAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentUsuariosBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(UsuariosViewModel.class);

        adapter = new UsuarioAdapter(this::opciones);
        binding.rvUsuarios.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvUsuarios.setAdapter(adapter);
        binding.swipeRefresh.setColorSchemeResources(R.color.primary);
        binding.swipeRefresh.setOnRefreshListener(viewModel::cargar);
        binding.estadoError.btnReintentar.setOnClickListener(v -> viewModel.cargar());
        binding.fabNuevoUsuario.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_usuarios_to_nuevoUsuario));

        viewModel.getUsuarios().observe(getViewLifecycleOwner(), this::render);
        viewModel.getCambio().observe(getViewLifecycleOwner(), r -> {
            if (r != null && r.status == Resource.Status.ERROR && r.error != null) {
                Snackbar.make(binding.getRoot(), ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error),
                        Snackbar.LENGTH_LONG).show();
            }
        });
        viewModel.getCambioHecho().observe(getViewLifecycleOwner(), e -> {
            UsuarioResponse u = e.consumir();
            if (u != null) {
                Snackbar.make(binding.getRoot(), getString(u.estaActivo() ? R.string.usuarios_activado
                        : R.string.usuarios_desactivado, u.nombre), Snackbar.LENGTH_LONG).show();
            }
        });
        viewModel.getEliminado().observe(getViewLifecycleOwner(), e -> {
            UsuarioResponse u = e.consumir();
            if (u != null) {
                Snackbar.make(binding.getRoot(), getString(R.string.usuarios_eliminado, u.nombre),
                        Snackbar.LENGTH_LONG).show();
            }
        });

        // Mensaje que deja «Nuevo usuario» al volver.
        NavBackStackEntry entrada = NavHostFragment.findNavController(this).getCurrentBackStackEntry();
        if (entrada != null) {
            entrada.getSavedStateHandle().<String>getLiveData(RESULTADO_MENSAJE).observe(getViewLifecycleOwner(), m -> {
                if (m == null) return;
                entrada.getSavedStateHandle().remove(RESULTADO_MENSAJE);
                Snackbar.make(binding.getRoot(), m, Snackbar.LENGTH_LONG).show();
                viewModel.cargar();
            });
        }
    }

    private void render(@Nullable Resource<List<UsuarioResponse>> r) {
        if (r == null || binding == null) return;
        boolean cargando = r.isLoading();
        List<UsuarioResponse> lista = r.data;
        boolean hayDatos = lista != null && !lista.isEmpty();
        if (r.status == Resource.Status.SUCCESS) adapter.submitList(lista);
        binding.swipeRefresh.setRefreshing(cargando && adapter.getItemCount() > 0);
        binding.pbCargando.setVisibility(cargando && adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
        boolean error = r.status == Resource.Status.ERROR && adapter.getItemCount() == 0;
        binding.estadoError.getRoot().setVisibility(error ? View.VISIBLE : View.GONE);
        binding.rvUsuarios.setVisibility(error ? View.GONE : View.VISIBLE);
        if (error && r.error != null) {
            binding.estadoError.tvTitulo.setText(R.string.usuarios_error_titulo);
            binding.estadoError.tvMensaje.setText(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
        } else if (r.status == Resource.Status.ERROR && r.error != null) {
            Snackbar.make(binding.getRoot(), ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error),
                    Snackbar.LENGTH_LONG).show();
        }
        binding.tvResumen.setVisibility(hayDatos ? View.VISIBLE : View.GONE);
        if (hayDatos) {
            binding.tvResumen.setText(getResources().getQuantityString(R.plurals.usuarios_total, lista.size(), lista.size()));
        }
    }

    /** Detalle de la cuenta con sus acciones: Editar, Activar/Desactivar y Eliminar. */
    private void opciones(@NonNull UsuarioResponse u) {
        Rol rol = Rol.desdeApi(u.rol);
        DialogUsuarioBinding vista = DialogUsuarioBinding.inflate(getLayoutInflater());
        vista.tvDetalle.setText(getString(R.string.usuarios_detalle, u.correo,
                rol != null ? getString(rol.getEtiqueta()) : u.rol,
                u.colegiatura != null && !u.colegiatura.isEmpty() ? u.colegiatura : "—",
                u.obraActual != null ? u.obraActual : getString(R.string.usuarios_ninguna)));
        AlertDialog dialogo = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(u.nombre)
                .setView(vista.getRoot())
                .setNegativeButton(R.string.accion_cerrar, null)
                .create();

        boolean esYo = u.id == SessionManager.getInstance(requireContext()).getUserId();
        vista.btnEditar.setOnClickListener(v -> {
            dialogo.dismiss();
            // El rol no cambia en la propia cuenta ni en una que ya tiene registros (el servidor lo vuelve a validar).
            int rolBloqueado = esYo ? R.string.usuario_rol_propio
                    : (u.tieneRegistros ? R.string.usuario_rol_bloqueado : 0);
            NavHostFragment.findNavController(this).navigate(R.id.action_usuarios_to_nuevoUsuario,
                    NuevoUsuarioFragment.argumentosEdicion(u, rolBloqueado));
        });

        if (esYo) {
            vista.btnEstado.setVisibility(View.GONE);
            vista.btnEliminar.setVisibility(View.GONE);
            vista.tvNota.setText(R.string.usuarios_tu_cuenta);
            vista.tvNota.setVisibility(View.VISIBLE);
        } else {
            vista.btnEstado.setText(u.estaActivo() ? R.string.usuarios_desactivar : R.string.usuarios_activar);
            vista.btnEstado.setOnClickListener(v -> {
                dialogo.dismiss();
                if (u.estaActivo()) confirmarDesactivar(u);
                else viewModel.cambiarEstado(u, true);
            });
            // Solo se borra una cuenta que nunca registró nada; las demás se desactivan.
            vista.btnEliminar.setVisibility(u.tieneRegistros ? View.GONE : View.VISIBLE);
            vista.btnEliminar.setOnClickListener(v -> {
                dialogo.dismiss();
                confirmarEliminar(u);
            });
            if (u.tieneRegistros) {
                vista.tvNota.setText(R.string.usuarios_no_eliminable);
                vista.tvNota.setVisibility(View.VISIBLE);
            }
        }
        dialogo.show();
    }

    private void confirmarEliminar(@NonNull UsuarioResponse u) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.usuarios_eliminar_titulo)
                .setMessage(getString(R.string.usuarios_eliminar_mensaje, u.nombre))
                .setPositiveButton(R.string.usuarios_eliminar, (d, w) -> viewModel.eliminar(u))
                .setNegativeButton(R.string.accion_cancelar, null)
                .show();
    }

    private void confirmarDesactivar(@NonNull UsuarioResponse u) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.usuarios_desactivar_titulo)
                .setMessage(getString(R.string.usuarios_desactivar_mensaje, u.nombre))
                .setPositiveButton(R.string.usuarios_desactivar, (d, w) -> viewModel.cambiarEstado(u, false))
                .setNegativeButton(R.string.accion_cancelar, null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
