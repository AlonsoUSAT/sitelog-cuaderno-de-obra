package pe.edu.usat.sitelog.ui.obras;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import androidx.navigation.fragment.NavHostFragment;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.EstadoObra;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.FragmentObrasBinding;
import pe.edu.usat.sitelog.ui.common.BannerSync;
import pe.edu.usat.sitelog.ui.obradetalle.ObraDetalleFragment;
import pe.edu.usat.sitelog.adapter.ObraAdapter;

/** Listado de obras asignadas con caché offline y Pull-to-Refresh (Módulo 2). */
public class ObrasFragment extends Fragment {

    private FragmentObrasBinding binding;
    private ObrasViewModel viewModel;
    private ObraAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentObrasBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(ObrasViewModel.class);

        adapter = new ObraAdapter(this::abrirObra);
        binding.rvObras.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvObras.setAdapter(adapter);

        binding.swipeRefresh.setColorSchemeResources(R.color.primary);
        binding.swipeRefresh.setOnRefreshListener(viewModel::refrescar);
        // El hijo directo del SwipeRefresh es un FrameLayout: se indica qué vista decide el scroll.
        binding.swipeRefresh.setOnChildScrollUpCallback((parent, child) ->
                binding.rvObras.getVisibility() == View.VISIBLE
                        ? binding.rvObras.canScrollVertically(-1)
                        : binding.scrollEstados.canScrollVertically(-1));
        binding.estadoError.btnReintentar.setOnClickListener(v -> viewModel.refrescar());

        // Solo el Administrador registra obras nuevas.
        boolean esAdmin = SessionManager.getInstance(requireContext()).getRol() == Rol.ADMINISTRADOR;
        binding.fabNuevaObra.setVisibility(esAdmin ? View.VISIBLE : View.GONE);
        binding.fabNuevaObra.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_obras_to_nuevaObra));
        binding.rvObras.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull androidx.recyclerview.widget.RecyclerView rv, int dx, int dy) {
                if (dy > 0) binding.fabNuevaObra.shrink();
                else if (dy < 0) binding.fabNuevaObra.extend();
            }
        });

        binding.chipFiltroEstadoObra.setOnClickListener(v -> mostrarMenuEstado());
        binding.chipFiltroVencidoObra.setOnClickListener(v ->
                viewModel.filtrarPlazoVencido(binding.chipFiltroVencidoObra.isChecked()));
        binding.chipLimpiarFiltrosObra.setOnClickListener(v -> viewModel.limpiarFiltros());
        viewModel.getFiltro().observe(getViewLifecycleOwner(), this::renderFiltro);

        viewModel.getUiState().observe(getViewLifecycleOwner(), this::render);
        viewModel.getPendientes().observe(getViewLifecycleOwner(), p -> renderBanner());
        viewModel.getSincronizando().observe(getViewLifecycleOwner(), s -> renderBanner());
        viewModel.getUltimaSync().observe(getViewLifecycleOwner(), u -> renderBanner());
    }

    /** Banner de offline + operaciones pendientes + última sincronización (Módulos 5 y 6). */
    private void renderBanner() {
        if (binding == null) return;
        ObrasUiState estado = viewModel.getUiState().getValue();
        Integer pendientes = viewModel.getPendientes().getValue();
        BannerSync.render(binding.bannerSync.getRoot(), binding.bannerSync.ivIcono,
                binding.bannerSync.tvTitulo, binding.bannerSync.tvDetalle,
                estado != null && estado.sinConexion,
                pendientes != null ? pendientes : 0,
                Boolean.TRUE.equals(viewModel.getSincronizando().getValue()),
                viewModel.getUltimaSync().getValue());
    }

    private void renderFiltro(@NonNull FiltroObras f) {
        binding.chipFiltroEstadoObra.setChecked(f.estado != null);
        binding.chipFiltroEstadoObra.setText(f.estado != null ? f.estado.getValorApi() : getString(R.string.filtro_estado));
        binding.chipFiltroVencidoObra.setChecked(f.soloPlazoVencido);
        binding.chipLimpiarFiltrosObra.setVisibility(f.activo() ? View.VISIBLE : View.GONE);
    }

    /** Estados de obra que define el backend (En ejecución, Con observaciones, Paralizada, Concluida). */
    private void mostrarMenuEstado() {
        PopupMenu menu = new PopupMenu(requireContext(), binding.chipFiltroEstadoObra);
        menu.getMenu().add(Menu.NONE, -1, 0, R.string.filtro_todos);
        EstadoObra[] estados = EstadoObra.values();
        for (int i = 0; i < estados.length; i++) {
            menu.getMenu().add(Menu.NONE, i, i + 1, estados[i].getValorApi());
        }
        menu.setOnMenuItemClickListener(item -> {
            int i = item.getItemId();
            viewModel.filtrarEstado(i >= 0 ? estados[i] : null);
            return true;
        });
        // El chip no debe quedar marcado por el toque: lo decide el filtro del ViewModel.
        menu.setOnDismissListener(m -> renderFiltro(viewModel.getFiltro().getValue() != null
                ? viewModel.getFiltro().getValue() : FiltroObras.NINGUNO));
        menu.show();
    }

    private void render(ObrasUiState estado) {
        adapter.submitList(estado.obras);
        binding.swipeRefresh.setRefreshing(estado.refrescando && estado.pantalla != ObrasUiState.Pantalla.CARGANDO);
        renderBanner();

        binding.rvObras.setVisibility(estado.pantalla == ObrasUiState.Pantalla.CONTENIDO ? View.VISIBLE : View.GONE);
        binding.pbCargando.setVisibility(estado.pantalla == ObrasUiState.Pantalla.CARGANDO ? View.VISIBLE : View.GONE);
        boolean conEstado = estado.pantalla == ObrasUiState.Pantalla.VACIO
                || estado.pantalla == ObrasUiState.Pantalla.ERROR;
        binding.scrollEstados.setVisibility(conEstado ? View.VISIBLE : View.GONE);
        binding.estadoVacio.getRoot().setVisibility(estado.pantalla == ObrasUiState.Pantalla.VACIO ? View.VISIBLE : View.GONE);
        binding.estadoError.getRoot().setVisibility(estado.pantalla == ObrasUiState.Pantalla.ERROR ? View.VISIBLE : View.GONE);

        if (estado.pantalla == ObrasUiState.Pantalla.VACIO) {
            binding.estadoVacio.tvTitulo.setText(estado.vacioPorFiltro ? R.string.obras_sin_resultados : R.string.obras_vacio_titulo);
            binding.estadoVacio.tvMensaje.setText(estado.vacioPorFiltro ? R.string.obras_sin_resultados_mensaje : R.string.obras_vacio_mensaje);
        }
        if (estado.pantalla == ObrasUiState.Pantalla.ERROR && estado.error != null) {
            boolean sinRed = estado.error.esDeConectividad();
            binding.estadoError.ivIcono.setImageResource(sinRed ? R.drawable.ic_cloud_off : R.drawable.ic_error_outline);
            binding.estadoError.tvTitulo.setText(sinRed ? R.string.obras_error_sin_cache : R.string.obras_error_titulo);
            binding.estadoError.tvMensaje.setText(ApiErrorMapper.mensajeParaUsuario(requireContext(), estado.error));
        }
    }

    private void abrirObra(ObraEntity obra) {
        NavHostFragment.findNavController(this).navigate(R.id.action_obras_to_obraDetalle,
                ObraDetalleFragment.argumentos(obra.getId(), obra.getCodigoContrato()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
