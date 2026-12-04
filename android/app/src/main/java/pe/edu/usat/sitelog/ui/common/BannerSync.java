package pe.edu.usat.sitelog.ui.common;

import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.sharedpreferences.SyncPreferences.UltimaSync;
import pe.edu.usat.sitelog.util.FechaUtils;

/**
 * Banner común de conectividad y sincronización (Módulos 5 y 6): modo offline, cantidad de
 * operaciones pendientes, envío en curso y resultado de la última sincronización.
 */
public final class BannerSync {

    private BannerSync() {
    }

    /**
     * @param sinConexion   sin red (se muestra la caché de Room)
     * @param pendientes    operaciones PENDIENTES en la cola
     * @param sincronizando WorkManager está enviando en este momento
     * @param ultima        resultado de la última sincronización (puede ser null)
     */
    public static void render(@NonNull View banner, @NonNull ImageView icono, @NonNull TextView titulo,
                              @NonNull TextView detalle, boolean sinConexion, int pendientes,
                              boolean sincronizando, @Nullable UltimaSync ultima) {
        Context ctx = banner.getContext();
        Resources res = ctx.getResources();
        boolean visible = sinConexion || pendientes > 0 || sincronizando;
        banner.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) return;

        String pend = res.getQuantityString(R.plurals.asientos_pendientes, pendientes, pendientes);
        if (sincronizando) {
            titulo.setText(ctx.getString(R.string.banner_sincronizando, pend));
            icono.setImageResource(R.drawable.ic_sync);
        } else if (sinConexion) {
            titulo.setText(pendientes > 0
                    ? ctx.getString(R.string.banner_sin_conexion_pendientes, pend)
                    : ctx.getString(R.string.banner_sin_conexion));
            icono.setImageResource(R.drawable.ic_cloud_off);
        } else {
            titulo.setText(ctx.getString(R.string.banner_pendientes_reintento, pend));
            icono.setImageResource(R.drawable.ic_sync);
        }
        icono.setColorFilter(ContextCompat.getColor(ctx, R.color.estado_observado));

        String textoUltima = textoUltimaSync(ctx, ultima);
        detalle.setVisibility(textoUltima != null ? View.VISIBLE : View.GONE);
        detalle.setText(textoUltima);
    }

    /** «Última sincronización 23:10 · 2 enviados, 1 rechazado» o la causa del último fallo. */
    @Nullable
    public static String textoUltimaSync(@NonNull Context ctx, @Nullable UltimaSync u) {
        if (u == null) return null;
        String hora = FechaUtils.formatoFechaHora(u.fecha);
        switch (u.estado) {
            case SIN_CONEXION:
                return ctx.getString(R.string.sync_ultima_sin_conexion, hora);
            case ERROR_SERVIDOR:
                return ctx.getString(R.string.sync_ultima_error_servidor, hora);
            case SESION_EXPIRADA:
                return ctx.getString(R.string.sync_ultima_sesion, hora);
            default:
                return ctx.getString(R.string.sync_ultima_ok, hora,
                        ctx.getResources().getQuantityString(R.plurals.sync_enviados, u.enviados, u.enviados),
                        ctx.getResources().getQuantityString(R.plurals.sync_rechazados, u.rechazados, u.rechazados));
        }
    }
}
