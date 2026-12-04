package pe.edu.usat.sitelog.fcm;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;
import pe.edu.usat.sitelog.sharedpreferences.FcmTokenManager;

/**
 * Recepción de notificaciones FCM (Módulo 8).
 * <ul>
 *   <li>App en segundo plano: el sistema muestra la notificación y, al tocarla, abre la app con
 *       {@code id_asiento} en los extras (deep link).</li>
 *   <li>App en primer plano: llega a {@link #onMessageReceived} y la mostramos nosotros con el
 *       mismo deep link.</li>
 * </ul>
 */
public class SiteLogMessagingService extends FirebaseMessagingService {

    @Override
    public void onNewToken(@NonNull String token) {
        // Firebase rotó el token: se vuelve a registrar en el backend si hay sesión.
        FcmTokenManager.registrar(getApplicationContext(), token);
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage mensaje) {
        Map<String, String> data = mensaje.getData();
        RemoteMessage.Notification n = mensaje.getNotification();
        NotificacionesHelper.mostrar(getApplicationContext(),
                n != null ? n.getTitle() : null,
                n != null ? n.getBody() : data.get("mensaje"),
                data.get(DeepLinkAsiento.EXTRA_TIPO),
                data.get(DeepLinkAsiento.EXTRA_ID_ASIENTO));
        // App abierta: las pantallas visibles (obras, obra, pendientes, asiento) se recargan solas.
        CambiosDelServidor.avisar();
    }
}
