package pe.edu.usat.sitelog.ui.obras;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import pe.edu.usat.sitelog.data.model.EstadoObra;
import pe.edu.usat.sitelog.data.model.ObraEntity;

/** Filtros de la lista de obras (Flujo 3): estado de la obra e indicador de plazo vencido. */
public class FiltroObrasTest {

    private static ObraEntity obra(String estado, int plazosVencidos) {
        ObraEntity o = new ObraEntity();
        o.setEstado(estado);
        o.setPlazosVencidos(plazosVencidos);
        return o;
    }

    @Test
    public void sinFiltro_noEstaActivoYAceptaTodo() {
        assertFalse(FiltroObras.NINGUNO.activo());
        assertTrue(FiltroObras.NINGUNO.coincide(obra("Concluida", 0)));
    }

    @Test
    public void porEstado_soloAceptaEseEstado() {
        FiltroObras f = new FiltroObras(EstadoObra.CON_OBSERVACIONES, false);
        assertTrue(f.coincide(obra("Con observaciones", 0)));
        assertFalse(f.coincide(obra("En ejecución", 3)));
    }

    @Test
    public void plazoVencido_soloObrasConAlgunVencido() {
        FiltroObras f = new FiltroObras(null, true);
        assertTrue(f.coincide(obra("En ejecución", 1)));
        assertFalse(f.coincide(obra("En ejecución", 0)));
    }

    @Test
    public void estadoYPlazo_debenCumplirseAmbos() {
        FiltroObras f = new FiltroObras(EstadoObra.EN_EJECUCION, true);
        assertTrue(f.coincide(obra("En ejecución", 2)));
        assertFalse(f.coincide(obra("Con observaciones", 2)));
        assertFalse(f.coincide(obra("En ejecución", 0)));
    }
}
