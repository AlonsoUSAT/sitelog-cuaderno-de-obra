package pe.edu.usat.sitelog.ui.incidencia;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.bumptech.glide.Glide;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.local.relation.IncidenciaConEnvio;
import pe.edu.usat.sitelog.databinding.FragmentRegistroIncidenciaBinding;
import pe.edu.usat.sitelog.data.model.EstadoSync;
import pe.edu.usat.sitelog.data.model.TipoIncidencia;
import pe.edu.usat.sitelog.domain.CamposFormulario;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.ui.common.ConfirmarSalida;
import pe.edu.usat.sitelog.ui.common.MensajesNavegacion;
import pe.edu.usat.sitelog.ui.common.FotoCompletaDialogFragment;
import pe.edu.usat.sitelog.ui.common.ViewModelFactories;
import pe.edu.usat.sitelog.util.ImagenUtils;

/** Formulario de incidencia técnica con foto de cámara o galería (Módulo 4 / Flujo 2). */
public class RegistroIncidenciaFragment extends Fragment {

    public static final String ARG_ID_ASIENTO = "idAsientoServidor";
    public static final String ARG_ID_OBRA = "idObra";
    public static final String ARG_NUMERO = "numeroAsiento";

    private FragmentRegistroIncidenciaBinding binding;
    private RegistroIncidenciaViewModel viewModel;
    private final List<TipoIncidencia> tipos = new ArrayList<>();
    @Nullable private Uri uriCamara;

    private final ActivityResultLauncher<String> permisoCamara = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), concedido -> {
                if (concedido) abrirCamara();
                else Snackbar.make(binding.getRoot(), R.string.incidencia_permiso_camara, Snackbar.LENGTH_LONG).show();
            });

    private final ActivityResultLauncher<Uri> tomarFoto = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> {
                if (Boolean.TRUE.equals(ok) && uriCamara != null) viewModel.usarFoto(uriCamara);
            });

    /** Selector de fotos del sistema (Android 13+) con respaldo a ACTION_OPEN_DOCUMENT en versiones previas. */
    private final ActivityResultLauncher<PickVisualMediaRequest> elegirFoto = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) viewModel.usarFoto(uri);
            });

    public static Bundle argumentos(int idAsientoServidor, int idObra, @NonNull String numeroAsiento) {
        Bundle args = new Bundle();
        args.putInt(ARG_ID_ASIENTO, idAsientoServidor);
        args.putInt(ARG_ID_OBRA, idObra);
        args.putString(ARG_NUMERO, numeroAsiento);
        return args;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentRegistroIncidenciaBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = requireArguments();
        int idAsiento = args.getInt(ARG_ID_ASIENTO);
        int idObra = args.getInt(ARG_ID_OBRA);
        if (savedInstanceState != null) uriCamara = savedInstanceState.getParcelable("uriCamara");
        viewModel = new ViewModelProvider(this, ViewModelFactories.de(
                requireActivity().getApplication(), RegistroIncidenciaViewModel.class,
                app -> new RegistroIncidenciaViewModel(app, idAsiento, idObra)))
                .get(RegistroIncidenciaViewModel.class);

        binding.tvAviso.setText(getString(R.string.incidencia_aviso, args.getString(ARG_NUMERO, "")));
        configurarTipos();

        binding.btnCamara.setOnClickListener(v -> solicitarCamara());
        binding.btnGaleria.setOnClickListener(v -> elegirFoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build()));
        binding.btnQuitarFoto.setOnClickListener(v -> viewModel.quitarFoto());
        binding.btnRegistrar.setOnClickListener(v -> viewModel.registrar(
                String.valueOf(binding.etDescripcion.getText()), String.valueOf(binding.etImpacto.getText())));

        viewModel.getFoto().observe(getViewLifecycleOwner(), this::renderFoto);
        viewModel.getProcesandoFoto().observe(getViewLifecycleOwner(), p -> actualizarBotones());
        viewModel.getGuardando().observe(getViewLifecycleOwner(), g -> actualizarBotones());
        viewModel.getErrorTipo().observe(getViewLifecycleOwner(), e ->
                binding.tilTipo.setError(e != null ? getString(e) : null));
        viewModel.getErrorDescripcion().observe(getViewLifecycleOwner(), e ->
                binding.tilDescripcion.setError(e != null ? getString(e) : null));
        // El error desaparece apenas se escribe la descripción.
        AlCambiarTexto.en(binding.etDescripcion, viewModel::limpiarErrorDescripcion);
        // Con algo escrito o una foto adjunta, «Atrás» pregunta antes de descartarlo.
        ConfirmarSalida.registrar(this, () -> viewModel.getFoto().getValue() != null
                || CamposFormulario.cambiaron(new String[]{null, "", ""}, new String[]{
                        binding.actTipo.getText() != null ? binding.actTipo.getText().toString() : null,
                        binding.etDescripcion.getText() != null ? binding.etDescripcion.getText().toString() : "",
                        binding.etImpacto.getText() != null ? binding.etImpacto.getText().toString() : ""}));
        viewModel.getMensaje().observe(getViewLifecycleOwner(), e -> {
            Integer m = e.consumir();
            if (m != null) Snackbar.make(binding.getRoot(), m, Snackbar.LENGTH_LONG).show();
        });
        viewModel.getResultado().observe(getViewLifecycleOwner(), e -> {
            IncidenciaConEnvio r = e.consumir();
            if (r != null) onRegistrada(r);
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (uriCamara != null) outState.putParcelable("uriCamara", uriCamara);
    }

    private void configurarTipos() {
        tipos.clear();
        List<String> etiquetas = new ArrayList<>();
        for (TipoIncidencia t : TipoIncidencia.values()) {
            tipos.add(t);
            etiquetas.add(getString(t.getEtiqueta()));
        }
        binding.actTipo.setAdapter(new ArrayAdapter<>(requireContext(), R.layout.item_dropdown, etiquetas));
        binding.actTipo.setOnItemClickListener((p, v, pos, id) -> viewModel.seleccionarTipo(tipos.get(pos)));
        viewModel.getTipo().observe(getViewLifecycleOwner(), t ->
                binding.actTipo.setText(t != null ? getString(t.getEtiqueta()) : "", false));
    }

    // ------------------------------------------------------------------ Foto

    private void solicitarCamara() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            abrirCamara();
        } else {
            permisoCamara.launch(Manifest.permission.CAMERA);
        }
    }

    private void abrirCamara() {
        try {
            uriCamara = ImagenUtils.crearUriCamara(requireContext());
            tomarFoto.launch(uriCamara);
        } catch (IOException | RuntimeException e) {
            Snackbar.make(binding.getRoot(), R.string.incidencia_error_camara, Snackbar.LENGTH_LONG).show();
        }
    }

    private void renderFoto(@Nullable File archivo) {
        boolean hay = archivo != null && archivo.exists();
        binding.contenedorFoto.setVisibility(hay ? View.VISIBLE : View.GONE);
        binding.btnQuitarFoto.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (!hay) return;
        Glide.with(this).load(archivo).into(binding.ivFoto);
        binding.ivFoto.setOnClickListener(v -> FotoCompletaDialogFragment.mostrar(
                getChildFragmentManager(), archivo.getAbsolutePath(), 0));
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(archivo.getAbsolutePath(), o);
        binding.tvTamanoFoto.setText(getString(R.string.incidencia_foto_info, o.outWidth, o.outHeight,
                Formatter.formatShortFileSize(requireContext(), archivo.length())));
    }

    private void actualizarBotones() {
        boolean foto = Boolean.TRUE.equals(viewModel.getProcesandoFoto().getValue());
        boolean guardando = Boolean.TRUE.equals(viewModel.getGuardando().getValue());
        binding.pbFoto.setVisibility(foto ? View.VISIBLE : View.GONE);
        binding.btnCamara.setEnabled(!foto && !guardando);
        binding.btnGaleria.setEnabled(!foto && !guardando);
        binding.btnRegistrar.setEnabled(!foto && !guardando);
        binding.btnRegistrar.setText(guardando ? R.string.registro_enviando : R.string.incidencia_registrar);
    }

    // ------------------------------------------------------------------ Resultado

    private void onRegistrada(@NonNull IncidenciaConEnvio r) {
        EstadoSync sync = r.getEstadoSync();
        String mensaje;
        if (sync == EstadoSync.SINCRONIZADO) {
            mensaje = getString(R.string.incidencia_registrada);
        } else if (sync == EstadoSync.RECHAZADO) {
            mensaje = getString(R.string.incidencia_rechazada,
                    r.ultimoError != null ? r.ultimoError : getString(R.string.error_desconocido));
        } else {
            mensaje = getString(R.string.incidencia_pendiente);
        }
        MensajesNavegacion.publicarEnAnterior(this, mensaje);
        NavHostFragment.findNavController(this).popBackStack();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
