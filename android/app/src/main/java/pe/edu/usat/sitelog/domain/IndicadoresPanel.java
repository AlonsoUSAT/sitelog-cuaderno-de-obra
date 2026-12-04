package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.util.FechaUtils;

/**
 * Indicadores del Panel que no trae {@code GET /supervision/kpis-contractuales} y se cuentan en la app
 * con datos de otras APIs que ya existen ({@code GET /obras/{id}/asientos}, {@code GET /usuarios/...}).
 * Sin dependencias de Android para probarse con JUnit.
 */
public final class IndicadoresPanel {

    /** Ventana de «Actividad de la semana». */
    public static final long SIETE_DIAS_MS = 7L * 24 * 60 * 60 * 1000;

    private IndicadoresPanel() {
    }

    /** Asientos CERRADOS cuya formalización (cierre con sello) cae en el mes calendario de {@code ahoraMs}. */
    public static int cerradosEnElMes(@Nullable List<AsientoResponse> asientos, long ahoraMs, @NonNull TimeZone zona) {
        if (asientos == null) return 0;
        Calendar hoy = Calendar.getInstance(zona);
        hoy.setTimeInMillis(ahoraMs);
        Calendar cierre = Calendar.getInstance(zona);
        int total = 0;
        for (AsientoResponse a : asientos) {
            if (a == null || !EstadoAsiento.CERRADO.name().equals(a.estado)) continue;
            Long fecha = FechaUtils.isoAEpoch(a.fechaFormalizacion);
            if (fecha == null) continue;
            cierre.setTimeInMillis(fecha);
            if (cierre.get(Calendar.YEAR) == hoy.get(Calendar.YEAR)
                    && cierre.get(Calendar.MONTH) == hoy.get(Calendar.MONTH)) {
                total++;
            }
        }
        return total;
    }

    /** Asientos registrados en el servidor en los últimos 7 días (hasta {@code ahoraMs}). */
    public static int registradosUltimos7Dias(@Nullable List<AsientoResponse> asientos, long ahoraMs) {
        if (asientos == null) return 0;
        long desde = ahoraMs - SIETE_DIAS_MS;
        int total = 0;
        for (AsientoResponse a : asientos) {
            if (a == null) continue;
            Long fecha = FechaUtils.isoAEpoch(a.fechaRegistro);
            if (fecha != null && fecha >= desde && fecha <= ahoraMs) total++;
        }
        return total;
    }

    /** Cuentas activas sin obra a su cargo: listas para asignarlas a una obra nueva. */
    public static int libres(@Nullable List<UsuarioResponse> usuarios) {
        if (usuarios == null) return 0;
        int total = 0;
        for (UsuarioResponse u : usuarios) {
            if (u != null && u.estaActivo() && u.idObraActual == null) total++;
        }
        return total;
    }
}
