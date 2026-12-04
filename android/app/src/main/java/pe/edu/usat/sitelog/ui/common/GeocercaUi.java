package pe.edu.usat.sitelog.ui.common;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import java.util.Locale;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.domain.ComoLlegar;
import pe.edu.usat.sitelog.domain.GeocercaValidator;

/** Presentación común de la regla de geocerca (formulario de asiento y mapa de obra). */
public final class GeocercaUi {

    private GeocercaUi() {
    }

    @StringRes
    public static int texto(@NonNull GeocercaValidator.Resultado r) {
        switch (r) {
            case VALIDO: return R.string.geocerca_valida;
            case PRECISION_INSUFICIENTE: return R.string.geocerca_precision_insuficiente;
            case FUERA_DE_GEOCERCA: return R.string.geocerca_fuera;
            case UBICACION_SIMULADA: return R.string.geocerca_simulada;
            case LECTURA_ANTIGUA:
            default: return R.string.geocerca_lectura_antigua;
        }
    }

    /** Verde si es válida, ámbar si solo falta precisión, rojo en cualquier otro rechazo. */
    @ColorRes
    public static int color(@NonNull GeocercaValidator.Resultado r) {
        if (r == GeocercaValidator.Resultado.VALIDO) return R.color.estado_cerrado;
        if (r == GeocercaValidator.Resultado.PRECISION_INSUFICIENTE) return R.color.estado_observado;
        return R.color.plazo_vencido;
    }

    /** «d = … · a = … · r = …  /  d + a = … ≤ r» */
    @NonNull
    public static String formula(@NonNull Context ctx, @NonNull GeocercaValidator.Evaluacion ev) {
        return String.format(Locale.US,
                ctx.getString(ev.esValida() ? R.string.geocerca_formula_ok : R.string.geocerca_formula_error),
                ev.distanciaM, ev.precisionM, ev.radioM, ev.sumaDistanciaPrecision(), ev.radioM);
    }

    /** Abre Google Maps con indicaciones desde la ubicación actual hasta el punto (Módulo 7). */
    public static void comoLlegar(@NonNull Context ctx, double lat, double lon) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(ComoLlegar.url(lat, lon, ComoLlegar.Modo.A_PIE)));
        try {
            ctx.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(ctx, R.string.mapa_sin_app_mapas, Toast.LENGTH_LONG).show();
        }
    }
}
