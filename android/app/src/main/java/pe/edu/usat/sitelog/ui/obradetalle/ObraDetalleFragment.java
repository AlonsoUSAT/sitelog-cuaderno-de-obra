package pe.edu.usat.sitelog.ui.obradetalle;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.util.Pair;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.snackbar.Snackbar;

import java.util.Calendar;
import java.util.TimeZone;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.remote.api.RecursosProtegidos;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.FragmentObraDetalleBinding;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.EstadoObra;
import pe.edu.usat.sitelog.data.local.relation.ConteoAsientos;
import pe.edu.usat.sitelog.ui.estadoobra.EstadoObraDialogFragment;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.model.TipoAsiento;
import pe.edu.usat.sitelog.data.repository.AsientoRepository.FiltroAsientos;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.ui.asignacion.AsignacionDialogFragment;
import pe.edu.usat.sitelog.ui.frente.FrenteDialogFragment;
import pe.edu.usat.sitelog.ui.asiento.detalle.AsientoDetalleFragment;
import pe.edu.usat.sitelog.ui.asiento.registro.RegistroAsientoFragment;
import pe.edu.usat.sitelog.ui.common.BannerSync;
import pe.edu.usat.sitelog.ui.common.ViewModelFactories;
import pe.edu.usat.sitelog.ui.ficha.FichaFragment;
import pe.edu.usat.sitelog.ui.mapa.MapaObraFragment;
import pe.edu.usat.sitelog.util.FechaUtils;
import pe.edu.usat.sitelog.adapter.AsientoAdapter;

/** Detalle de obra: resumen, filtros y lista cronológica de asientos (Módulo 2). */
public class ObraDetalleFragment extends Fragment {

    public static final String ARG_ID_OBRA = "idObra";
    public static final String ARG_CODIGO_OBRA = "codigoObra";
    private static final String ARG_MENSAJE_INICIAL = "mensajeInicial";
    /** Clave del SavedStateHandle por la que otras pantallas devuelven un mensaje a mostrar. */
    public static final String RESULTADO_MENSAJE = "mensaje";

    /** Se puede redactar en esta obra (rol con permiso y obra vigente, no concluida ni anterior). */
    private boolean puedeRedactarAqui;
    /** Volvió del formulario con un asiento nuevo: la lista sube al inicio. */
    private boolean irAlInicio;

    private FragmentObraDetalleBinding binding;
    private ObraDetalleViewModel viewModel;
    private AsientoAdapter adapter;

    public static Bundle argumentos(int idObra, @NonNull String codigoObra) {
        Bundle args = new Bundle();
        args.putInt(ARG_ID_OBRA, idObra);
        args.putString(ARG_CODIGO_OBRA, codigoObra);
        return args;
    }

    /** Abre la obra y muestra una vez un mensaje (p. ej. «Obra registrada…» tras crearla). */
    public static Bundle argumentosConMensaje(int idObra, @NonNull String codigoObra, @NonNull String mensaje) {
        Bundle args = argumentos(idObra, codigoObra);
        args.putString(ARG_MENSAJE_INICIAL, mensaje);
        return args;
    }

    /** Deja un mensaje para mostrarlo en el detalle de obra cuando el usuario vuelva a él. */
    public static void publicarMensaje(@NonNull Fragment origen, @NonNull String mensaje) {
        NavHostFragment.findNavController(origen).getBackStackEntry(R.id.obraDetalleFragment)
                .getSavedStateHandle().set(RESULTADO_MENSAJE, mensaje);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentObraDetalleBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        int idObra = requireArguments().getInt(ARG_ID_OBRA);
        viewModel = new ViewModelProvider(this, ViewModelFactories.de(
                requireActivity().getApplication(), ObraDetalleViewModel.class,
                app -> new ObraDetalleViewModel(app, idObra))).get(ObraDetalleViewModel.class);

        adapter = new AsientoAdapter(this::abrirAsiento, requireArguments().getString(ARG_CODIGO_OBRA));
        binding.rvAsientos.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAsientos.setAdapter(adapter);

        binding.swipeRefresh.setColorSchemeResources(R.color.primary);
        binding.swipeRefresh.setOnRefreshListener(viewModel::refrescar);
        binding.swipeRefresh.setOnChildScrollUpCallback((parent, child) ->
                binding.rvAsientos.getVisibility() == View.VISIBLE
                        ? binding.rvAsientos.canScrollVertically(-1)
                        : binding.scrollEstados.canScrollVertically(-1));
        binding.estadoError.btnReintentar.setOnClickListener(v -> viewModel.refrescar());

        configurarFiltros();

        binding.fabNuevoAsiento.setVisibility(viewModel.puedeRedactar() ? View.VISIBLE : View.GONE);
        // El Supervisor solo registra Instrucciones: su botón lo dice así.
        if (SessionManager.getInstance(requireContext()).getRol() == Rol.SUPERVISOR) {
            binding.fabNuevoAsiento.setText(R.string.instruccion_nueva);
        }
        binding.fabNuevoAsiento.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(
                R.id.action_obraDetalle_to_registroAsiento,
                RegistroAsientoFragment.argumentos(idObra, 0, 0)));
        binding.rvAsientos.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull androidx.recyclerview.widget.RecyclerView rv, int dx, int dy) {
                if (dy > 0) binding.fabNuevoAsiento.shrink();
                else if (dy < 0) binding.fabNuevoAsiento.extend();
            }
        });

        viewModel.getObra().observe(getViewLifecycleOwner(), this::renderObra);
        viewModel.getConteo().observe(getViewLifecycleOwner(), c -> renderResumen());
        viewModel.getEstadoLista().observe(getViewLifecycleOwner(), this::renderLista);
        viewModel.getPendientes().observe(getViewLifecycleOwner(), p -> renderBanner());
        viewModel.getSincronizando().observe(getViewLifecycleOwner(), s -> renderBanner());
        viewModel.getUltimaSync().observe(getViewLifecycleOwner(), u -> renderBanner());
        viewModel.getEnviadosEnSegundoPlano().observe(getViewLifecycleOwner(), e -> {
            Integer n = e.consumir();
            if (n != null) {
                Snackbar.make(binding.getRoot(), getResources().getQuantityString(
                        R.plurals.sync_segundo_plano, n, n), Snackbar.LENGTH_LONG).show();
            }
        });
        viewModel.getFiltro().observe(getViewLifecycleOwner(), this::renderFiltros);

        escucharMensajes();
        String mensajeInicial = requireArguments().getString(ARG_MENSAJE_INICIAL);
        if (mensajeInicial != null) {
            requireArguments().remove(ARG_MENSAJE_INICIAL); // solo la primera vez
            Snackbar.make(binding.getRoot(), mensajeInicial, Snackbar.LENGTH_LONG).show();
        }

        // Módulo 7: mapa de la obra con geocercas y asientos.
        String codigo = requireArguments().getString(ARG_CODIGO_OBRA, "");
        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
                inflater.inflate(R.menu.menu_obra_detalle, menu);
                // Módulo 2: solo el Administrador asigna responsables; el reporte es para Supervisor y Administrador.
                Rol rol = SessionManager.getInstance(requireContext()).getRol();
                // Una obra Concluida queda en solo lectura: sin asignar, agregar frentes ni cambiar su estado.
                boolean editable = rol == Rol.ADMINISTRADOR && !obraConcluida();
                menu.findItem(R.id.action_asignar).setVisible(editable);
                menu.findItem(R.id.action_agregar_frente).setVisible(editable);
                menu.findItem(R.id.action_cambiar_estado).setVisible(editable);
                menu.findItem(R.id.action_reporte).setVisible(rol == Rol.ADMINISTRADOR || rol == Rol.SUPERVISOR);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.action_mapa) {
                    NavHostFragment.findNavController(ObraDetalleFragment.this).navigate(
                            R.id.action_obraDetalle_to_mapaObra, MapaObraFragment.argumentos(idObra, codigo));
                    return true;
                }
                if (item.getItemId() == R.id.action_reporte) {
                    NavHostFragment.findNavController(ObraDetalleFragment.this).navigate(
                            R.id.action_obraDetalle_to_reporte, FichaFragment.argumentosDocumento(
                                    RecursosProtegidos.urlReporteObra(idObra), getString(R.string.reporte_titulo, codigo)));
                    return true;
                }
                if (item.getItemId() == R.id.action_asignar) {
                    abrirAsignacion();
                    return true;
                }
                if (item.getItemId() == R.id.action_cambiar_estado) {
                    if (getChildFragmentManager().findFragmentByTag(EstadoObraDialogFragment.TAG) == null) {
                        ObraEntity obra = viewModel.getObra().getValue();
                        EstadoObraDialogFragment.nuevo(idObra, obra != null ? obra.getEstado() : null)
                                .show(getChildFragmentManager(), EstadoObraDialogFragment.TAG);
                    }
                    return true;
                }
                if (item.getItemId() == R.id.action_agregar_frente) {
                    if (getChildFragmentManager().findFragmentByTag(FrenteDialogFragment.TAG) == null) {
                        FrenteDialogFragment.nuevo(idObra).show(getChildFragmentManager(), FrenteDialogFragment.TAG);
                    }
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        getChildFragmentManager().setFragmentResultListener(AsignacionDialogFragment.RESULTADO,
                getViewLifecycleOwner(), (clave, resultado) ->
                        Snackbar.make(binding.getRoot(), R.string.asignacion_ok, Snackbar.LENGTH_LONG).show());
        getChildFragmentManager().setFragmentResultListener(EstadoObraDialogFragment.RESULTADO,
                getViewLifecycleOwner(), (clave, resultado) ->
                        Snackbar.make(binding.getRoot(), R.string.estado_obra_ok, Snackbar.LENGTH_LONG).show());
        getChildFragmentManager().setFragmentResultListener(FrenteDialogFragment.RESULTADO,
                getViewLifecycleOwner(), (clave, resultado) ->
                        Snackbar.make(binding.getRoot(), R.string.frente_ok, Snackbar.LENGTH_LONG).show());
    }

    private void abrirAsignacion() {
        if (getChildFragmentManager().findFragmentByTag(AsignacionDialogFragment.TAG) != null) return;
        ObraEntity obra = viewModel.getObra().getValue();
        AsignacionDialogFragment.nueva(viewModel.getIdObra(),
                obra != null ? obra.getIdResidente() : null,
                obra != null ? obra.getIdSupervisor() : null,
                obra != null ? obra.getAdministradorNombre() : null)
                .show(getChildFragmentManager(), AsignacionDialogFragment.TAG);
    }

    // ------------------------------------------------------------------ Render

    private void renderObra(@Nullable ObraEntity obra) {
        if (obra == null) return;
        binding.tvNombreObra.setText(obra.getNombre());
        EstadoObra estado = EstadoObra.desdeApi(obra.getEstado());
        renderResumen();

        // Obra anterior u obra Concluida: se consulta, pero ya no se registran ni responden asientos.
        boolean concluida = estado == EstadoObra.CONCLUIDA;
        boolean vigente = obra.isAsignacionVigente() && !concluida;
        binding.tvObraAnterior.setVisibility(vigente ? View.GONE : View.VISIBLE);
        if (concluida) {
            binding.tvObraAnterior.setText(R.string.obra_concluida_banner);
        } else if (!vigente) {
            Long finMs = FechaUtils.isoAEpoch(obra.getAsignacionFin());
            String fin = finMs != null ? FechaUtils.formatoFecha(finMs) : null;
            binding.tvObraAnterior.setText(fin != null ? getString(R.string.obra_anterior_banner, fin)
                    : getString(R.string.obra_anterior_banner_sin_fecha));
        }
        puedeRedactarAqui = viewModel.puedeRedactar() && vigente;
        binding.fabNuevoAsiento.setVisibility(puedeRedactarAqui ? View.VISIBLE : View.GONE);
        // El mensaje de lista vacía depende de si aquí se puede redactar (obra concluida o anterior: no).
        ObraDetalleViewModel.EstadoLista actual = viewModel.getEstadoLista().getValue();
        if (actual != null) renderLista(actual);
        requireActivity().invalidateMenu(); // el menú depende del estado de la obra
    }

    private boolean obraConcluida() {
        ObraEntity obra = viewModel.getObra().getValue();
        return obra != null && EstadoObra.desdeApi(obra.getEstado()) == EstadoObra.CONCLUIDA;
    }

    /**
     * Estado y conteos de la cabecera. Los conteos salen de Room (los mismos asientos que la lista), así
     * que se actualizan apenas se registra, observa o cierra un asiento, sin esperar a refrescar las obras.
     * «Con observaciones» se recalcula con la misma regla del servidor: obra en ejecución con algún Observado.
     */
    private void renderResumen() {
        ObraEntity obra = viewModel.getObra().getValue();
        if (obra == null || binding == null) return;
        ConteoAsientos c = viewModel.getConteo().getValue();
        int registrados = c != null ? c.registrados : obra.getRegistrados();
        int observados = c != null ? c.observados : obra.getObservados();
        int cerrados = c != null ? c.cerrados : obra.getCerrados();

        EstadoObra estado = EstadoObra.desdeApi(obra.getEstado());
        if (c != null && estado == EstadoObra.EN_EJECUCION && observados > 0) estado = EstadoObra.CON_OBSERVACIONES;
        if (c != null && estado == EstadoObra.CON_OBSERVACIONES && observados == 0) estado = EstadoObra.EN_EJECUCION;
        int color = androidx.core.content.ContextCompat.getColor(requireContext(),
                estado != null ? estado.getColor() : R.color.text_secondary);
        binding.chipEstadoObra.setText(estado != null ? estado.getValorApi() : obra.getEstado());
        binding.chipEstadoObra.setTextColor(color);
        binding.chipEstadoObra.setChipStrokeColor(android.content.res.ColorStateList.valueOf(color));
        binding.tvResumenObra.setText(getString(R.string.obra_resumen, registrados, observados, cerrados,
                getResources().getQuantityString(R.plurals.dias, obra.getPlazoAbsolucionDias(),
                        obra.getPlazoAbsolucionDias()))
                + "\n" + getString(R.string.obra_responsables_completo,
                nombreOSinAsignar(obra.getResidenteNombre()), nombreOSinAsignar(obra.getSupervisorNombre()),
                nombreOSinAsignar(obra.getAdministradorNombre())));
    }

    private String nombreOSinAsignar(@Nullable String nombre) {
        return nombre != null && !nombre.isEmpty() ? nombre : getString(R.string.obra_sin_asignar);
    }

    private void renderLista(ObraDetalleViewModel.EstadoLista estado) {
        // Tras registrar un asiento la lista vuelve al inicio para que se vea el nuevo (o el pendiente S/N).
        adapter.submitList(estado.asientos, () -> {
            if (irAlInicio && binding != null && estado.asientos != null && !estado.asientos.isEmpty()) {
                irAlInicio = false;
                binding.rvAsientos.scrollToPosition(0);
            }
        });
        binding.swipeRefresh.setRefreshing(estado.refrescando
                && estado.pantalla != ObraDetalleViewModel.EstadoLista.Pantalla.CARGANDO);
        renderBanner();

        ObraDetalleViewModel.EstadoLista.Pantalla p = estado.pantalla;
        binding.rvAsientos.setVisibility(p == ObraDetalleViewModel.EstadoLista.Pantalla.CONTENIDO ? View.VISIBLE : View.GONE);
        binding.pbCargando.setVisibility(p == ObraDetalleViewModel.EstadoLista.Pantalla.CARGANDO ? View.VISIBLE : View.GONE);
        boolean vacio = p == ObraDetalleViewModel.EstadoLista.Pantalla.VACIO
                || p == ObraDetalleViewModel.EstadoLista.Pantalla.SIN_RESULTADOS;
        boolean error = p == ObraDetalleViewModel.EstadoLista.Pantalla.ERROR;
        binding.scrollEstados.setVisibility(vacio || error ? View.VISIBLE : View.GONE);
        binding.estadoVacio.getRoot().setVisibility(vacio ? View.VISIBLE : View.GONE);
        binding.estadoError.getRoot().setVisibility(error ? View.VISIBLE : View.GONE);

        if (vacio) {
            boolean porFiltro = p == ObraDetalleViewModel.EstadoLista.Pantalla.SIN_RESULTADOS;
            binding.estadoVacio.tvTitulo.setText(porFiltro ? R.string.asientos_sin_resultados : R.string.asientos_vacio_titulo);
            binding.estadoVacio.tvMensaje.setText(porFiltro ? R.string.asientos_sin_resultados_mensaje
                    : (puedeRedactarAqui ? R.string.asientos_vacio_mensaje_autor : R.string.asientos_vacio_mensaje));
        }
        if (error && estado.error != null) {
            boolean sinRed = estado.error.esDeConectividad();
            binding.estadoError.ivIcono.setImageResource(sinRed ? R.drawable.ic_cloud_off : R.drawable.ic_error_outline);
            binding.estadoError.tvTitulo.setText(sinRed ? R.string.asientos_error_sin_cache : R.string.asientos_error_titulo);
            binding.estadoError.tvMensaje.setText(ApiErrorMapper.mensajeParaUsuario(requireContext(), estado.error));
        }
    }

    /** Banner de offline + operaciones pendientes + última sincronización (Módulos 5 y 6). */
    private void renderBanner() {
        if (binding == null) return;
        ObraDetalleViewModel.EstadoLista estado = viewModel.getEstadoLista().getValue();
        Integer pendientes = viewModel.getPendientes().getValue();
        BannerSync.render(binding.bannerSync.getRoot(), binding.bannerSync.ivIcono,
                binding.bannerSync.tvTitulo, binding.bannerSync.tvDetalle,
                estado != null && estado.sinConexion,
                pendientes != null ? pendientes : 0,
                Boolean.TRUE.equals(viewModel.getSincronizando().getValue()),
                viewModel.getUltimaSync().getValue());
    }

    // ------------------------------------------------------------------ Filtros

    private void configurarFiltros() {
        binding.chipFiltroEstado.setOnClickListener(v -> mostrarMenuEstado());
        binding.chipFiltroTipo.setOnClickListener(v -> mostrarMenuTipo());
        binding.chipFiltroVencido.setOnClickListener(v ->
                viewModel.filtrarPlazoVencido(binding.chipFiltroVencido.isChecked()));
        binding.chipFiltroFechas.setOnClickListener(v -> mostrarSelectorFechas());
        binding.chipLimpiarFiltros.setOnClickListener(v -> viewModel.limpiarFiltros());
    }

    private void renderFiltros(FiltroAsientos f) {
        binding.chipFiltroEstado.setChecked(f.estado != null);
        binding.chipFiltroEstado.setText(f.estado != null ? getString(f.estado.getEtiqueta()) : getString(R.string.filtro_estado));
        binding.chipFiltroTipo.setChecked(f.tipo != null);
        binding.chipFiltroTipo.setText(f.tipo != null ? getString(f.tipo.getEtiqueta()) : getString(R.string.filtro_tipo));
        binding.chipFiltroVencido.setChecked(f.soloPlazoVencido);
        boolean conFechas = f.desde != null && f.hasta != null;
        binding.chipFiltroFechas.setChecked(conFechas);
        binding.chipFiltroFechas.setText(conFechas
                ? getString(R.string.filtro_rango, FechaUtils.formatoFecha(f.desde), FechaUtils.formatoFecha(f.hasta))
                : getString(R.string.filtro_fechas));
        binding.chipLimpiarFiltros.setVisibility(f.estaActivo() ? View.VISIBLE : View.GONE);
    }

    private void mostrarMenuEstado() {
        PopupMenu menu = new PopupMenu(requireContext(), binding.chipFiltroEstado);
        menu.getMenu().add(Menu.NONE, -1, 0, R.string.filtro_todos);
        EstadoAsiento[] estados = EstadoAsiento.values();
        for (int i = 0; i < estados.length; i++) {
            menu.getMenu().add(Menu.NONE, i, i + 1, estados[i].getEtiqueta());
        }
        menu.setOnMenuItemClickListener(item -> {
            viewModel.filtrarPorEstado(item.getItemId() >= 0 ? estados[item.getItemId()] : null);
            return true;
        });
        menu.setOnDismissListener(m -> renderFiltros(viewModel.getFiltro().getValue()));
        menu.show();
    }

    private void mostrarMenuTipo() {
        PopupMenu menu = new PopupMenu(requireContext(), binding.chipFiltroTipo);
        menu.getMenu().add(Menu.NONE, -1, 0, R.string.filtro_todos);
        TipoAsiento[] tipos = TipoAsiento.values();
        for (int i = 0; i < tipos.length; i++) {
            menu.getMenu().add(Menu.NONE, i, i + 1, tipos[i].getEtiqueta());
        }
        menu.setOnMenuItemClickListener(item -> {
            viewModel.filtrarPorTipo(item.getItemId() >= 0 ? tipos[item.getItemId()] : null);
            return true;
        });
        menu.setOnDismissListener(m -> renderFiltros(viewModel.getFiltro().getValue()));
        menu.show();
    }

    private void mostrarSelectorFechas() {
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.filtro_fechas_titulo)
                .build();
        picker.addOnPositiveButtonClickListener(rango -> {
            if (rango.first == null || rango.second == null) return;
            // El selector devuelve medianoche UTC; se convierte al día local completo.
            viewModel.filtrarPorFechas(inicioDiaLocal(rango.first), inicioDiaLocal(rango.second) + 86_399_999L);
        });
        picker.addOnDismissListener(d -> renderFiltros(viewModel.getFiltro().getValue()));
        picker.show(getChildFragmentManager(), "rango_fechas");
    }

    private static long inicioDiaLocal(long medianocheUtc) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(medianocheUtc);
        Calendar local = Calendar.getInstance();
        local.clear();
        local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        return local.getTimeInMillis();
    }

    // ------------------------------------------------------------------ Navegación

    private void abrirAsiento(@NonNull AsientoConEnvio item) {
        NavHostFragment.findNavController(this).navigate(R.id.action_obraDetalle_to_asientoDetalle,
                AsientoDetalleFragment.argumentos(item.asiento.getLocalId()));
    }

    /** Muestra el mensaje que devuelve el formulario o el detalle al volver a esta pantalla. */
    private void escucharMensajes() {
        NavBackStackEntry entrada = NavHostFragment.findNavController(this)
                .getBackStackEntry(R.id.obraDetalleFragment);
        entrada.getSavedStateHandle().<String>getLiveData(RESULTADO_MENSAJE)
                .observe(getViewLifecycleOwner(), mensaje -> {
                    if (mensaje == null) return;
                    irAlInicio = true;
                    binding.rvAsientos.scrollToPosition(0);
                    Snackbar.make(binding.getRoot(), mensaje, Snackbar.LENGTH_LONG).show();
                    entrada.getSavedStateHandle().remove(RESULTADO_MENSAJE);
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
