package pe.edu.usat.sitelog.ui.common;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;

import java.io.File;

import pe.edu.usat.sitelog.data.remote.api.RecursosProtegidos;
import pe.edu.usat.sitelog.databinding.DialogFotoCompletaBinding;

/**
 * Foto de evidencia a pantalla completa con zoom. Muestra la foto local (incidencia aún sin enviar o
 * vista previa del formulario) o la del servidor (GET /incidencias/evidencias/{id}/archivo con el JWT).
 */
public class FotoCompletaDialogFragment extends DialogFragment {

    private static final String TAG = "foto_completa";
    private static final String ARG_RUTA = "ruta_local";
    private static final String ARG_ID_EVIDENCIA = "id_evidencia";
    /** Lado mayor con el que se decodifica: nítida al ampliar sin agotar la memoria. */
    private static final int LADO_MAXIMO = 2048;

    private DialogFotoCompletaBinding binding;
    private int margenCerrar = -1;
    private int margenAyuda = -1;

    /** Abre la foto: una ruta local o, si es null, la evidencia del servidor con ese id. */
    public static void mostrar(@NonNull FragmentManager fm, @Nullable String rutaLocal, int idEvidencia) {
        if (fm.findFragmentByTag(TAG) != null) return;
        Bundle args = new Bundle();
        args.putString(ARG_RUTA, rutaLocal);
        args.putInt(ARG_ID_EVIDENCIA, idEvidencia);
        FotoCompletaDialogFragment f = new FotoCompletaDialogFragment();
        f.setArguments(args);
        f.show(fm, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_TITLE, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = DialogFotoCompletaBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.btnCerrar.setOnClickListener(v -> dismiss());

        Bundle args = requireArguments();
        String ruta = args.getString(ARG_RUTA);
        Object fuente = ruta != null ? new File(ruta)
                : RecursosProtegidos.fotoEvidencia(requireContext(), args.getInt(ARG_ID_EVIDENCIA));
        Glide.with(this)
                .load(fuente)
                .downsample(DownsampleStrategy.FIT_CENTER)
                .override(LADO_MAXIMO)
                .dontTransform()
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, @Nullable Object model,
                                                @NonNull Target<Drawable> target, boolean isFirstResource) {
                        if (binding != null) {
                            binding.pbFoto.setVisibility(View.GONE);
                            binding.tvError.setVisibility(View.VISIBLE);
                            binding.tvAyuda.setVisibility(View.GONE);
                        }
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(@NonNull Drawable resource, @NonNull Object model,
                                                   Target<Drawable> target, @NonNull DataSource dataSource,
                                                   boolean isFirstResource) {
                        if (binding != null) binding.pbFoto.setVisibility(View.GONE);
                        return false;
                    }
                })
                .into(binding.ivFoto);
    }

    /**
     * La ventana ocupa toda la pantalla, también detrás de la barra de estado y de navegación (en negro,
     * con íconos claros); el ✕ y la ayuda se apartan de esas barras para no quedar tapados.
     */
    @Override
    public void onStart() {
        super.onStart();
        Dialog dialogo = getDialog();
        Window w = dialogo != null ? dialogo.getWindow() : null;
        if (w == null || binding == null) return;
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        w.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        WindowCompat.setDecorFitsSystemWindows(w, false);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) w.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        WindowInsetsControllerCompat barras = WindowCompat.getInsetsController(w, w.getDecorView());
        barras.setAppearanceLightStatusBars(false);
        barras.setAppearanceLightNavigationBars(false);

        // Márgenes del diseño, tomados una sola vez (onStart se repite al volver a la app).
        if (margenCerrar < 0) {
            margenCerrar = ((ViewGroup.MarginLayoutParams) binding.btnCerrar.getLayoutParams()).topMargin;
            margenAyuda = ((ViewGroup.MarginLayoutParams) binding.tvAyuda.getLayoutParams()).bottomMargin;
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets sistema = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            ViewGroup.MarginLayoutParams cerrar = (ViewGroup.MarginLayoutParams) binding.btnCerrar.getLayoutParams();
            cerrar.topMargin = margenCerrar + sistema.top;
            cerrar.setMarginEnd(margenCerrar + sistema.right);
            binding.btnCerrar.setLayoutParams(cerrar);
            ViewGroup.MarginLayoutParams ayuda = (ViewGroup.MarginLayoutParams) binding.tvAyuda.getLayoutParams();
            ayuda.bottomMargin = margenAyuda + sistema.bottom;
            binding.tvAyuda.setLayoutParams(ayuda);
            return insets;
        });
        ViewCompat.requestApplyInsets(binding.getRoot());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
