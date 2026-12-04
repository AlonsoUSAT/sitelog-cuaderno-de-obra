package pe.edu.usat.sitelog.ui.common;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.TextView;

import androidx.annotation.NonNull;

/**
 * Ejecuta una acción cada vez que cambia el texto de un campo, lo escriba el usuario o lo llene la app
 * (por ejemplo «Usar mi ubicación»). Los formularios lo usan para quitar el error de ese campo apenas
 * se corrige, sin esperar a pulsar de nuevo el botón.
 */
public final class AlCambiarTexto {

    private AlCambiarTexto() {
    }

    public static void en(@NonNull TextView campo, @NonNull Runnable accion) {
        campo.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                accion.run();
            }
        });
    }
}
