package pe.edu.usat.sitelog.fcm;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/**
 * Deep link de las notificaciones (reto R4). El backend envía {@code data = {tipo, id_asiento}};
 * con la app en segundo plano Android entrega esas mismas claves como extras del Intent.
 */
public final class DeepLinkAsiento {

    public static final String EXTRA_ID_ASIENTO = "id_asiento";
    public static final String EXTRA_TIPO = "tipo";

    private DeepLinkAsiento() {
    }

    /** id de servidor del asiento, o {@code null} si el valor no es un entero positivo. */
    @Nullable
    public static Integer idAsiento(@Nullable String valor) {
        if (valor == null || valor.trim().isEmpty()) return null;
        try {
            int id = Integer.parseInt(valor.trim());
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Título legible según el evento contractual que originó la notificación (Módulo 8). */
    @StringRes
    public static int titulo(@Nullable String tipo) {
        if (tipo == null) return R.string.notif_titulo_generico;
        switch (tipo) {
            case "NUEVA_CONSULTA": return R.string.notif_nueva_consulta;
            case "NUEVA_INSTRUCCION": return R.string.notif_nueva_instruccion;
            case "ASIENTO_OBSERVADO": return R.string.notif_asiento_observado;
            case "ASIENTO_CERRADO": return R.string.notif_asiento_cerrado;
            case "PLAZO_POR_VENCER": return R.string.notif_plazo_por_vencer;
            case "PLAZO_VENCIDO": return R.string.notif_plazo_vencido;
            case "INCIDENCIA_CRITICA": return R.string.notif_incidencia_critica;
            default: return R.string.notif_titulo_generico;
        }
    }
}
