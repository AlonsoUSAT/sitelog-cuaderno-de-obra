package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** ¿Hay que preguntar antes de salir de un formulario? (Nueva obra, Nuevo/Editar usuario). */
public class CamposFormularioTest {

    @Test
    public void formularioNuevoSinTocar_noTieneCambios() {
        assertFalse(CamposFormulario.cambiaron(new String[]{"", "", "7"}, new String[]{"", "", "7"}));
    }

    @Test
    public void soloEspacios_noCuentanComoCambio() {
        assertFalse(CamposFormulario.cambiaron(new String[]{"", null}, new String[]{"   ", ""}));
    }

    @Test
    public void algoEscrito_tieneCambios() {
        assertTrue(CamposFormulario.cambiaron(new String[]{"", ""}, new String[]{"OBRA-01", ""}));
    }

    @Test
    public void edicionSinCambiarDatos_noTieneCambios_yAlCambiarUno_si() {
        String[] actuales = {"Lucía", "lucia@sitelog.pe", "CIP-123456", "", "Residente"};
        assertFalse(CamposFormulario.cambiaron(actuales.clone(), actuales));
        String[] otroRol = {"Lucía", "lucia@sitelog.pe", "CIP-123456", "", "Supervisor"};
        assertTrue(CamposFormulario.cambiaron(actuales, otroRol));
    }
}
