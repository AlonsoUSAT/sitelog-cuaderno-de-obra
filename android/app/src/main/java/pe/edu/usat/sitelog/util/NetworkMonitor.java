package pe.edu.usat.sitelog.util;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

/**
 * LiveData que emite {@code true} cuando el dispositivo tiene una red con acceso a Internet.
 * Solo escucha cambios mientras hay observadores activos.
 */
public class NetworkMonitor extends LiveData<Boolean> {

    private final ConnectivityManager connectivityManager;

    private final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(@NonNull Network network) {
            postValue(true);
        }

        @Override
        public void onLost(@NonNull Network network) {
            postValue(estaConectado());
        }
    };

    public NetworkMonitor(@NonNull Context context) {
        connectivityManager = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        setValue(estaConectado());
    }

    @Override
    protected void onActive() {
        setValue(estaConectado());
        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        connectivityManager.registerNetworkCallback(request, callback);
    }

    @Override
    protected void onInactive() {
        connectivityManager.unregisterNetworkCallback(callback);
    }

    public boolean estaConectado() {
        if (connectivityManager == null) return false;
        Network red = connectivityManager.getActiveNetwork();
        if (red == null) return false;
        NetworkCapabilities capacidades = connectivityManager.getNetworkCapabilities(red);
        return capacidades != null
                && capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
