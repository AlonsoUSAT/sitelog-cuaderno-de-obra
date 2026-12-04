package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;

import java.util.Locale;

/**
 * «Cómo llegar» (Módulo 7): URL universal de Google Maps con indicaciones desde la posición
 * actual hasta el frente. Abre la app de Google Maps si está instalada; si no, el navegador.
 */
public final class ComoLlegar {

    public enum Modo {
        A_PIE("walking"), EN_AUTO("driving");

        final String valor;

        Modo(String valor) {
            this.valor = valor;
        }
    }

    private ComoLlegar() {
    }

    /** Sin {@code origin}: Google Maps usa la ubicación actual del dispositivo. */
    @NonNull
    public static String url(double latDestino, double lonDestino, @NonNull Modo modo) {
        return String.format(Locale.US,
                "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f&travelmode=%s",
                latDestino, lonDestino, modo.valor);
    }
}
