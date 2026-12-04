package pe.edu.usat.sitelog.ui.asignacion;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;


import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.databinding.DialogAsignacionBinding;
import pe.edu.usat.sitelog.ui.common.SelectorResponsable;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Diálogo del Administrador para asignar Residente y Supervisor a una obra (Módulo 2).
 * Solo presenta datos y captura la selección; la lógica está en {@link AsignacionViewModel}.
 */
public class AsignacionDialogFragment extends DialogFragment {

    public static final String TAG = "asignacion";
    /** Clave del resultado que recibe el fragment que abrió el diálogo. */
    public static final String RESULTADO = "asignacion_guardada";

    private static final String ARG_OBRA = "id_obra";
    private static final String ARG_RESIDENTE = "id_residente";
    private static final String ARG_SUPERVISOR = "id_supervisor";
    private static final String ARG_ADMINISTRADOR = "administrador";

    private DialogAsignacionBinding binding;
    private AsignacionViewModel viewModel;
    private SelectorResponsable selectorResidente;
    private SelectorResponsable selectorSupervisor;
    @Nullable private Integer idResidenteActual;
    @Nullable private Integer idSupervisorActual;

    @NonNull
    public static AsignacionDialogFragment nueva(int idObra, @Nullable Integer idResidente,
                                                 @Nullable Integer idSupervisor, @Nullable String administrador) {
        Bundle args = new Bundle();
        args.putInt(ARG_OBRA, idObra);
        args.putString(ARG_ADMINISTRADOR, administrador);
        if (idResidente != null) args.putInt(ARG_RESIDENTE, idResidente);
        if (idSupervisor != null) args.putInt(ARG_SUPERVISOR, idSupervisor);
        AsignacionDialogFragment f = new AsignacionDialogFragment();
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        idResidenteActual = args.containsKey(ARG_RESIDENTE) ? args.getInt(ARG_RESIDENTE) : null;
        idSupervisorActual = args.containsKey(ARG_SUPERVISOR) ? args.getInt(ARG_SUPERVISOR) : null;

        binding = DialogAsignacionBinding.inflate(getLayoutInflater());
        viewModel = new ViewModelProvider(this).get(AsignacionViewModel.class);

        int idObra = args.getInt(ARG_OBRA);
        selectorResidente = new SelectorResponsable(binding.tilResidente, binding.actResidente, idObra,
                false, idResidenteActual);
        selectorSupervisor = new SelectorResponsable(binding.tilSupervisor, binding.actSupervisor, idObra,
                false, idSupervisorActual);
        String admin = args.getString(ARG_ADMINISTRADOR);
        binding.tvAdministrador.setText(getString(R.string.obra_administrador,
                admin != null && !admin.isEmpty() ? admin : getString(R.string.obra_sin_asignar)));

        AlertDialog dialogo = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.asignacion_titulo)
                .setView(binding.getRoot())
                .setPositiveButton(R.string.asignacion_guardar, null)
                .setNegativeButton(R.string.accion_cancelar, null)
                .create();
        // El botón no cierra el diálogo por sí solo: se cierra cuando el servidor confirma.
        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> guardar()));

        viewModel.getResponsables().observe(this, this::renderResponsables);
        viewModel.getGuardado().observe(this, this::renderGuardado);
        viewModel.getTerminado().observe(this, e -> {
            if (e.consumir() != null) {
                getParentFragmentManager().setFragmentResult(RESULTADO, new Bundle());
                dismiss();
            }
        });
        viewModel.cargarSiHaceFalta();
        return dialogo;
    }

    private void guardar() {
        Integer idResidente = selectorResidente.getSeleccionado();
        Integer idSupervisor = selectorSupervisor.getSeleccionado();
        if (idResidente == null && idSupervisor == null) {
            mostrarError(getString(R.string.asignacion_elige));
            return;
        }
        // Solo se envía lo que cambió: reasignar a la misma persona no hace falta.
        Integer nuevoResidente = java.util.Objects.equals(idResidente, idResidenteActual) ? null : idResidente;
        Integer nuevoSupervisor = java.util.Objects.equals(idSupervisor, idSupervisorActual) ? null : idSupervisor;
        if (nuevoResidente == null && nuevoSupervisor == null) {
            mostrarError(getString(R.string.asignacion_sin_cambios));
            return;
        }
        viewModel.guardar(requireArguments().getInt(ARG_OBRA), nuevoResidente, nuevoSupervisor);
    }

    private void renderResponsables(@NonNull Resource<ObraRepository.Responsables> r) {
        ocupado(r.isLoading());
        if (r.status == Resource.Status.ERROR && r.error != null) {
            mostrarError(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
            return;
        }
        if (r.status != Resource.Status.SUCCESS || r.data == null) return;
        if (r.data.residentes.isEmpty() || r.data.supervisores.isEmpty()) {
            mostrarError(getString(R.string.asignacion_sin_usuarios));
        }
        selectorResidente.setUsuarios(r.data.residentes);
        selectorSupervisor.setUsuarios(r.data.supervisores);
    }

    private void renderGuardado(@NonNull Resource<Void> r) {
        ocupado(r.isLoading());
        if (r.status == Resource.Status.ERROR && r.error != null) {
            mostrarError(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
        }
    }

    private void ocupado(boolean ocupado) {
        binding.progreso.setVisibility(ocupado ? View.VISIBLE : View.GONE);
        binding.tilResidente.setEnabled(!ocupado);
        binding.tilSupervisor.setEnabled(!ocupado);
        if (ocupado) binding.tvError.setVisibility(View.GONE);
        AlertDialog dialogo = (AlertDialog) getDialog();
        if (dialogo != null) {
            Button guardar = dialogo.getButton(AlertDialog.BUTTON_POSITIVE);
            if (guardar != null) guardar.setEnabled(!ocupado);
        }
    }

    private void mostrarError(@NonNull String mensaje) {
        binding.tvError.setText(mensaje);
        binding.tvError.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
