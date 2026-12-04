package pe.edu.usat.sitelog.ui.common;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import pe.edu.usat.sitelog.R;

/**
 * Formularios (Nueva obra, Nuevo/Editar usuario, Redactar asiento, Reportar incidencia): si hay datos
 * escritos, «Atrás» pregunta antes de descartarlos. La flecha de la barra superior pasa por aquí porque
 * MainActivity la trata como «Atrás» en esas pantallas.
 */
public final class ConfirmarSalida {

    /** Dice si el formulario tiene algo que se perdería al salir. */
    public interface Formulario {
        boolean tieneCambios();
    }

    private ConfirmarSalida() {
    }

    public static void registrar(@NonNull Fragment fragment, @NonNull Formulario formulario) {
        registrar(fragment, formulario, null);
    }

    /**
     * @param guardarBorrador si no es null, el diálogo ofrece además «Guardar borrador» (asientos):
     *                        el formulario guarda y vuelve por su cuenta.
     */
    public static void registrar(@NonNull Fragment fragment, @NonNull Formulario formulario,
                                 @Nullable Runnable guardarBorrador) {
        OnBackPressedCallback callback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!formulario.tieneCambios()) {
                    salir(this, fragment);
                    return;
                }
                MaterialAlertDialogBuilder dialogo = new MaterialAlertDialogBuilder(fragment.requireContext())
                        .setTitle(guardarBorrador != null ? R.string.salir_sin_enviar_titulo
                                : R.string.salir_descartar_titulo)
                        .setMessage(guardarBorrador != null ? R.string.salir_descartar_mensaje_borrador
                                : R.string.salir_descartar_mensaje);
                if (guardarBorrador != null) {
                    dialogo.setPositiveButton(R.string.salir_guardar_borrador, (d, w) -> guardarBorrador.run())
                            .setNeutralButton(R.string.salir_descartar, (d, w) -> salir(this, fragment))
                            .setNegativeButton(R.string.salir_seguir_editando, null);
                } else {
                    dialogo.setPositiveButton(R.string.salir_descartar, (d, w) -> salir(this, fragment))
                            .setNegativeButton(R.string.salir_seguir_editando, null);
                }
                dialogo.show();
            }
        };
        fragment.requireActivity().getOnBackPressedDispatcher()
                .addCallback(fragment.getViewLifecycleOwner(), callback);
    }

    private static void salir(@NonNull OnBackPressedCallback callback, @NonNull Fragment fragment) {
        callback.setEnabled(false);
        NavHostFragment.findNavController(fragment).navigateUp();
    }
}
