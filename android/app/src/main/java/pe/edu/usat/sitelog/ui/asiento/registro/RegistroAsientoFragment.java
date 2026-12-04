package pe.edu.usat.sitelog.ui.asiento.registro;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.android.material.textfield.TextInputLayout;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.location.UbicacionLiveData;
import pe.edu.usat.sitelog.databinding.FragmentRegistroAsientoBinding;
import pe.edu.usat.sitelog.domain.GeocercaValidator;
import pe.edu.usat.sitelog.data.model.EstadoSync;
import pe.edu.usat.sitelog.data.model.TipoAsiento;
import pe.edu.usat.sitelog.data.repository.AsientoRepository.ResultadoGuardado;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.ui.common.ConfirmarSalida;
import pe.edu.usat.sitelog.ui.common.AsientoUi;
import pe.edu.usat.sitelog.ui.common.GeocercaUi;
import pe.edu.usat.sitelog.ui.common.ViewModelFactories;
import pe.edu.usat.sitelog.ui.obradetalle.ObraDetalleFragment;

/** Formulario de redacción de asiento con validación de geocerca (Módulo 3). */
public class RegistroAsientoFragment extends Fragment {

    public static final String ARG_ID_OBRA = "idObra";
    public static final String ARG_LOCAL_ID = "asientoLocalId";
    public static final String ARG_ID_REFERENCIA = "idReferencia";
    private static final String ESTADO_MODIFICADO = "modificado";

    /** ¿El usuario escribió o eligió algo que se perdería al salir? */
    private boolean modificado;
    private boolean prellenando;
    private boolean subsanacionPrellenada;

    private FragmentRegistroAsientoBinding binding;
    private RegistroAsientoViewModel viewModel;

    private List<TipoAsiento> tipos = new ArrayList<>();
    private List<FrenteEntity> frentes = new ArrayList<>();
    private final List<Integer> idsReferencia = new ArrayList<>();

    private final ActivityResultLauncher<String[]> permisoUbicacion = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), this::onPermisoResultado);

    /**
     * @param asientoLocalId borrador a editar, o 0 para uno nuevo
     * @param idReferencia   id de servidor del asiento observado a subsanar, o 0
     */
    public static Bundle argumentos(int idObra, long asientoLocalId, int idReferencia) {
        Bundle args = new Bundle();
        args.putInt(ARG_ID_OBRA, idObra);
        args.putLong(ARG_LOCAL_ID, asientoLocalId);
        args.putInt(ARG_ID_REFERENCIA, idReferencia);
        return args;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentRegistroAsientoBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = requireArguments();
        int idObra = args.getInt(ARG_ID_OBRA);
        long localId = args.getLong(ARG_LOCAL_ID);
        int idReferencia = args.getInt(ARG_ID_REFERENCIA);
        viewModel = new ViewModelProvider(this, ViewModelFactories.de(
                requireActivity().getApplication(), RegistroAsientoViewModel.class,
                app -> new RegistroAsientoViewModel(app, idObra, localId, idReferencia)))
                .get(RegistroAsientoViewModel.class);

        configurarTipos();
        configurarFrentes();
        configurarReferencias();

        if (savedInstanceState != null) modificado = savedInstanceState.getBoolean(ESTADO_MODIFICADO);
        binding.btnGuardarBorrador.setOnClickListener(v -> guardar(false));
        // Un asiento enviado ya no se puede modificar: se pide confirmación antes.
        binding.btnConfirmar.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.registro_confirmar_titulo)
                .setMessage(R.string.registro_confirmar_mensaje)
                .setPositiveButton(R.string.registro_confirmar_enviar, (d, w) -> guardar(true))
                .setNegativeButton(R.string.registro_confirmar_revisar, null)
                .show());
        // Con algo escrito, «Atrás» ofrece guardar el borrador, descartarlo o seguir editando.
        ConfirmarSalida.registrar(this, () -> modificado, () -> guardar(false));

        if (viewModel.esSubsanacion()) {
            binding.tvAviso.setVisibility(View.VISIBLE);
            binding.tvAviso.setText(R.string.registro_aviso_subsanacion);
            binding.tilReferencia.setHint(getString(R.string.registro_referencia_obligatoria));
        }

        viewModel.getEstadoGeocerca().observe(getViewLifecycleOwner(), this::renderGeocerca);
        viewModel.getErrores().observe(getViewLifecycleOwner(), this::renderErrores);
        // El error de un campo desaparece apenas se corrige.
        AlCambiarTexto.en(binding.etTitulo, () -> {
            viewModel.limpiarError(RegistroAsientoViewModel.Campo.TITULO);
            marcarCambio();
        });
        AlCambiarTexto.en(binding.etDescripcion, () -> {
            viewModel.limpiarError(RegistroAsientoViewModel.Campo.DESCRIPCION);
            marcarCambio();
        });
        viewModel.getGuardando().observe(getViewLifecycleOwner(), g -> actualizarBotones());
        viewModel.getBorradorExistente().observe(getViewLifecycleOwner(), this::prellenar);
        viewModel.getMensaje().observe(getViewLifecycleOwner(), e -> {
            Integer res = e.consumir();
            if (res != null) Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_LONG).show();
        });
        viewModel.getResultado().observe(getViewLifecycleOwner(), e -> {
            ResultadoGuardado r = e.consumir();
            if (r != null) onGuardado(r);
        });

        if (!tienePermisoUbicacion() && viewModel.debeSolicitarPermiso()) {
            solicitarPermiso();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // Al volver de Ajustes (permiso o GPS activado) se reintenta la ubicación.
        viewModel.reintentarUbicacion();
    }

    // ------------------------------------------------------------------ Campos

    private void configurarTipos() {
        tipos = viewModel.getTiposPermitidos();
        List<String> etiquetas = new ArrayList<>();
        for (TipoAsiento t : tipos) etiquetas.add(getString(t.getEtiqueta()));
        binding.actTipo.setAdapter(new ArrayAdapter<>(requireContext(), R.layout.item_dropdown, etiquetas));
        binding.actTipo.setOnItemClickListener((p, v, pos, id) -> {
            viewModel.seleccionarTipo(tipos.get(pos));
            marcarCambio();
        });
        viewModel.getTipo().observe(getViewLifecycleOwner(), t ->
                binding.actTipo.setText(t != null ? getString(t.getEtiqueta()) : "", false));

        // El Supervisor solo puede registrar Instrucciones: el tipo viene fijo y la pantalla se llama así.
        if (tipos.size() == 1 && tipos.get(0) == TipoAsiento.INSTRUCCION) {
            if (viewModel.getTipo().getValue() == null) viewModel.seleccionarTipo(TipoAsiento.INSTRUCCION);
            binding.tilTipo.setEndIconMode(TextInputLayout.END_ICON_NONE);
            binding.actTipo.setEnabled(false);
            binding.tilTipo.setHelperText(getString(R.string.registro_tipo_fijo));
            ActionBar barra = ((AppCompatActivity) requireActivity()).getSupportActionBar();
            if (barra != null) barra.setTitle(R.string.instruccion_nueva);
        }
    }

    private void configurarFrentes() {
        binding.actFrente.setOnItemClickListener((p, v, pos, id) -> {
            viewModel.seleccionarFrente(frentes.get(pos));
            marcarCambio();
        });
        viewModel.getFrentes().observe(getViewLifecycleOwner(), lista -> {
            frentes = lista != null ? lista : new ArrayList<>();
            List<String> etiquetas = new ArrayList<>();
            for (FrenteEntity f : frentes) {
                etiquetas.add(getString(R.string.registro_frente_item, f.getNombreSector(), f.getRadioMetros()));
            }
            binding.actFrente.setAdapter(new ArrayAdapter<>(requireContext(), R.layout.item_dropdown, etiquetas));
            binding.tilFrente.setHelperText(frentes.isEmpty() ? getString(R.string.registro_sin_frentes) : null);
            prellenar(viewModel.getBorradorExistente().getValue());
            prellenarSubsanacion();
        });
        viewModel.getFrente().observe(getViewLifecycleOwner(), f -> {
            binding.actFrente.setText(f != null
                    ? getString(R.string.registro_frente_item, f.getNombreSector(), f.getRadioMetros()) : "", false);
            // Módulo 7: «Cómo llegar» al frente elegido (abre Google Maps con indicaciones).
            binding.btnComoLlegar.setVisibility(f != null ? View.VISIBLE : View.GONE);
            if (f != null) {
                binding.btnComoLlegar.setOnClickListener(v ->
                        GeocercaUi.comoLlegar(requireContext(), f.getLatitud(), f.getLongitud()));
            }
        });
    }

    private void configurarReferencias() {
        binding.actReferencia.setOnItemClickListener((p, v, pos, id) -> {
            viewModel.seleccionarReferencia(idsReferencia.get(pos));
            marcarCambio();
        });
        binding.tilReferencia.setEnabled(!viewModel.esSubsanacion());
        viewModel.getReferenciables().observe(getViewLifecycleOwner(), lista -> {
            idsReferencia.clear();
            List<String> etiquetas = new ArrayList<>();
            idsReferencia.add(null);
            etiquetas.add(getString(R.string.registro_referencia_ninguna));
            if (lista != null) {
                for (AsientoEntity a : lista) {
                    idsReferencia.add(a.getIdServidor());
                    etiquetas.add(etiquetaReferencia(a));
                }
            }
            binding.actReferencia.setAdapter(new ArrayAdapter<>(requireContext(), R.layout.item_dropdown, etiquetas));
            mostrarReferencia(viewModel.getIdReferencia().getValue(), lista);
            prellenarSubsanacion();
        });
        viewModel.getIdReferencia().observe(getViewLifecycleOwner(), id ->
                mostrarReferencia(id, viewModel.getReferenciables().getValue()));
    }

    private void mostrarReferencia(@Nullable Integer id, @Nullable List<AsientoEntity> lista) {
        String texto = getString(R.string.registro_referencia_ninguna);
        if (id != null && lista != null) {
            for (AsientoEntity a : lista) {
                if (id.equals(a.getIdServidor())) texto = etiquetaReferencia(a);
            }
        }
        binding.actReferencia.setText(texto, false);
    }

    private String etiquetaReferencia(AsientoEntity a) {
        return getString(R.string.registro_referencia_item,
                AsientoUi.numero(requireContext(), a.getNumeroCorrelativo()), a.getTitulo());
    }

    /** Hubo un cambio hecho por el usuario (no al rellenar el formulario desde un borrador). */
    private void marcarCambio() {
        if (!prellenando) modificado = true;
    }

    /**
     * Subsanación: propone el mismo tipo y frente del asiento observado (se pueden cambiar). Se hace una
     * sola vez, cuando ya cargaron los frentes y el asiento de referencia.
     */
    private void prellenarSubsanacion() {
        if (!viewModel.esSubsanacion() || subsanacionPrellenada) return;
        Integer idRef = viewModel.getIdReferencia().getValue();
        List<AsientoEntity> lista = viewModel.getReferenciables().getValue();
        List<FrenteEntity> disponibles = viewModel.getFrentes().getValue();
        if (idRef == null || lista == null || disponibles == null) return;
        for (AsientoEntity a : lista) {
            if (!idRef.equals(a.getIdServidor())) continue;
            subsanacionPrellenada = true;
            TipoAsiento tipo = TipoAsiento.desdeApi(a.getTipo());
            if (viewModel.getTipo().getValue() == null && tipo != null && tipos.contains(tipo)) {
                viewModel.seleccionarTipo(tipo);
            }
            if (viewModel.getFrente().getValue() == null) {
                for (FrenteEntity f : disponibles) {
                    if (f.getId() == a.getIdFrente()) viewModel.seleccionarFrente(f);
                }
            }
            return;
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(ESTADO_MODIFICADO, modificado);
    }

    /** Rellena el formulario con el borrador a editar (solo la primera vez). */
    private void prellenar(@Nullable AsientoConEnvio existente) {
        if (existente == null || viewModel.getFrentes().getValue() == null) return;
        if (!viewModel.prellenarDesde(existente, viewModel.getFrentes().getValue())) return;
        prellenando = true;
        binding.etTitulo.setText(existente.asiento.getTitulo());
        binding.etDescripcion.setText(existente.asiento.getDescripcion());
        prellenando = false;
        if (existente.getEstadoSync() == EstadoSync.RECHAZADO && existente.ultimoError != null) {
            binding.tvAviso.setVisibility(View.VISIBLE);
            binding.tvAviso.setText(getString(R.string.registro_aviso_rechazo, existente.ultimoError));
        }
    }

    private void renderErrores(RegistroAsientoViewModel.ErroresFormulario e) {
        binding.tilTipo.setError(e.tipo != null ? getString(e.tipo) : null);
        binding.tilFrente.setError(e.frente != null ? getString(e.frente) : null);
        binding.tilTitulo.setError(e.titulo != null ? getString(e.titulo) : null);
        binding.tilDescripcion.setError(e.descripcion != null ? getString(e.descripcion) : null);
    }

    // ------------------------------------------------------------------ Geocerca

    private void renderGeocerca(RegistroAsientoViewModel.EstadoGeocerca estado) {
        binding.pbUbicacion.setVisibility(estado.fuente == UbicacionLiveData.Estado.BUSCANDO ? View.VISIBLE : View.GONE);
        binding.btnUbicacionAccion.setVisibility(View.GONE);
        binding.tvGeocercaDetalle.setVisibility(View.GONE);

        int color = R.color.text_secondary;
        String texto;
        switch (estado.fuente) {
            case SIN_PERMISO:
                texto = getString(R.string.geocerca_sin_permiso);
                binding.btnUbicacionAccion.setVisibility(View.VISIBLE);
                binding.btnUbicacionAccion.setText(R.string.geocerca_conceder_permiso);
                binding.btnUbicacionAccion.setOnClickListener(v -> solicitarPermiso());
                break;
            case GPS_DESACTIVADO:
                texto = getString(R.string.geocerca_gps_desactivado);
                binding.btnUbicacionAccion.setVisibility(View.VISIBLE);
                binding.btnUbicacionAccion.setText(R.string.geocerca_activar_gps);
                binding.btnUbicacionAccion.setOnClickListener(v ->
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
                break;
            case BUSCANDO:
                texto = getString(R.string.geocerca_buscando);
                break;
            default:
                if (estado.sinFrente || estado.evaluacion == null) {
                    texto = getString(R.string.geocerca_elige_frente);
                } else {
                    GeocercaValidator.Evaluacion ev = estado.evaluacion;
                    texto = getString(GeocercaUi.texto(ev.resultado));
                    color = GeocercaUi.color(ev.resultado);
                    binding.tvGeocercaDetalle.setVisibility(View.VISIBLE);
                    binding.tvGeocercaDetalle.setText(GeocercaUi.formula(requireContext(), ev));
                }
        }
        binding.tvGeocercaEstado.setText(texto);
        binding.tvGeocercaEstado.setTextColor(ContextCompat.getColor(requireContext(),
                color == R.color.text_secondary ? R.color.text_primary : color));
        binding.ivGeocerca.setColorFilter(ContextCompat.getColor(requireContext(), color));
        actualizarBotones();
    }

    private void actualizarBotones() {
        boolean guardando = Boolean.TRUE.equals(viewModel.getGuardando().getValue());
        RegistroAsientoViewModel.EstadoGeocerca g = viewModel.getEstadoGeocerca().getValue();
        binding.btnGuardarBorrador.setEnabled(!guardando);
        binding.btnConfirmar.setEnabled(!guardando && g != null && g.permiteConfirmar());
        binding.btnConfirmar.setText(guardando ? R.string.registro_enviando : R.string.registro_confirmar);
    }

    // ------------------------------------------------------------------ Permisos

    private boolean tienePermisoUbicacion() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void solicitarPermiso() {
        if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.permiso_ubicacion_titulo)
                    .setMessage(R.string.permiso_ubicacion_mensaje)
                    .setPositiveButton(R.string.accion_continuar, (d, w) -> lanzarPermiso())
                    .setNegativeButton(R.string.accion_cancelar, null)
                    .show();
        } else {
            lanzarPermiso();
        }
    }

    private void lanzarPermiso() {
        permisoUbicacion.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    private void onPermisoResultado(Map<String, Boolean> resultado) {
        if (Boolean.TRUE.equals(resultado.get(Manifest.permission.ACCESS_FINE_LOCATION))) {
            viewModel.reintentarUbicacion();
            return;
        }
        // Denegado: sin ubicación precisa no se puede confirmar, pero sí guardar el borrador.
        boolean denegadoPermanente = !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION);
        Snackbar barra = Snackbar.make(binding.getRoot(), R.string.permiso_ubicacion_denegado, Snackbar.LENGTH_LONG);
        if (denegadoPermanente) {
            barra.setAction(R.string.accion_ajustes, v -> startActivity(new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().getPackageName(), null))));
        }
        barra.show();
    }

    // ------------------------------------------------------------------ Guardado

    private void guardar(boolean confirmar) {
        viewModel.guardar(String.valueOf(binding.etTitulo.getText()),
                String.valueOf(binding.etDescripcion.getText()), confirmar);
    }

    private void onGuardado(@NonNull ResultadoGuardado r) {
        AsientoConEnvio a = r.asiento;
        if (a == null) return;
        if (!r.confirmado) {
            volverConMensaje(getString(R.string.registro_borrador_guardado));
            return;
        }
        EstadoSync sync = a.getEstadoSync();
        if (!a.asiento.esBorrador()) {
            volverConMensaje(getString(R.string.registro_registrado,
                    AsientoUi.numero(requireContext(), a.asiento.getNumeroCorrelativo())));
        } else if (sync == EstadoSync.RECHAZADO) {
            // Rechazo definitivo del servidor: el borrador sigue aquí, editable, con la causa.
            binding.tvAviso.setVisibility(View.VISIBLE);
            binding.tvAviso.setText(getString(R.string.registro_aviso_rechazo,
                    a.ultimoError != null ? a.ultimoError : getString(R.string.error_desconocido)));
            binding.getRoot().post(() -> binding.tvAviso.requestFocus());
        } else {
            volverConMensaje(getString(R.string.registro_pendiente));
        }
    }

    private void volverConMensaje(@NonNull String mensaje) {
        ObraDetalleFragment.publicarMensaje(this, mensaje);
        NavHostFragment.findNavController(this).popBackStack(R.id.obraDetalleFragment, false);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
