package pe.edu.usat.sitelog.sync;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Qué resultados de la cola provocan reintento con backoff en WorkManager (Módulo 6). */
public class ResultadoColaTest {

    private static ResultadoCola r(ResultadoCola.Estado e) {
        return new ResultadoCola(e, 0, 0, 1);
    }

    @Test
    public void erroresTemporales_seReintentan() {
        assertTrue(r(ResultadoCola.Estado.SIN_CONEXION).debeReintentar());
        assertTrue(r(ResultadoCola.Estado.ERROR_SERVIDOR).debeReintentar());
    }

    @Test
    public void colaCompleta_sesionExpirada_oVacia_noSeReintentan() {
        assertFalse(r(ResultadoCola.Estado.COMPLETADA).debeReintentar());
        assertFalse(r(ResultadoCola.Estado.SESION_EXPIRADA).debeReintentar());
        assertFalse(r(ResultadoCola.Estado.SIN_PENDIENTES).debeReintentar());
    }

    @Test
    public void colaVacia_noCuentaComoIntento() {
        assertFalse(r(ResultadoCola.Estado.SIN_PENDIENTES).huboIntento());
        assertTrue(r(ResultadoCola.Estado.SIN_CONEXION).huboIntento());
    }
}
