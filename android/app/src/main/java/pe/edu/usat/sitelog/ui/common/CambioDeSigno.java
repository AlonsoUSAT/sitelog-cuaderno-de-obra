package pe.edu.usat.sitelog.ui.common;

import android.text.Editable;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.textfield.TextInputLayout;

import pe.edu.usat.sitelog.R;

/**
 * Botón «±» dentro de un campo de coordenada: pone o quita el signo «-». Hace falta porque el teclado
 * numérico de algunos celulares (por ejemplo, Samsung) no muestra la tecla «-», y en el Perú la latitud
 * y la longitud son negativas.
 */
public final class CambioDeSigno {

    private CambioDeSigno() {
    }

    public static void en(@NonNull TextInputLayout campo, @NonNull EditText texto) {
        campo.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        campo.setEndIconDrawable(R.drawable.ic_cambiar_signo);
        campo.setEndIconContentDescription(R.string.coordenada_cambiar_signo);
        campo.setEndIconOnClickListener(v -> {
            texto.setText(alternar(texto.getText()));
            texto.setSelection(texto.length());
            texto.requestFocus();
        });
    }

    /** «-6.77» → «6.77»; «6.77» → «-6.77»; vacío → «-» para seguir escribiendo el número. */
    @NonNull
    static String alternar(@Nullable Editable actual) {
        String t = actual == null ? "" : actual.toString().trim();
        return t.startsWith("-") ? t.substring(1) : "-" + t;
    }
}
