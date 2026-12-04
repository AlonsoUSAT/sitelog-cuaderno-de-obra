package pe.edu.usat.sitelog.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.chip.Chip;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.TipoAsiento;

/** Formato visual común de asientos (lista y detalle). Solo presentación. */
public final class AsientoUi {

    private AsientoUi() {
    }

    /** «N.º 12» o «S/N» si aún es Borrador (sección 7). */
    @NonNull
    public static String numero(@NonNull Context ctx, @Nullable Integer correlativo) {
        return correlativo != null
                ? ctx.getString(R.string.asiento_numero, correlativo)
                : ctx.getString(R.string.asiento_sin_numero);
    }

    @NonNull
    public static String tipo(@NonNull Context ctx, @Nullable String tipoApi) {
        TipoAsiento tipo = TipoAsiento.desdeApi(tipoApi);
        return tipo != null ? ctx.getString(tipo.getEtiqueta()) : (tipoApi != null ? tipoApi : "");
    }

    /** Chip con el color oficial del estado: gris, azul, ámbar o verde (sección 5.4). */
    public static void pintarEstado(@NonNull Chip chip, @Nullable String estadoApi) {
        Context ctx = chip.getContext();
        EstadoAsiento estado = EstadoAsiento.desdeApi(estadoApi);
        int color = ContextCompat.getColor(ctx, estado != null ? estado.getColor() : R.color.text_secondary);
        chip.setText(estado != null ? ctx.getString(estado.getEtiqueta()) : estadoApi);
        chip.setTextColor(color);
        chip.setChipStrokeColor(ColorStateList.valueOf(color));
    }

    /** ABSOLUCION / OBSERVACION / CONFORMIDAD (tipo de respuesta o de cierre) en texto legible. */
    @NonNull
    public static String tipoRespuesta(@NonNull Context ctx, @Nullable String valorApi) {
        if ("ABSOLUCION".equals(valorApi)) return ctx.getString(R.string.respuesta_absolucion);
        if ("OBSERVACION".equals(valorApi)) return ctx.getString(R.string.respuesta_observacion);
        if ("CONFORMIDAD".equals(valorApi)) return ctx.getString(R.string.respuesta_conformidad);
        return valorApi != null ? valorApi : "";
    }

    /** Fecha a mostrar: la oficial si existe; si no, la de captura. */
    public static long fechaReferencia(@NonNull AsientoEntity a) {
        return a.getFechaRegistro() != null ? a.getFechaRegistro() : a.getFechaCaptura();
    }
}
