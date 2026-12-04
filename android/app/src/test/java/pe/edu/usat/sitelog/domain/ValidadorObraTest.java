package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;

/** Validación local de «Nueva obra» / «Agregar frente» y la regla de una obra por persona. */
public class ValidadorObraTest {

    @Test
    public void obraValida_sinErrores() {
        assertTrue(ValidadorObra.validarObra("OBRA-2026-LAM-03", "Obra nueva", "7", "-6.78", "-79,85").isEmpty());
    }

    @Test
    public void obraIncompleta_marcaCadaCampo() {
        Map<ValidadorObra.Campo, Integer> e = ValidadorObra.validarObra(" ", "", "0", "100", "abc");
        assertEquals(Integer.valueOf(R.string.obra_error_codigo), e.get(ValidadorObra.Campo.CODIGO));
        assertEquals(Integer.valueOf(R.string.obra_error_nombre), e.get(ValidadorObra.Campo.NOMBRE));
        assertEquals(Integer.valueOf(R.string.obra_error_plazo), e.get(ValidadorObra.Campo.PLAZO));
        assertEquals(Integer.valueOf(R.string.obra_error_latitud), e.get(ValidadorObra.Campo.LATITUD));
        assertEquals(Integer.valueOf(R.string.obra_error_longitud), e.get(ValidadorObra.Campo.LONGITUD));
    }

    @Test
    public void plazoDebeSerEnteroEntre1y60() {
        assertTrue(ValidadorObra.validarObra("OBRA-2026-X1", "Obra de prueba", "60", "0", "0").isEmpty());
        assertTrue(ValidadorObra.validarObra("OBRA-2026-X1", "Obra de prueba", "61", "0", "0").containsKey(ValidadorObra.Campo.PLAZO));
        assertTrue(ValidadorObra.validarObra("OBRA-2026-X1", "Obra de prueba", "2.5", "0", "0").containsKey(ValidadorObra.Campo.PLAZO));
    }

    @Test
    public void frente_radioEntre10y500() {
        assertTrue(ValidadorObra.validarFrente("Frente 1", "50", "-6.7", "-79.8").isEmpty());
        assertTrue(ValidadorObra.validarFrente("Frente 1", "5", "-6.7", "-79.8").containsKey(ValidadorObra.Campo.RADIO));
        assertTrue(ValidadorObra.validarFrente("Frente 1", "501", "-6.7", "-79.8").containsKey(ValidadorObra.Campo.RADIO));
        assertTrue(ValidadorObra.validarFrente("", "50", "-6.7", "-79.8").containsKey(ValidadorObra.Campo.NOMBRE));
    }

    @Test
    public void usuarioOcupado_soloSiEstaEnOtraObra() {
        UsuarioResponse u = new UsuarioResponse();
        u.nombre = "Ing. Alonso";
        assertFalse(u.ocupadoEnOtraObra(1));           // libre
        u.idObraActual = 1;
        u.obraActual = "OBRA-1";
        assertFalse(u.ocupadoEnOtraObra(1));           // ya es de esta obra: puede seguir
        assertTrue(u.ocupadoEnOtraObra(2));            // está en otra obra
        assertTrue(u.ocupadoEnOtraObra(0));            // obra nueva
        assertTrue(u.toString().endsWith("(en OBRA-1)"));
    }
}
