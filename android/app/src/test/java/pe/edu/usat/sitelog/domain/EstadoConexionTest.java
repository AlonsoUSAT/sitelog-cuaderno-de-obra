package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Cuándo la app considera que llega al servidor (aviso de «sin conexión con el servidor»). */
public class EstadoConexionTest {

    @Test
    public void alIniciar_seAsumeDisponible() {
        assertTrue(new EstadoConexion().disponible());
    }

    @Test
    public void conRedPeroServidorApagado_noEstaDisponible() {
        EstadoConexion e = new EstadoConexion();
        assertFalse(e.noRespondio());           // el latido o una petición no llegó a la API
        assertTrue(e.respondio());              // la API volvió a contestar
    }

    @Test
    public void alPerderLaRed_noEstaDisponibleAunqueElServidorRespondiera() {
        EstadoConexion e = new EstadoConexion();
        assertFalse(e.cambioDeRed(false));
    }

    @Test
    public void alVolverLaRed_esperaQueElServidorResponda() {
        EstadoConexion e = new EstadoConexion();
        e.cambioDeRed(false);
        assertFalse(e.cambioDeRed(true));       // hay red, pero falta confirmar la API
        assertTrue(e.respondio());
    }

    @Test
    public void unErrorHttpDelServidorCuentaComoConectado() {
        EstadoConexion e = new EstadoConexion();
        e.noRespondio();
        assertTrue(e.respondio());              // 4xx/5xx: el servidor está encendido y contestó
    }

    @Test
    public void sinConexion_compruebaMasSeguidoParaQuitarElAvisoApenasVuelva() {
        EstadoConexion e = new EstadoConexion();
        assertEquals(EstadoConexion.LATIDO_CONECTADO, e.segundosHastaSiguienteLatido());
        e.noRespondio();
        assertEquals(EstadoConexion.LATIDO_SIN_CONEXION, e.segundosHastaSiguienteLatido());
        e.respondio();
        assertEquals(EstadoConexion.LATIDO_CONECTADO, e.segundosHastaSiguienteLatido());
    }
}
