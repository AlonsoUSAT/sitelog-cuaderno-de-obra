package pe.edu.usat.sitelog.ui.estadoobra;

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

import java.util.List;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.EstadoObra;
import pe.edu.usat.sitelog.data.remote.dto.response.CambioEstadoResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.DialogEstadoObraBinding;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.util.FechaUtils;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Administrador: pasar la obra a En ejecución, Paralizada o Concluida con un motivo. «Con observaciones»
 * no se elige (lo calcula el servidor). Concluir pide confirmación porque es definitivo.
 */
public class EstadoObraDialogFragment extends DialogFragment {

    public static final String TAG = "estado_obra";
    /** Clave del resultado que recibe el fragment que abrió el diálogo. */
    public static final String RESULTADO = "estado_obra_guardado";
    private static final String ARG_OBRA = "id_obra";
    private static final String ARG_ESTADO = "estado";
    private static final int MOTIVO_MIN = 5;

    private DialogEstadoObraBinding binding;
    private EstadoObraViewModel viewModel;

    /** @param estadoActual el estado que muestra la obra (puede ser «Con observaciones»). */
    @NonNull
    public static EstadoObraDialogFragment nuevo(int idObra, @Nullable String estadoActual) {
        Bundle args = new Bundle();
        args.putInt(ARG_OBRA, idObra);
        args.putString(ARG_ESTADO, estadoActual);
        EstadoObraDialogFragment f = new EstadoObraDialogFragment();
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        binding = DialogEstadoObraBinding.inflate(getLayoutInflater());
        viewModel = new ViewModelProvider(this).get(EstadoObraViewModel.class);

        String visible = requireArguments().getString(ARG_ESTADO);
        binding.tvActual.setText(getString(R.string.estado_obra_actual, visible != null ? visible : "—"));
        // «Con observaciones» es una obra en ejecución con asientos observados: su estado guardado es En ejecución.
        EstadoObra guardado = EstadoObra.desdeApi(visible);
        if (guardado == EstadoObra.CON_OBSERVACIONES) guardado = EstadoObra.EN_EJECUCION;
        binding.rbEnEjecucion.setEnabled(guardado != EstadoObra.EN_EJECUCION);
        binding.rbParalizada.setEnabled(guardado != EstadoObra.PARALIZADA);

        binding.rgEstado.setOnCheckedChangeListener((g, id) -> {
            binding.tvAyuda.setText(id == R.id.rbConcluida ? R.string.estado_obra_concluida_ayuda
                    : id == R.id.rbParalizada ? R.string.estado_obra_paralizada_ayuda
                    : R.string.estado_obra_en_ejecucion_ayuda);
            binding.tvError.setVisibility(View.GONE);
        });
        AlCambiarTexto.en(binding.etMotivo, () -> binding.tilMotivo.setError(null));

        AlertDialog dialogo = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.estado_obra_titulo)
                .setView(binding.getRoot())
                .setPositiveButton(R.string.estado_obra_guardar, null)
                .setNegativeButton(R.string.accion_cancelar, null)
                .create();
        // El botón no cierra el diálogo: se cierra cuando el servidor confirma.
        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> guardar()));

        viewModel.getHistorial().observe(this, this::renderHistorial);
        viewModel.cargarHistorial(requireArguments().getInt(ARG_OBRA));
        viewModel.getGuardado().observe(this, this::renderGuardado);
        viewModel.getTerminado().observe(this, e -> {
            if (e.consumir() != null) {
                getParentFragmentManager().setFragmentResult(RESULTADO, new Bundle());
                dismiss();
            }
        });
        return dialogo;
    }

    private void guardar() {
        int elegido = binding.rgEstado.getCheckedRadioButtonId();
        EstadoObra nuevo = elegido == R.id.rbEnEjecucion ? EstadoObra.EN_EJECUCION
                : elegido == R.id.rbParalizada ? EstadoObra.PARALIZADA
                : elegido == R.id.rbConcluida ? EstadoObra.CONCLUIDA : null;
        String motivo = binding.etMotivo.getText() != null ? binding.etMotivo.getText().toString().trim() : "";
        if (nuevo == null) {
            mostrarError(getString(R.string.estado_obra_error_elige));
            return;
        }
        if (motivo.length() < MOTIVO_MIN) {
            binding.tilMotivo.setError(getString(R.string.estado_obra_error_motivo));
            return;
        }
        int idObra = requireArguments().getInt(ARG_OBRA);
        if (nuevo == EstadoObra.CONCLUIDA) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.estado_obra_confirmar_titulo)
                    .setMessage(R.string.estado_obra_confirmar_mensaje)
                    .setPositiveButton(R.string.estado_obra_concluir,
                            (d, w) -> viewModel.guardar(idObra, nuevo.getValorApi(), motivo))
                    .setNegativeButton(R.string.accion_cancelar, null)
                    .show();
        } else {
            viewModel.guardar(idObra, nuevo.getValorApi(), motivo);
        }
    }

    private void renderGuardado(@Nullable Resource<Void> r) {
        if (binding == null) return;
        boolean ocupado = r != null && r.isLoading();
        binding.progreso.setVisibility(ocupado ? View.VISIBLE : View.GONE);
        if (ocupado) binding.tvError.setVisibility(View.GONE);
        AlertDialog dialogo = (AlertDialog) getDialog();
        if (dialogo != null) {
            Button guardar = dialogo.getButton(AlertDialog.BUTTON_POSITIVE);
            if (guardar != null) guardar.setEnabled(!ocupado);
        }
        if (r != null && r.status == Resource.Status.ERROR && r.error != null) {
            mostrarError(ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
        }
    }

    /** «Cambios anteriores»: fecha (hora local), de qué estado a cuál, el motivo y quién lo registró. */
    private void renderHistorial(@Nullable Resource<List<CambioEstadoResponse>> r) {
        if (binding == null || r == null || r.isLoading()) return;
        if (r.status == Resource.Status.ERROR) {
            binding.tvHistorial.setText(R.string.estado_obra_historial_sin_conexion);
            return;
        }
        List<CambioEstadoResponse> cambios = r.data;
        if (cambios == null || cambios.isEmpty()) {
            binding.tvHistorial.setText(R.string.estado_obra_historial_vacio);
            return;
        }
        StringBuilder texto = new StringBuilder();
        for (CambioEstadoResponse c : cambios) {
            Long fecha = FechaUtils.isoAEpoch(c.getFecha());
            if (texto.length() > 0) texto.append("\n\n");
            texto.append(getString(R.string.estado_obra_historial_item,
                    fecha != null ? FechaUtils.formatoFechaHora(fecha) : "—",
                    c.getEstadoAnterior(), c.getEstadoNuevo(), c.getComentario(),
                    c.getUsuarioNombre() != null ? c.getUsuarioNombre() : "—"));
        }
        binding.tvHistorial.setText(texto);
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
