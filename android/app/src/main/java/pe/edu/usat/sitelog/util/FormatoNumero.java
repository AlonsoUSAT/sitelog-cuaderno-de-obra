package pe.edu.usat.sitelog.util;

import androidx.annotation.NonNull;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Cifras del sistema tipográfico: completas hasta 9 999 y abreviadas desde 10 000 («12.5 mil», «3.4 M»).
 * Formato regional de Perú (es-PE: punto decimal y coma de miles). La abreviatura trunca (nunca
 * exagera: 999 999 → «999.9 mil») y quita el «.0».
 * No se usa con datos que tienen valor contractual o técnico: correlativo, coordenadas, hash, montos y fechas.
 */
public final class FormatoNumero {

    public static final Locale PERU = new Locale("es", "PE");
    private static final long MIL = 1_000L;
    private static final long UMBRAL_ABREVIAR = 10_000L;
    private static final long MILLON = 1_000_000L;

    private FormatoNumero() {
    }

    /** Número completo con separador de miles: 1250 → «1,250». Para lectores de pantalla y tooltips. */
    @NonNull
    public static String completo(long valor) {
        return NumberFormat.getIntegerInstance(PERU).format(valor);
    }

    /** Cifra para mostrar en indicadores: completa bajo 10 000 y abreviada desde ahí. */
    @NonNull
    public static String compacto(long valor) {
        long abs = Math.abs(valor);
        if (abs < UMBRAL_ABREVIAR) return completo(valor);
        boolean millones = abs >= MILLON;
        BigDecimal escalado = BigDecimal.valueOf(valor)
                .divide(BigDecimal.valueOf(millones ? MILLON : MIL), 1, RoundingMode.DOWN);
        DecimalFormat formato = new DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(PERU));
        return formato.format(escalado) + (millones ? " M" : " mil");
    }
}
