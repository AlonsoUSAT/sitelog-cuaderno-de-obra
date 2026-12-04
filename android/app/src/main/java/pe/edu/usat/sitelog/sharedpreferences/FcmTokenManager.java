package pe.edu.usat.sitelog.sharedpreferences;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;

import java.io.IOException;
import java.util.Collections;

import pe.edu.usat.sitelog.BuildConfig;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.util.AppExecutors;

/**
 * Registro del token FCM del dispositivo en el backend (Módulo 1: «al iniciar sesión se obtiene
 * y registra el token FCM; al cerrar sesión se desasocia»). Si el proyecto no tiene
 * google-services.json, Firebase no se inicializa y todo esto se omite sin errores.
 */
public final class FcmTokenManager {

    private static final String TAG = "FcmTokenManager";

    private FcmTokenManager() {
    }

    public static boolean estaDisponible(@NonNull Context context) {
        return BuildConfig.FCM_CONFIGURADO && !FirebaseApp.getApps(context).isEmpty();
    }

    /** Obtiene el token actual y lo registra si hay sesión. Llamar al iniciar sesión y al abrir la app. */
    public static void sincronizar(@NonNull Context context) {
        Context app = context.getApplicationContext();
        if (!estaDisponible(app) || !SessionManager.getInstance(app).haySesionActiva()) return;
        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> registrar(app, token))
                .addOnFailureListener(e -> Log.w(TAG, "No se pudo obtener el token FCM", e));
    }

    /** POST /auth/fcm-token. Se ejecuta en segundo plano y nunca interrumpe a la app. */
    public static void registrar(@NonNull Context context, @NonNull String token) {
        Context app = context.getApplicationContext();
        SessionManager session = SessionManager.getInstance(app);
        session.guardarFcmToken(token);
        if (!session.haySesionActiva()) return; // se registrará al iniciar sesión
        AppExecutors.getInstance().syncIO().execute(() -> {
            try {
                boolean ok = RetrofitClient.getApiService(app)
                        .registrarFcmToken(Collections.singletonMap("fcm_token", token))
                        .execute().isSuccessful();
                Log.i(TAG, ok ? "Token FCM registrado en el servidor" : "El servidor rechazó el token FCM");
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al registrar el token FCM; se reintentará al abrir la app");
            }
        });
    }
}
