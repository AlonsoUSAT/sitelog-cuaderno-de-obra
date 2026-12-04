package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;

import pe.edu.usat.sitelog.util.Constants;

/**
 * Regla de la geocerca circular (sección 8): la ubicación es válida solo si {@code d + a <= r}.
 *
 * <p>Es la misma regla, con los mismos códigos y en el mismo orden, que aplica el servidor
 * en {@code app/utils/geo.py}, así la app no permite confirmar algo que el servidor rechazará.
 * No depende de Android: se prueba con tests unitarios.</p>
 */
public final class GeocercaValidator {

    private static final double RADIO_TIERRA_M = 6_371_000.0;

    public enum Resultado {
        VALIDO,
        /** Ubicación simulada (mock location). */
        UBICACION_SIMULADA,
        /** La lectura tiene más de 60 s de antigüedad. */
        LECTURA_ANTIGUA,
        /** Dentro del radio pero el círculo de incertidumbre lo sobrepasa: esperar mejor señal. */
        PRECISION_INSUFICIENTE,
        /** Fuera del perímetro del frente. */
        FUERA_DE_GEOCERCA
    }

    /** Resultado con los valores usados, para mostrarlos al usuario. */
    public static final class Evaluacion {
        @NonNull public final Resultado resultado;
        public final double distanciaM;
        public final double precisionM;
        public final double radioM;

        Evaluacion(@NonNull Resultado resultado, double distanciaM, double precisionM, double radioM) {
            this.resultado = resultado;
            this.distanciaM = distanciaM;
            this.precisionM = precisionM;
            this.radioM = radioM;
        }

        public boolean esValida() {
            return resultado == Resultado.VALIDO;
        }

        public double sumaDistanciaPrecision() {
            return distanciaM + precisionM;
        }
    }

    private GeocercaValidator() {
    }

    /** Distancia geodésica en metros (fórmula de Haversine). */
    public static double distanciaMetros(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dPhi = p2 - p1;
        double dLambda = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dPhi / 2) * Math.sin(dPhi / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dLambda / 2) * Math.sin(dLambda / 2);
        return 2 * RADIO_TIERRA_M * Math.asin(Math.sqrt(a));
    }

    /**
     * @param lat           latitud reportada por el GPS
     * @param lon           longitud reportada por el GPS
     * @param precisionM    precisión horizontal {@code a} (Location.getAccuracy())
     * @param esMock        si la lectura proviene de un proveedor simulado
     * @param antiguedadMs  edad de la lectura respecto de ahora
     * @param latFrente     centro del frente
     * @param lonFrente     centro del frente
     * @param radioM        radio {@code r} del frente
     */
    @NonNull
    public static Evaluacion evaluar(double lat, double lon, double precisionM, boolean esMock,
                                     long antiguedadMs, double latFrente, double lonFrente, double radioM) {
        double d = distanciaMetros(lat, lon, latFrente, lonFrente);

        if (esMock) {
            return new Evaluacion(Resultado.UBICACION_SIMULADA, d, precisionM, radioM);
        }
        if (Math.abs(antiguedadMs) > Constants.MAX_ANTIGUEDAD_UBICACION_MS) {
            return new Evaluacion(Resultado.LECTURA_ANTIGUA, d, precisionM, radioM);
        }
        if (precisionM > radioM) {
            return new Evaluacion(Resultado.PRECISION_INSUFICIENTE, d, precisionM, radioM);
        }
        if (d + precisionM > radioM) {
            Resultado causa = d <= radioM ? Resultado.PRECISION_INSUFICIENTE : Resultado.FUERA_DE_GEOCERCA;
            return new Evaluacion(causa, d, precisionM, radioM);
        }
        return new Evaluacion(Resultado.VALIDO, d, precisionM, radioM);
    }
}
