package pe.edu.usat.sitelog.ui.common;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;

/**
 * Desplegable de Residente o Supervisor para «Nueva obra» y «Asignar responsables».
 * Muestra primero a los usuarios libres y después a los que ya están a cargo de otra obra; a estos
 * los muestra atenuados con su obra y no deja elegirlos (regla: un Residente o Supervisor solo puede
 * estar en una obra a la vez).
 */
public final class SelectorResponsable {

    private final TextInputLayout til;
    private final MaterialAutoCompleteTextView campo;
    /** Obra que se edita (0 si es una obra nueva): estar a cargo de ESTA obra no cuenta como ocupado. */
    private final int idObra;
    private final boolean permiteSinAsignar;
    private final List<UsuarioResponse> opciones = new ArrayList<>();
    @Nullable private Integer seleccionado;

    public SelectorResponsable(@NonNull TextInputLayout til, @NonNull MaterialAutoCompleteTextView campo,
                               int idObra, boolean permiteSinAsignar, @Nullable Integer inicial) {
        this.til = til;
        this.campo = campo;
        this.idObra = idObra;
        this.permiteSinAsignar = permiteSinAsignar;
        this.seleccionado = inicial;
        campo.setOnItemClickListener((p, v, pos, id) -> elegir(pos));
    }

    public void setUsuarios(@NonNull List<UsuarioResponse> usuarios) {
        opciones.clear();
        for (UsuarioResponse u : usuarios) if (!u.ocupadoEnOtraObra(idObra)) opciones.add(u);
        for (UsuarioResponse u : usuarios) if (u.ocupadoEnOtraObra(idObra)) opciones.add(u);

        Context ctx = campo.getContext();
        List<String> etiquetas = new ArrayList<>();
        if (permiteSinAsignar) etiquetas.add(ctx.getString(R.string.obra_sin_asignar));
        for (UsuarioResponse u : opciones) etiquetas.add(u.toString());
        campo.setAdapter(new Adaptador(ctx, etiquetas));
        mostrarSeleccion();
    }

    /** Usuario de la opción en esa posición del menú, o null si es «Sin asignar». */
    @Nullable
    private UsuarioResponse usuarioEn(int posicion) {
        int i = permiteSinAsignar ? posicion - 1 : posicion;
        return i >= 0 && i < opciones.size() ? opciones.get(i) : null;
    }

    private boolean ocupado(@Nullable UsuarioResponse u) {
        return u != null && u.ocupadoEnOtraObra(idObra);
    }

    /**
     * Los ocupados se ven atenuados, con la obra en la que están en una segunda línea, y no se
     * pueden tocar: así queda claro por qué no se pueden elegir.
     */
    private final class Adaptador extends ArrayAdapter<String> {

        Adaptador(@NonNull Context ctx, @NonNull List<String> etiquetas) {
            super(ctx, R.layout.item_dropdown, etiquetas);
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return !ocupado(usuarioEn(position));
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            TextView tv = (TextView) super.getView(position, convertView, parent);
            UsuarioResponse u = usuarioEn(position);
            Context ctx = tv.getContext();
            if (ocupado(u)) {
                // Nombre y, debajo, la obra en la que está: completa (sin «…»), aunque ocupe otra línea.
                SpannableStringBuilder sb = new SpannableStringBuilder(String.valueOf(u.nombre)).append('\n');
                int inicio = sb.length();
                sb.append(ctx.getString(R.string.responsable_ocupado_en, u.obraActual));
                sb.setSpan(new RelativeSizeSpan(0.85f), inicio, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                tv.setText(sb);
                tv.setEllipsize(null);
                tv.setMaxLines(Integer.MAX_VALUE);
                tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
            } else {
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setMaxLines(2);
                tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
            }
            return tv;
        }
    }

    @Nullable
    public Integer getSeleccionado() {
        return seleccionado;
    }

    public boolean hayLibres() {
        for (UsuarioResponse u : opciones) if (!u.ocupadoEnOtraObra(idObra)) return true;
        return false;
    }

    private void elegir(int posicion) {
        int i = permiteSinAsignar ? posicion - 1 : posicion;
        if (i < 0) {
            seleccionado = null;
            til.setError(null);
            return;
        }
        UsuarioResponse u = opciones.get(i);
        if (u.ocupadoEnOtraObra(idObra)) {
            til.setError(campo.getContext().getString(R.string.responsable_ocupado, u.nombre, u.obraActual));
            mostrarSeleccion(); // vuelve a la opción anterior
            return;
        }
        til.setError(null);
        seleccionado = u.id;
    }

    private void mostrarSeleccion() {
        for (UsuarioResponse u : opciones) {
            if (seleccionado != null && u.id == seleccionado) {
                campo.setText(u.toString(), false);
                return;
            }
        }
        // Sin responsable todavía: se muestra «Sin asignar» (aunque al reasignar no sea una opción elegible).
        campo.setText(campo.getContext().getString(R.string.obra_sin_asignar), false);
    }
}
