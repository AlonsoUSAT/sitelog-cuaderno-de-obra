package pe.edu.usat.sitelog.ui.mapa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.domain.ComoLlegar;
import pe.edu.usat.sitelog.adapter.FrenteAdapter;

/** Módulo 7: capas del mapa, «Cómo llegar» y formato de distancia. */
public class MapaTest {

    private static final long AHORA = 1_000_000_000L;

    private static AsientoEntity asiento(String estado, Long limite, boolean conUbicacion) {
        AsientoEntity a = new AsientoEntity();
        a.setEstado(estado);
        a.setFechaLimiteAbsolucion(limite);
        if (conUbicacion) {
            a.setLatRegistro(-6.7886);
            a.setLonRegistro(-79.8506);
        }
        return a;
    }

    @Test
    public void todasLasCapas_muestranAsientosConUbicacion() {
        CapasMapa c = CapasMapa.todas();
        assertTrue(c.incluye(asiento("REGISTRADO", null, true), AHORA));
        assertTrue(c.incluye(asiento("OBSERVADO", null, true), AHORA));
        assertTrue(c.incluye(asiento("CERRADO", null, true), AHORA));
    }

    @Test
    public void sinUbicacion_oBorrador_noSeDibujan() {
        CapasMapa c = CapasMapa.todas();
        assertFalse(c.incluye(asiento("REGISTRADO", null, false), AHORA));
        assertFalse(c.incluye(asiento("BORRADOR", null, true), AHORA));
    }

    @Test
    public void filtroPorEstado() {
        CapasMapa sinCerrados = CapasMapa.todas().conCerrados(false);
        assertFalse(sinCerrados.incluye(asiento("CERRADO", null, true), AHORA));
        assertTrue(sinCerrados.incluye(asiento("REGISTRADO", null, true), AHORA));
    }

    @Test
    public void soloPlazoVencido_esIndicadorNoEstado() {
        CapasMapa vencidos = CapasMapa.todas().conSoloPlazoVencido(true);
        assertTrue(vencidos.incluye(asiento("REGISTRADO", AHORA - 1, true), AHORA));
        assertTrue(vencidos.incluye(asiento("OBSERVADO", AHORA - 1, true), AHORA));
        assertFalse(vencidos.incluye(asiento("REGISTRADO", AHORA + 1, true), AHORA));
        // Un CERRADO nunca tiene plazo vencido aunque su fecha límite haya pasado.
        assertFalse(vencidos.incluye(asiento("CERRADO", AHORA - 1, true), AHORA));
    }

    @Test
    public void comoLlegar_urlUniversalDeGoogleMaps() {
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=-6.788560,-79.850618&travelmode=walking",
                ComoLlegar.url(-6.78856, -79.850618, ComoLlegar.Modo.A_PIE));
        assertTrue(ComoLlegar.url(0, 0, ComoLlegar.Modo.EN_AUTO).endsWith("travelmode=driving"));
    }

    @Test
    public void distancia_enMetrosOKilometros() {
        assertEquals("18 m", FrenteAdapter.distancia(18.4));
        assertEquals("999 m", FrenteAdapter.distancia(999));
        assertEquals("1.8 km", FrenteAdapter.distancia(1800));
    }
}
