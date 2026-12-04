package pe.edu.usat.sitelog.fcm;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.MainActivity;

/** Canal y construcción de las notificaciones contractuales (Módulo 8). */
public final class NotificacionesHelper {

    /** Debe coincidir con el meta-data default_notification_channel_id del manifest. */
    public static final String CANAL_ASIENTOS = "asientos_y_plazos";

    private NotificacionesHelper() {
    }

    /** Crea el canal (Android 8+). Es idempotente: se puede llamar en cada arranque. */
    public static void crearCanales(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationChannel canal = new NotificationChannel(CANAL_ASIENTOS,
                context.getString(R.string.notif_canal_nombre), NotificationManager.IMPORTANCE_HIGH);
        canal.setDescription(context.getString(R.string.notif_canal_descripcion));
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(canal);
    }

    /** En Android 13+ se necesita el permiso POST_NOTIFICATIONS concedido en tiempo de ejecución. */
    public static boolean puedeNotificar(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    /**
     * Muestra una notificación que, al tocarla, abre el detalle del asiento (deep link, reto R4).
     * Se usa cuando la app está en primer plano; en segundo plano la muestra el sistema.
     */
    public static void mostrar(@NonNull Context context, @Nullable String titulo, @Nullable String cuerpo,
                               @Nullable String tipo, @Nullable String idAsiento) {
        if (!puedeNotificar(context)) return;
        crearCanales(context);

        Intent abrir = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(DeepLinkAsiento.EXTRA_ID_ASIENTO, idAsiento)
                .putExtra(DeepLinkAsiento.EXTRA_TIPO, tipo);
        Integer id = DeepLinkAsiento.idAsiento(idAsiento);
        int requestCode = id != null ? id : (int) (System.currentTimeMillis() & 0xFFFFFF);
        PendingIntent pendiente = PendingIntent.getActivity(context, requestCode, abrir,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String tituloFinal = titulo != null && !titulo.equals("SiteLog")
                ? titulo : context.getString(DeepLinkAsiento.titulo(tipo));
        NotificationCompat.Builder n = new NotificationCompat.Builder(context, CANAL_ASIENTOS)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setColor(ContextCompat.getColor(context, R.color.primary))
                .setContentTitle(tituloFinal)
                .setContentText(cuerpo)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(cuerpo))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(pendiente);
        try {
            NotificationManagerCompat.from(context).notify(requestCode, n.build());
        } catch (SecurityException ignorado) {
            // El usuario revocó el permiso entre la comprobación y el envío.
        }
    }
}
