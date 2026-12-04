package pe.edu.usat.sitelog.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Conversión de fechas entre la API (ISO 8601 en UTC, p. ej. {@code 2026-11-05T15:30:00}
 * o con fracción/zona) y la app (epoch en milisegundos, mostrado en hora local).
 */
public final class FechaUtils {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    private FechaUtils() {
    }

    /** Convierte un ISO 8601 del servidor a epoch ms. Sin zona se asume UTC (así guarda MySQL). */
    @Nullable
    public static Long isoAEpoch(@Nullable String iso) {
        if (iso == null || iso.trim().isEmpty()) return null;
        String texto = iso.trim();

        int t = texto.indexOf('T');
        if (t < 0) texto = texto.replace(' ', 'T');
        // Separa la zona (Z, +hh:mm, -hh:mm) que pueda venir al final.
        String zona = null;
        if (texto.endsWith("Z")) {
            zona = "+00:00";
            texto = texto.substring(0, texto.length() - 1);
        } else {
            int signo = Math.max(texto.lastIndexOf('+'), texto.lastIndexOf('-'));
            if (signo > texto.indexOf('T')) {
                zona = texto.substring(signo);
                texto = texto.substring(0, signo);
            }
        }
        // Descarta fracciones de segundo (microsegundos de Python).
        int punto = texto.indexOf('.');
        if (punto > 0) texto = texto.substring(0, punto);

        try {
            SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            formato.setTimeZone(zona != null ? TimeZone.getTimeZone("GMT" + zona) : UTC);
            Date fecha = formato.parse(texto);
            return fecha != null ? fecha.getTime() : null;
        } catch (ParseException e) {
            return null;
        }
    }

    /** Epoch ms → ISO 8601 UTC con sufijo Z (formato que acepta POST /asientos). */
    @NonNull
    public static String epochAIso(long epochMs) {
        SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        formato.setTimeZone(UTC);
        return formato.format(new Date(epochMs));
    }

    /** Fecha y hora local legible: 05/11/2026 10:30. */
    @NonNull
    public static String formatoFechaHora(long epochMs) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date(epochMs));
    }

    /** Solo fecha local: 05/11/2026. */
    @NonNull
    public static String formatoFecha(long epochMs) {
        return new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(new Date(epochMs));
    }
}
