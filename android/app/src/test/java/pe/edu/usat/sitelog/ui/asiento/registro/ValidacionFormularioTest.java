package pe.edu.usat.sitelog.ui.asiento.registro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import pe.edu.usat.sitelog.R;

public class ValidacionFormularioTest {

    /** Regresión: con un título válido el ternario anidado desempaquetaba null y la app se cerraba. */
    @Test
    public void formularioCompleto_noTieneErrores_niLanzaExcepcion() {
        RegistroAsientoViewModel.ErroresFormulario e =
                RegistroAsientoViewModel.validar(true, true, "Título válido", "Descripción", true);
        assertFalse(e.hayErrores());
        assertNull(e.titulo);
    }

    @Test
    public void tituloVacio_yDescripcionVaciaAlConfirmar() {
        RegistroAsientoViewModel.ErroresFormulario e =
                RegistroAsientoViewModel.validar(true, true, "", "", true);
        assertEquals(Integer.valueOf(R.string.registro_error_titulo), e.titulo);
        assertEquals(Integer.valueOf(R.string.registro_error_descripcion), e.descripcion);
    }

    @Test
    public void tituloDeMasDe150Caracteres() {
        String largo = new String(new char[151]).replace('\0', 'x');
        RegistroAsientoViewModel.ErroresFormulario e =
                RegistroAsientoViewModel.validar(true, true, largo, "d", true);
        assertEquals(Integer.valueOf(R.string.registro_error_titulo_largo), e.titulo);
    }

    @Test
    public void borrador_noExigeDescripcion_peroSiTipoYFrente() {
        RegistroAsientoViewModel.ErroresFormulario e =
                RegistroAsientoViewModel.validar(false, false, "Título", "", false);
        assertNull(e.descripcion);
        assertEquals(Integer.valueOf(R.string.registro_error_tipo), e.tipo);
        assertEquals(Integer.valueOf(R.string.registro_error_frente), e.frente);
        assertTrue(e.hayErrores());
    }
}
