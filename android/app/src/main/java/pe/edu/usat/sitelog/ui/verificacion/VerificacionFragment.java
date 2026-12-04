package pe.edu.usat.sitelog.ui.verificacion;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.dto.response.VerificacionResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.FragmentVerificacionBinding;
import pe.edu.usat.sitelog.databinding.ItemDatoBinding;
import pe.edu.usat.sitelog.ui.common.AsientoUi;
import pe.edu.usat.sitelog.util.FechaUtils;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Lector del QR de la ficha impresa y resultado de la verificación (sección 9.3 / Flujo 4).
 * El QR solo contiene la URL con el token; el servidor recalcula hash y sello HMAC.
 */
public class VerificacionFragment extends Fragment {

    private FragmentVerificacionBinding binding;
    private VerificacionViewModel viewModel;

    /** Lector ZXing (journeyapps): pide el permiso de cámara y devuelve el texto del QR. */
    private final ActivityResultLauncher<ScanOptions> escanear = registerForActivityResult(
            new ScanContract(), resultado -> {
                if (resultado.getContents() != null) viewModel.verificar(resultado.getContents());
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentVerificacionBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(VerificacionViewModel.class);

        binding.btnEscanear.setOnClickListener(v -> escanear.launch(new ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(getString(R.string.verificar_prompt_camara))
                .setBeepEnabled(false)
                .setOrientationLocked(false)));
        binding.btnVerificar.setOnClickListener(v -> viewModel.verificar(String.valueOf(binding.etToken.getText())));
        binding.etToken.setOnEditorActionListener((v, actionId, e) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                viewModel.verificar(String.valueOf(binding.etToken.getText()));
                return true;
            }
            return false;
        });

        viewModel.getToken().observe(getViewLifecycleOwner(), t -> {
            if (t != null && !t.contentEquals(String.valueOf(binding.etToken.getText()))) binding.etToken.setText(t);
        });
        viewModel.getErrorToken().observe(getViewLifecycleOwner(), e -> {
            binding.tilToken.setError(e != null ? getString(e) : null);
            // Un token mal escrito no se envía: se quita el resultado anterior para no confundirlo con este.
            if (e != null) {
                binding.cardResultado.setVisibility(View.GONE);
                binding.tvTituloSellada.setVisibility(View.GONE);
                binding.cardSellada.setVisibility(View.GONE);
            }
        });
        viewModel.getEstado().observe(getViewLifecycleOwner(), this::render);
    }

    private void render(@Nullable Resource<VerificacionResponse> r) {
        if (r == null) return;
        boolean cargando = r.isLoading();
        binding.pbVerificando.setVisibility(cargando ? View.VISIBLE : View.GONE);
        binding.btnEscanear.setEnabled(!cargando);
        binding.btnVerificar.setEnabled(!cargando);
        if (cargando) return;

        binding.cardResultado.setVisibility(View.VISIBLE);
        binding.contenedorDatos.removeAllViews();
        if (r.status == Resource.Status.ERROR || r.data == null) {
            pintar(R.drawable.ic_error_outline, R.color.text_secondary, getString(R.string.verificar_no_disponible));
            binding.tvMensaje.setText(r.error != null
                    ? ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error) : getString(R.string.error_desconocido));
            ocultarSellada();
            return;
        }

        VerificacionResponse v = r.data;
        if (VerificacionResponse.VALIDO.equals(v.resultado)) {
            pintar(R.drawable.ic_verified, R.color.estado_cerrado, getString(R.string.verificar_valido));
        } else if (VerificacionResponse.ALTERADO.equals(v.resultado)) {
            pintar(R.drawable.ic_warning, R.color.plazo_vencido, getString(R.string.verificar_alterado));
        } else {
            pintar(R.drawable.ic_help, R.color.text_secondary, getString(R.string.verificar_no_encontrado));
        }
        binding.tvMensaje.setText(v.mensaje != null ? v.mensaje
                : getString(R.string.verificar_no_encontrado_mensaje));

        LinearLayout c = binding.contenedorDatos;
        dato(c, R.string.verificar_dato_obra, v.obraCodigo);
        if (v.numeroCorrelativo != null) dato(c, R.string.verificar_dato_asiento,
                AsientoUi.numero(requireContext(), v.numeroCorrelativo) + " · " + AsientoUi.tipo(requireContext(), v.tipo));
        dato(c, R.string.dato_tipo_cierre, v.tipoCierre != null ? AsientoUi.tipoRespuesta(requireContext(), v.tipoCierre) : null);
        dato(c, R.string.dato_fecha_formalizacion, fecha(v.fechaFormalizacion));
        dato(c, R.string.verificar_dato_hash_guardado, prefijo(v.hashGuardado));
        dato(c, R.string.verificar_dato_hash_recalculado, prefijo(v.hashRecalculado));
        if (v.hashCoincide != null) dato(c, R.string.verificar_dato_hash_coincide, siNo(v.hashCoincide));
        if (v.selloCoincide != null) dato(c, R.string.verificar_dato_sello_coincide, siNo(v.selloCoincide));
        dato(c, R.string.verificar_dato_token, v.token);
        dato(c, R.string.verificar_dato_verificado_en, fecha(v.verificadoEn));

        renderVersionSellada(v.versionSellada);
    }

    /** Texto sellado del asiento y sus respuestas, para compararlo con la ficha en papel. */
    private void renderVersionSellada(@Nullable JsonObject doc) {
        if (doc == null) {
            ocultarSellada();
            return;
        }
        binding.tvTituloSellada.setVisibility(View.VISIBLE);
        binding.cardSellada.setVisibility(View.VISIBLE);
        LinearLayout c = binding.contenedorSellada;
        c.removeAllViews();
        dato(c, R.string.registro_titulo_campo, texto(doc, "titulo"));
        dato(c, R.string.registro_descripcion, texto(doc, "descripcion"));
        if (doc.has("respuestas") && doc.get("respuestas").isJsonArray()) {
            JsonArray respuestas = doc.getAsJsonArray("respuestas");
            for (JsonElement e : respuestas) {
                if (!e.isJsonObject()) continue;
                JsonObject resp = e.getAsJsonObject();
                dato(c, R.string.verificar_dato_respuesta,
                        AsientoUi.tipoRespuesta(requireContext(), texto(resp, "tipo_respuesta")) + ": " + texto(resp, "descripcion"));
            }
        }
    }

    private void ocultarSellada() {
        binding.tvTituloSellada.setVisibility(View.GONE);
        binding.cardSellada.setVisibility(View.GONE);
    }

    private void pintar(int icono, int color, String titulo) {
        int c = ContextCompat.getColor(requireContext(), color);
        binding.ivResultado.setImageResource(icono);
        binding.ivResultado.setColorFilter(c);
        binding.tvResultado.setText(titulo);
        binding.tvResultado.setTextColor(c);
        binding.cardResultado.setStrokeColor(ColorStateList.valueOf(c));
    }

    private void dato(LinearLayout contenedor, int etiqueta, @Nullable String valor) {
        if (valor == null || valor.trim().isEmpty()) return;
        ItemDatoBinding fila = ItemDatoBinding.inflate(getLayoutInflater(), contenedor, false);
        fila.tvEtiqueta.setText(etiqueta);
        fila.tvValor.setText(valor);
        contenedor.addView(fila.getRoot());
    }

    @Nullable
    private static String texto(JsonObject o, String clave) {
        return o.has(clave) && !o.get(clave).isJsonNull() ? o.get(clave).getAsString() : null;
    }

    @Nullable
    private static String prefijo(@Nullable String hash) {
        if (hash == null) return null;
        return hash.length() > 16 ? hash.substring(0, 16) + "…" : hash;
    }

    @Nullable
    private static String fecha(@Nullable String iso) {
        Long epoch = FechaUtils.isoAEpoch(iso);
        return epoch != null ? FechaUtils.formatoFechaHora(epoch) : null;
    }

    private String siNo(boolean valor) {
        return getString(valor ? R.string.verificar_si : R.string.verificar_no);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
