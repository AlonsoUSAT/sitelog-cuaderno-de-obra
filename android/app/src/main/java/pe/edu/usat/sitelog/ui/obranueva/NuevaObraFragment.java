package pe.edu.usat.sitelog.ui.obranueva;

import android.Manifest;
import android.location.Location;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.location.UbicacionActual;
import pe.edu.usat.sitelog.data.model.EstadoObra;
import pe.edu.usat.sitelog.data.remote.dto.response.ObraResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.databinding.FragmentNuevaObraBinding;
import pe.edu.usat.sitelog.domain.CamposFormulario;
import pe.edu.usat.sitelog.domain.ValidadorObra;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.ui.common.CambioDeSigno;
import pe.edu.usat.sitelog.ui.common.ConfirmarSalida;
import pe.edu.usat.sitelog.ui.common.SelectorResponsable;
import pe.edu.usat.sitelog.ui.obradetalle.ObraDetalleFragment;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Administrador: registrar una obra nueva con su Residente, Supervisor y Administrador.
 * Solo dibuja el estado y captura datos; la validación y la llamada a la API están en el ViewModel.
 */
public class NuevaObraFragment extends Fragment {

    private FragmentNuevaObraBinding binding;
    private NuevaObraViewModel viewModel;
    private SelectorResponsable selectorResidente;
    private SelectorResponsable selectorSupervisor;

    private final ActivityResultLauncher<String[]> permisoUbicacion = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                if (Boolean.TRUE.equals(r.get(Manifest.permission.ACCESS_FINE_LOCATION))) {
                    viewModel.usarMiUbicacion();
                } else if (binding != null) {
                    Snackbar.make(binding.getRoot(), R.string.permiso_ubicacion_formulario, Snackbar.LENGTH_LONG).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentNuevaObraBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(NuevaObraViewModel.class);

        binding.etAdministrador.setText(getString(R.string.obra_nueva_administrador_tu,
                SessionManager.getInstance(requireContext()).getNombre()));
        selectorResidente = new SelectorResponsable(binding.tilResidente, binding.actResidente, 0, true, null);
        selectorSupervisor = new SelectorResponsable(binding.tilSupervisor, binding.actSupervisor, 0, true, null);

        binding.coordenadas.btnMiUbicacion.setOnClickListener(v -> {
            if (UbicacionActual.tienePermiso(requireContext())) viewModel.usarMiUbicacion();
            else permisoUbicacion.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        });
        binding.btnRegistrar.setOnClickListener(v -> registrar());
        // Código de contrato en mayúsculas mientras se escribe (como lo guarda el servidor).
        binding.etCodigo.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(50)});
        // El error de un campo desaparece apenas se corrige (también al llenar la ubicación).
        AlCambiarTexto.en(binding.etCodigo, () -> viewModel.limpiarError(ValidadorObra.Campo.CODIGO));
        AlCambiarTexto.en(binding.etNombre, () -> viewModel.limpiarError(ValidadorObra.Campo.NOMBRE));
        AlCambiarTexto.en(binding.etPlazo, () -> viewModel.limpiarError(ValidadorObra.Campo.PLAZO));
        AlCambiarTexto.en(binding.coordenadas.etLatitud, () -> viewModel.limpiarError(ValidadorObra.Campo.LATITUD));
        AlCambiarTexto.en(binding.coordenadas.etLongitud, () -> viewModel.limpiarError(ValidadorObra.Campo.LONGITUD));
        // «±» para el signo negativo (el teclado numérico de Samsung no muestra la tecla «-»).
        CambioDeSigno.en(binding.coordenadas.tilLatitud, binding.coordenadas.etLatitud);
        CambioDeSigno.en(binding.coordenadas.tilLongitud, binding.coordenadas.etLongitud);
        // Con datos escritos, «Atrás» pregunta antes de descartarlos.
        String plazoInicial = texto(binding.etPlazo.getText());
        ConfirmarSalida.registrar(this, () -> CamposFormulario.cambiaron(
                new String[]{"", "", plazoInicial, "", ""},
                new String[]{texto(binding.etCodigo.getText()), texto(binding.etNombre.getText()),
                        texto(binding.etPlazo.getText()), texto(binding.coordenadas.etLatitud.getText()),
                        texto(binding.coordenadas.etLongitud.getText())}));

        viewModel.getResponsables().observe(getViewLifecycleOwner(), this::renderResponsables);
        viewModel.getErrores().observe(getViewLifecycleOwner(), this::renderErrores);
        viewModel.getGuardado().observe(getViewLifecycleOwner(), this::renderGuardado);
        viewModel.getBuscandoUbicacion().observe(getViewLifecycleOwner(), b -> {
            binding.coordenadas.btnMiUbicacion.setEnabled(!Boolean.TRUE.equals(b));
            binding.coordenadas.btnMiUbicacion.setText(Boolean.TRUE.equals(b)
                    ? R.string.coordenada_buscando : R.string.coordenada_mi_ubicacion);
        });
        viewModel.getUbicacion().observe(getViewLifecycleOwner(), e -> {
            Location loc = e.consumir();
            if (loc == null) return;
            binding.coordenadas.etLatitud.setText(String.format(Locale.ROOT, "%.6f", loc.getLatitude()));
            binding.coordenadas.etLongitud.setText(String.format(Locale.ROOT, "%.6f", loc.getLongitude()));
        });
        viewModel.getSinUbicacion().observe(getViewLifecycleOwner(), e -> {
            if (e.consumir() != null) {
                Snackbar.make(binding.getRoot(), R.string.coordenada_sin_lectura, Snackbar.LENGTH_LONG).show();
            }
        });
        viewModel.getCreada().observe(getViewLifecycleOwner(), e -> {
            ObraResponse obra = e.consumir();
            if (obra != null) abrirObra(obra);
        });
        viewModel.cargarResponsablesSiHaceFalta();
    }

    private void registrar() {
        viewModel.registrar(texto(binding.etCodigo.getText()), texto(binding.etNombre.getText()),
                EstadoObra.EN_EJECUCION.getValorApi(), texto(binding.etPlazo.getText()),
                texto(binding.coordenadas.etLatitud.getText()), texto(binding.coordenadas.etLongitud.getText()),
                selectorResidente.getSeleccionado(), selectorSupervisor.getSeleccionado());
    }

    private void renderResponsables(@NonNull Resource<ObraRepository.Responsables> r) {
        binding.progreso.setVisibility(r.isLoading() ? View.VISIBLE : View.GONE);
        if (r.status == Resource.Status.ERROR && r.error != null) {
            mostrarError(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
            return;
        }
        if (r.status != Resource.Status.SUCCESS || r.data == null) return;
        selectorResidente.setUsuarios(r.data.residentes);
        selectorSupervisor.setUsuarios(r.data.supervisores);
        binding.tilResidente.setHelperText(selectorResidente.hayLibres() ? null
                : getString(R.string.obra_nueva_sin_libres_residente));
        binding.tilSupervisor.setHelperText(selectorSupervisor.hayLibres() ? null
                : getString(R.string.obra_nueva_sin_libres_supervisor));
    }

    private void renderErrores(@Nullable Map<ValidadorObra.Campo, Integer> errores) {
        Map<ValidadorObra.Campo, Integer> e = errores != null ? errores : Collections.emptyMap();
        error(binding.tilCodigo, e.get(ValidadorObra.Campo.CODIGO));
        error(binding.tilNombre, e.get(ValidadorObra.Campo.NOMBRE));
        error(binding.tilPlazo, e.get(ValidadorObra.Campo.PLAZO));
        error(binding.coordenadas.tilLatitud, e.get(ValidadorObra.Campo.LATITUD));
        error(binding.coordenadas.tilLongitud, e.get(ValidadorObra.Campo.LONGITUD));
    }

    private void error(@NonNull TextInputLayout til, @Nullable Integer mensaje) {
        til.setError(mensaje != null ? getString(mensaje) : null);
    }

    private void renderGuardado(@Nullable Resource<ObraResponse> r) {
        boolean cargando = r != null && r.isLoading();
        binding.progreso.setVisibility(cargando ? View.VISIBLE : View.GONE);
        binding.btnRegistrar.setEnabled(!cargando);
        binding.btnRegistrar.setText(cargando ? R.string.obra_nueva_registrando : R.string.obra_nueva_registrar);
        if (cargando) binding.tvError.setVisibility(View.GONE);
        if (r != null && r.status == Resource.Status.ERROR && r.error != null) {
            mostrarError(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
        }
    }

    private void mostrarError(@NonNull String mensaje) {
        binding.tvError.setText(mensaje);
        binding.tvError.setVisibility(View.VISIBLE);
        binding.scroll.post(() -> {
            if (binding != null) binding.scroll.smoothScrollTo(0, 0);
        });
    }

    /** Abre la obra recién creada (sin dejar el formulario en la pila) e indica el siguiente paso. */
    private void abrirObra(@NonNull ObraResponse obra) {
        Bundle args = ObraDetalleFragment.argumentosConMensaje(obra.getId(), obra.getCodigoContrato(),
                getString(R.string.obra_nueva_ok, obra.getCodigoContrato()));
        NavHostFragment.findNavController(this).navigate(R.id.action_nuevaObra_to_obraDetalle, args,
                new NavOptions.Builder().setPopUpTo(R.id.nuevaObraFragment, true).build());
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
