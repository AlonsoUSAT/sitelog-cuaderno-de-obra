package pe.edu.usat.sitelog.data.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ModelEnumsTest {

    @Test
    public void estadosOficiales_coincidenConLaApi() {
        assertEquals(EstadoAsiento.REGISTRADO, EstadoAsiento.desdeApi("REGISTRADO"));
        assertEquals(EstadoAsiento.OBSERVADO, EstadoAsiento.desdeApi("observado"));
        assertEquals(EstadoAsiento.CERRADO, EstadoAsiento.desdeApi("CERRADO"));
        // Términos de la versión 1 eliminados (Anexo A)
        assertNull(EstadoAsiento.desdeApi("EMITIDO"));
        assertNull(EstadoAsiento.desdeApi("ABSUELTO"));
    }

    @Test
    public void soloBorradorEsEditable() {
        assertTrue(EstadoAsiento.BORRADOR.esEditable());
        assertFalse(EstadoAsiento.REGISTRADO.esEditable());
        assertFalse(EstadoAsiento.CERRADO.esEditable());
    }

    @Test
    public void rolesDelBackend_seReconocen() {
        assertEquals(Rol.RESIDENTE, Rol.desdeApi("Residente"));
        assertEquals(Rol.SUPERVISOR, Rol.desdeApi("Supervisor"));
        assertEquals(Rol.ADMINISTRADOR, Rol.desdeApi("Administrador"));
        assertNull(Rol.desdeApi("Invitado"));
    }

    @Test
    public void tiposDeAsiento_respetanElRolAutor() {
        assertTrue(TipoAsiento.CONSULTA.puedeSerCreadoPor(Rol.RESIDENTE));
        assertFalse(TipoAsiento.CONSULTA.puedeSerCreadoPor(Rol.SUPERVISOR));
        assertTrue(TipoAsiento.INSTRUCCION.puedeSerCreadoPor(Rol.SUPERVISOR));
        assertFalse(TipoAsiento.INSTRUCCION.puedeSerCreadoPor(Rol.ADMINISTRADOR));
        assertEquals(TipoAsiento.SOLICITUD_MODIFICACION, TipoAsiento.desdeApi("Solicitud de modificación"));
    }
}
