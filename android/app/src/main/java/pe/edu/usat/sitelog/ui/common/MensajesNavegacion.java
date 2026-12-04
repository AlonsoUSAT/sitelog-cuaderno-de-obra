package pe.edu.usat.sitelog.ui.common;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.snackbar.Snackbar;

/**
 * Mensajes de resultado entre pantallas mediante el SavedStateHandle de Navigation
 * (por ejemplo, «Incidencia registrada» al volver del formulario al detalle).
 */
public final class MensajesNavegacion {

    public static final String CLAVE = "mensaje";

    private MensajesNavegacion() {
    }

    /** Deja el mensaje en la pantalla anterior; se mostrará al volver a ella. */
    public static void publicarEnAnterior(@NonNull Fragment origen, @NonNull String mensaje) {
        NavBackStackEntry anterior = NavHostFragment.findNavController(origen).getPreviousBackStackEntry();
        if (anterior != null) anterior.getSavedStateHandle().set(CLAVE, mensaje);
    }

    /** Muestra como Snackbar los mensajes que otras pantallas dejen para este destino. */
    public static void escuchar(@NonNull Fragment destino, @NonNull View ancla) {
        NavBackStackEntry propia = NavHostFragment.findNavController(destino).getCurrentBackStackEntry();
        if (propia == null) return;
        propia.getSavedStateHandle().<String>getLiveData(CLAVE).observe(destino.getViewLifecycleOwner(), m -> {
            if (m == null) return;
            Snackbar.make(ancla, m, Snackbar.LENGTH_LONG).show();
            propia.getSavedStateHandle().remove(CLAVE);
        });
    }
}
