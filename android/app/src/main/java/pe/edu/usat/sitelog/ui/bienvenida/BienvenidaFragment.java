package pe.edu.usat.sitelog.ui.bienvenida;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.vectordrawable.graphics.drawable.Animatable2Compat;
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.databinding.FragmentBienvenidaBinding;
import pe.edu.usat.sitelog.sharedpreferences.BienvenidaPreferences;

/**
 * Primera apertura de la app: el logo se «construye» (los pisos del rascacielos suben y la grúa baja
 * la viga), aparecen el nombre y el lema y, al terminar, el botón «Comenzar» lleva al Login.
 * Si el sistema tiene las animaciones desactivadas (accesibilidad) se muestra todo de inmediato.
 */
public class BienvenidaFragment extends Fragment {

    private static final long DURACION_TEXTO_MS = 450L;

    private FragmentBienvenidaBinding binding;
    private AnimatedVectorDrawableCompat animacion;
    private final Animatable2Compat.AnimationCallback alTerminar = new Animatable2Compat.AnimationCallback() {
        @Override
        public void onAnimationEnd(Drawable drawable) {
            mostrarBoton(true);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentBienvenidaBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.btnComenzar.setOnClickListener(v -> comenzar());

        // Al girar la pantalla o sin animaciones del sistema no se repite la animación.
        if (savedInstanceState != null || !animacionesActivas()) {
            mostrarFinal();
            return;
        }
        animar();
    }

    private void animar() {
        // Se crea con la versión Compat (en API 24+ envuelve la nativa) para poder escuchar su final.
        animacion = AnimatedVectorDrawableCompat.create(requireContext(), R.drawable.avd_logo_construccion);
        if (animacion == null) {
            mostrarFinal();
            return;
        }
        binding.ivLogo.setImageDrawable(animacion);
        animacion.registerAnimationCallback(alTerminar);

        // Los textos entran mientras se levanta el edificio.
        long retraso = 500L;
        for (View texto : new View[]{binding.tvNombre, binding.tvLema, binding.tvMensaje}) {
            texto.setAlpha(0f);
            texto.setTranslationY(getResources().getDimension(R.dimen.espacio_s));
            texto.animate().alpha(1f).translationY(0f).setStartDelay(retraso)
                    .setDuration(DURACION_TEXTO_MS).start();
            retraso += 150L;
        }
        animacion.start();
    }

    /** Logo ya construido y botón visible, sin animación. */
    private void mostrarFinal() {
        binding.ivLogo.setImageResource(R.drawable.ic_sitelog_logo);
        mostrarBoton(false);
    }

    private void mostrarBoton(boolean animado) {
        if (binding == null) return;
        binding.btnComenzar.setVisibility(View.VISIBLE);
        if (animado) {
            binding.btnComenzar.setAlpha(0f);
            binding.btnComenzar.animate().alpha(1f).setDuration(DURACION_TEXTO_MS).start();
        }
    }

    /** Respeta «Quitar animaciones» / escala de animación 0 del sistema. */
    private boolean animacionesActivas() {
        float escala = Settings.Global.getFloat(requireContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        return escala > 0f;
    }

    private void comenzar() {
        BienvenidaPreferences.marcarMostrada(requireContext());
        NavHostFragment.findNavController(this).navigate(R.id.action_bienvenida_to_login);
    }

    @Override
    public void onDestroyView() {
        if (animacion != null) {
            animacion.unregisterAnimationCallback(alTerminar);
            animacion.stop();
            animacion = null;
        }
        super.onDestroyView();
        binding = null;
    }
}
