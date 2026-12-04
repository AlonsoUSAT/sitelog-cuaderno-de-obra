package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Ejemplos de la geocerca (r = 50 m). */
public class GeocercaValidatorTest {

    private static final double LAT_FRENTE = -6.77100;
    private static final double LON_FRENTE = -79.84050;
    private static final double RADIO = 50.0;
    /** Metros por grado de latitud con R = 6 371 000 m. */
    private static final double M_POR_GRADO = Math.PI / 180 * 6_371_000.0;

    private static GeocercaValidator.Evaluacion evaluarA(double distanciaM, double precisionM) {
        double lat = LAT_FRENTE + distanciaM / M_POR_GRADO; // desplazamiento hacia el norte
        return GeocercaValidator.evaluar(lat, LON_FRENTE, precisionM, false, 1_000, LAT_FRENTE, LON_FRENTE, RADIO);
    }

    @Test
    public void haversine_unGradoDeLatitud() {
        double d = GeocercaValidator.distanciaMetros(0, 0, 1, 0);
        assertEquals(M_POR_GRADO, d, 0.01);
    }

    @Test
    public void d30_a12_esValido() {
        GeocercaValidator.Evaluacion e = evaluarA(30, 12);
        assertEquals(GeocercaValidator.Resultado.VALIDO, e.resultado);
        assertEquals(42.0, e.sumaDistanciaPrecision(), 0.05);
        assertTrue(e.esValida());
    }

    @Test
    public void d30_a25_precisionInsuficiente() {
        assertEquals(GeocercaValidator.Resultado.PRECISION_INSUFICIENTE, evaluarA(30, 25).resultado);
    }

    @Test
    public void d10_a60_incertidumbreSuperaElRadio() {
        assertEquals(GeocercaValidator.Resultado.PRECISION_INSUFICIENTE, evaluarA(10, 60).resultado);
    }

    @Test
    public void d65_a5_fueraDeGeocerca() {
        assertEquals(GeocercaValidator.Resultado.FUERA_DE_GEOCERCA, evaluarA(65, 5).resultado);
    }

    @Test
    public void justoEnElLimite_d45_a5_esValido() {
        assertEquals(GeocercaValidator.Resultado.VALIDO, evaluarA(44.9, 5).resultado);
    }

    @Test
    public void ubicacionSimulada_seRechazaAunqueEsteDentro() {
        GeocercaValidator.Evaluacion e = GeocercaValidator.evaluar(LAT_FRENTE, LON_FRENTE, 3, true, 0,
                LAT_FRENTE, LON_FRENTE, RADIO);
        assertEquals(GeocercaValidator.Resultado.UBICACION_SIMULADA, e.resultado);
    }

    @Test
    public void lecturaDeMasDe60s_seRechaza() {
        GeocercaValidator.Evaluacion e = GeocercaValidator.evaluar(LAT_FRENTE, LON_FRENTE, 3, false, 61_000,
                LAT_FRENTE, LON_FRENTE, RADIO);
        assertEquals(GeocercaValidator.Resultado.LECTURA_ANTIGUA, e.resultado);
    }
}
