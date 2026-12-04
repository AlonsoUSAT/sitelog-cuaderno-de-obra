package pe.edu.usat.sitelog.data.location;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

/**
 * Lectura única de la posición actual (FusedLocationProviderClient.getCurrentLocation) para los
 * botones «Usar mi ubicación» del Administrador. El permiso lo pide el Fragment antes de llamar.
 */
public final class UbicacionActual {

    public interface Callback {
        /** {@code location} es null si no hubo lectura (sin permiso, GPS apagado o sin señal). */
        void onResultado(@Nullable Location location);
    }

    private UbicacionActual() {
    }

    public static boolean tienePermiso(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission") // se comprueba con tienePermiso()
    public static void obtener(@NonNull Context context, @NonNull Callback callback) {
        if (!tienePermiso(context)) {
            callback.onResultado(null);
            return;
        }
        LocationServices.getFusedLocationProviderClient(context)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, new CancellationTokenSource().getToken())
                .addOnSuccessListener(callback::onResultado)
                .addOnFailureListener(e -> callback.onResultado(null));
    }
}
