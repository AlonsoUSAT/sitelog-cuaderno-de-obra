package pe.edu.usat.sitelog.ui.frente;

import android.Manifest;
import android.app.Dialog;
import android.location.Location;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.location.UbicacionActual;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.DialogFrenteBinding;
import pe.edu.usat.sitelog.domain.ValidadorObra;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.ui.common.CambioDeSigno;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Diálogo del Administrador para agregar un frente a la obra: nombre y geocerca circular (centro +
 * radio). El frente se descarga a Room para que la app valide la geocerca también sin conexión.
 */
public class FrenteDialogFragment extends DialogFragment {

    public static final String TAG = "frente";
    /** Clave del resultado que recibe el fragment que abrió el diálogo. */
    public static final String RESULTADO = "frente_guardado";
    private static final String ARG_OBRA = "id_obra";

    private DialogFrenteBinding binding;
    private FrenteViewModel viewModel;

    private final ActivityResultLauncher<String[]> permisoUbicacion = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                if (Boolean.TRUE.equals(r.get(Manifest.permission.ACCESS_FINE_LOCATION))) {
                    viewModel.usarMiUbicacion();
                } else {
                    Toast.makeText(requireContext(), R.string.permiso_ubicacion_formulario, Toast.LENGTH_LONG).show();
                }
            });

    @NonNull
    public static FrenteDialogFragment nuevo(int idObra) {
        Bundle args = new Bundle();
        args.putInt(ARG_OBRA, idObra);
        FrenteDialogFragment f = new FrenteDialogFragment();
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        binding = DialogFrenteBinding.inflate(getLayoutInflater());
        viewModel = new ViewModelProvider(this).get(FrenteViewModel.class);

        // El error de un campo desaparece apenas se corrige (también al llenar la ubicación).
        AlCambiarTexto.en(binding.etNombre, () -> viewModel.limpiarError(ValidadorObra.Campo.NOMBRE));
        AlCambiarTexto.en(binding.etRadio, () -> viewModel.limpiarError(ValidadorObra.Campo.RADIO));
        AlCambiarTexto.en(binding.coordenadas.etLatitud, () -> viewModel.limpiarError(ValidadorObra.Campo.LATITUD));
        AlCambiarTexto.en(binding.coordenadas.etLongitud, () -> viewModel.limpiarError(ValidadorObra.Campo.LONGITUD));
        // «±» para el signo negativo (el teclado numérico de Samsung no muestra la tecla «-»).
        CambioDeSigno.en(binding.coordenadas.tilLatitud, binding.coordenadas.etLatitud);
        CambioDeSigno.en(binding.coordenadas.tilLongitud, binding.coordenadas.etLongitud);
        binding.coordenadas.btnMiUbicacion.setOnClickListener(v -> {
            if (UbicacionActual.tienePermiso(requireContext())) viewModel.usarMiUbicacion();
            else permisoUbicacion.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        });

        AlertDialog dialogo = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.frente_titulo)
                .setView(binding.getRoot())
                .setPositiveButton(R.string.frente_guardar, null)
                .setNegativeButton(R.string.accion_cancelar, null)
                .create();
        // El botón no cierra el diálogo por sí solo: se cierra cuando el servidor confirma.
        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> viewModel.guardar(requireArguments().getInt(ARG_OBRA),
                        texto(binding.etNombre.getText()), texto(binding.etRadio.getText()),
                        texto(binding.coordenadas.etLatitud.getText()),
                        texto(binding.coordenadas.etLongitud.getText()))));

        viewModel.getErrores().observe(this, this::renderErrores);
        viewModel.getGuardado().observe(this, this::renderGuardado);
        viewModel.getBuscandoUbicacion().observe(this, b -> {
            binding.coordenadas.btnMiUbicacion.setEnabled(!Boolean.TRUE.equals(b));
            binding.coordenadas.btnMiUbicacion.setText(Boolean.TRUE.equals(b)
                    ? R.string.coordenada_buscando : R.string.coordenada_mi_ubicacion);
        });
        viewModel.getUbicacion().observe(this, e -> {
            Location loc = e.consumir();
            if (loc == null) return;
            binding.coordenadas.etLatitud.setText(String.format(Locale.ROOT, "%.6f", loc.getLatitude()));
            binding.coordenadas.etLongitud.setText(String.format(Locale.ROOT, "%.6f", loc.getLongitude()));
        });
        viewModel.getSinUbicacion().observe(this, e -> {
            if (e.consumir() != null) mostrarError(getString(R.string.coordenada_sin_lectura));
        });
        viewModel.getTerminado().observe(this, e -> {
            if (e.consumir() != null) {
                getParentFragmentManager().setFragmentResult(RESULTADO, new Bundle());
                dismiss();
            }
        });
        return dialogo;
    }

    private void renderErrores(@Nullable Map<ValidadorObra.Campo, Integer> errores) {
        Map<ValidadorObra.Campo, Integer> e = errores != null ? errores : Collections.emptyMap();
        error(binding.tilNombre, e.get(ValidadorObra.Campo.NOMBRE));
        error(binding.tilRadio, e.get(ValidadorObra.Campo.RADIO));
        error(binding.coordenadas.tilLatitud, e.get(ValidadorObra.Campo.LATITUD));
        error(binding.coordenadas.tilLongitud, e.get(ValidadorObra.Campo.LONGITUD));
    }

    private void error(@NonNull TextInputLayout til, @Nullable Integer mensaje) {
        til.setError(mensaje != null ? getString(mensaje) : null);
    }

    private void renderGuardado(@Nullable Resource<Void> r) {
        boolean cargando = r != null && r.isLoading();
        binding.progreso.setVisibility(cargando ? View.VISIBLE : View.GONE);
        if (cargando) binding.tvError.setVisibility(View.GONE);
        AlertDialog dialogo = (AlertDialog) getDialog();
        if (dialogo != null) {
            Button guardar = dialogo.getButton(AlertDialog.BUTTON_POSITIVE);
            if (guardar != null) guardar.setEnabled(!cargando);
        }
        if (r != null && r.status == Resource.Status.ERROR && r.error != null) {
            mostrarError(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
        }
    }

    private void mostrarError(@NonNull String mensaje) {
        binding.tvError.setText(mensaje);
        binding.tvError.setVisibility(View.VISIBLE);
    }

    @NonNull
    private static String texto(@Nullable CharSequence c) {
        return c != null ? c.toString() : "";
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
