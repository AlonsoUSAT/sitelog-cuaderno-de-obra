package pe.edu.usat.sitelog.data.location;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;
import androidx.lifecycle.LiveData;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

/**
 * Lecturas GPS de alta precisión con FusedLocationProviderClient (R2). Solo escucha mientras
 * hay observadores activos, así no consume batería fuera del formulario.
 */
public class UbicacionLiveData extends LiveData<UbicacionLiveData.Lectura> {

    private static final long INTERVALO_MS = 2_000L;

    /** Estado de la fuente de ubicación. */
    public enum Estado { SIN_PERMISO, GPS_DESACTIVADO, BUSCANDO, OK }

    /** Lectura inmutable lista para la regla de geocerca. */
    public static final class Lectura {
        @NonNull public final Estado estado;
        public final double latitud;
        public final double longitud;
        public final double precisionM;
        public final boolean esMock;
        /** Hora UTC de la lectura (Location.getTime()). */
        public final long timestamp;
        /** Instante de la lectura en reloj monotónico, para calcular su antigüedad. */
        public final long elapsedRealtimeMs;

        Lectura(@NonNull Estado estado, @Nullable Location location) {
            this.estado = estado;
            if (location != null) {
                latitud = location.getLatitude();
                longitud = location.getLongitude();
                precisionM = location.hasAccuracy() ? location.getAccuracy() : Double.MAX_VALUE;
                esMock = esUbicacionSimulada(location);
                timestamp = location.getTime();
                elapsedRealtimeMs = location.getElapsedRealtimeNanos() / 1_000_000L;
            } else {
                latitud = longitud = 0;
                precisionM = Double.MAX_VALUE;
                esMock = false;
                timestamp = 0;
                elapsedRealtimeMs = 0;
            }
        }

        public boolean tieneCoordenadas() {
            return estado == Estado.OK;
        }

        /** Antigüedad actual de la lectura (regla de 60 s, sección 8.1). */
        public long antiguedadMs() {
            return SystemClock.elapsedRealtime() - elapsedRealtimeMs;
        }
    }

    private final Context context;
    private final FusedLocationProviderClient client;

    private final LocationCallback callback = new LocationCallback() {
        @Override
        public void onLocationResult(@NonNull LocationResult result) {
            Location ultima = result.getLastLocation();
            if (ultima != null) setValue(new Lectura(Estado.OK, ultima));
        }
    };

    public UbicacionLiveData(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.client = LocationServices.getFusedLocationProviderClient(this.context);
    }

    @Override
    protected void onActive() {
        iniciar();
    }

    @Override
    protected void onInactive() {
        client.removeLocationUpdates(callback);
    }

    /** Vuelve a intentar tras conceder el permiso o activar el GPS. */
    public void reintentar() {
        client.removeLocationUpdates(callback);
        if (hasActiveObservers()) iniciar();
    }

    @SuppressLint("MissingPermission") // Se verifica en tienePermiso()
    private void iniciar() {
        if (!tienePermiso()) {
            setValue(new Lectura(Estado.SIN_PERMISO, null));
            return;
        }
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null || !LocationManagerCompat.isLocationEnabled(lm)) {
            setValue(new Lectura(Estado.GPS_DESACTIVADO, null));
            return;
        }
        if (getValue() == null || !getValue().tieneCoordenadas()) {
            setValue(new Lectura(Estado.BUSCANDO, null));
        }
        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVALO_MS)
                .setMinUpdateIntervalMillis(INTERVALO_MS / 2)
                .build();
        client.requestLocationUpdates(request, callback, Looper.getMainLooper());
    }

    private boolean tienePermiso() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressWarnings("deprecation")
    static boolean esUbicacionSimulada(@NonNull Location location) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return location.isMock();
        }
        return location.isFromMockProvider();
    }
}
