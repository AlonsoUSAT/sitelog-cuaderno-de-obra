package pe.edu.usat.sitelog.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Regla de cifras del sistema tipográfico (formato es-PE). */
public class FormatoNumeroTest {

    @Test
    public void bajoDiezMil_seMuestraCompleto() {
        assertEquals("0", FormatoNumero.compacto(0));
        assertEquals("17", FormatoNumero.compacto(17));
        assertEquals("1,250", FormatoNumero.compacto(1250));
        assertEquals("9,999", FormatoNumero.compacto(9999));
    }

    @Test
    public void desdeDiezMil_seAbreviaConUnDecimalComoMaximo() {
        assertEquals("10 mil", FormatoNumero.compacto(10_000));
        assertEquals("12.5 mil", FormatoNumero.compacto(12_550));
        assertEquals("3.4 M", FormatoNumero.compacto(3_480_000));
        assertEquals("2 M", FormatoNumero.compacto(2_000_000));
    }

    @Test
    public void abreviarNuncaExageraLaCifra() {
        assertEquals("999.9 mil", FormatoNumero.compacto(999_999));
        assertEquals("1.9 M", FormatoNumero.compacto(1_999_999));
    }

    @Test
    public void completoParaLectoresDePantalla() {
        assertEquals("12,550", FormatoNumero.completo(12_550));
        assertEquals("-1,250", FormatoNumero.completo(-1250));
    }
}
