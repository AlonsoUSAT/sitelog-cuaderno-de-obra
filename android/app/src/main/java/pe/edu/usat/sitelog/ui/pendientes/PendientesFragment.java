package pe.edu.usat.sitelog.ui.pendientes;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import java.util.List;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.adapter.PendientesAdapter;
import pe.edu.usat.sitelog.data.local.relation.PendienteConObra;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.FragmentPendientesBinding;
import pe.edu.usat.sitelog.domain.ClasificadorPendientes;
import pe.edu.usat.sitelog.ui.asiento.detalle.AsientoDetalleFragment;
import pe.edu.usat.sitelog.ui.obradetalle.ObraDetalleFragment;
import pe.edu.usat.sitelog.util.Resource;

/** Pestaña «Pendientes» de la barra inferior. Solo presentación: la lógica está en el ViewModel. */
public class PendientesFragment extends Fragment {

    private FragmentPendientesBinding binding;
    private PendientesViewModel viewModel;
    private PendientesAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPendientesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(PendientesViewModel.class);

        adapter = new PendientesAdapter(this::abrirAsiento);
        binding.rvPendientes.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvPendientes.setAdapter(adapter);

        binding.estadoVacio.tvTitulo.setText(R.string.pendientes_vacio_titulo);
        binding.estadoVacio.tvMensaje.setText(R.string.pendientes_vacio_mensaje);

        binding.swipeRefresh.setColorSchemeResources(R.color.primary);
        binding.swipeRefresh.setOnRefreshListener(viewModel::refrescar);
        binding.swipeRefresh.setOnChildScrollUpCallback((parent, child) ->
                binding.rvPendientes.getVisibility() == View.VISIBLE
                        ? binding.rvPendientes.canScrollVertically(-1)
                        : binding.scrollEstados.canScrollVertically(-1));
        binding.estadoError.btnReintentar.setOnClickListener(v -> viewModel.refrescar());

        viewModel.getGrupos().observe(getViewLifecycleOwner(), g -> render());
        viewModel.getEstadoRefresco().observe(getViewLifecycleOwner(), r -> render());
    }

    private void render() {
        if (binding == null) return;
        List<ClasificadorPendientes.Grupo> grupos = viewModel.getGrupos().getValue();
        Resource<Void> refresco = viewModel.getEstadoRefresco().getValue();
        boolean cargando = refresco != null && refresco.isLoading();
        boolean hayDatos = grupos != null && !grupos.isEmpty();
        boolean error = refresco != null && refresco.status == Resource.Status.ERROR && refresco.error != null;

        if (grupos != null) adapter.enviarGrupos(grupos);
        binding.swipeRefresh.setRefreshing(cargando && grupos != null);
        binding.pbCargando.setVisibility(cargando && grupos == null ? View.VISIBLE : View.GONE);

        binding.rvPendientes.setVisibility(hayDatos ? View.VISIBLE : View.GONE);
        // Sin datos: «Todo al día», o el error si ni siquiera se pudo actualizar.
        boolean mostrarError = !hayDatos && error;
        boolean mostrarVacio = !hayDatos && !error && !cargando && grupos != null;
        binding.scrollEstados.setVisibility(mostrarError || mostrarVacio ? View.VISIBLE : View.GONE);
        binding.estadoVacio.getRoot().setVisibility(mostrarVacio ? View.VISIBLE : View.GONE);
        binding.estadoError.getRoot().setVisibility(mostrarError ? View.VISIBLE : View.GONE);
        if (mostrarError) {
            boolean sinRed = refresco.error.esDeConectividad();
            binding.estadoError.ivIcono.setImageResource(sinRed ? R.drawable.ic_cloud_off : R.drawable.ic_error_outline);
            binding.estadoError.tvTitulo.setText(R.string.pendientes_error_titulo);
            binding.estadoError.tvMensaje.setText(ApiErrorMapper.mensajeParaUsuario(requireContext(), refresco.error));
        }

        // Con datos y error: se avisa que es lo guardado en el dispositivo (offline-first).
        boolean avisoCache = hayDatos && error;
        binding.tvAviso.setVisibility(avisoCache ? View.VISIBLE : View.GONE);
        if (avisoCache) {
            binding.tvAviso.setText(getString(R.string.pendientes_aviso_cache,
                    ApiErrorMapper.mensajeParaUsuario(requireContext(), refresco.error)));
        }
    }

    /**
     * Abre la obra y encima el asiento (igual que el deep link de una notificación): así «Atrás»
     * y los formularios de subsanación vuelven al detalle de la obra como en la navegación normal.
     */
    private void abrirAsiento(@NonNull PendienteConObra p) {
        NavController nav = NavHostFragment.findNavController(this);
        String codigo = p.codigoObra != null ? p.codigoObra : "";
        nav.navigate(R.id.action_pendientes_to_obraDetalle,
                ObraDetalleFragment.argumentos(p.asiento.getIdObra(), codigo));
        nav.navigate(R.id.asientoDetalleFragment,
                AsientoDetalleFragment.argumentosDesdePendientes(p.asiento.getLocalId()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
