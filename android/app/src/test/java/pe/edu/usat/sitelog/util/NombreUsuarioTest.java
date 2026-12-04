package pe.edu.usat.sitelog.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** El subtítulo de la barra no repite el rol: «Ing. Carlos Mendoza · Administrador Contractual». */
public class NombreUsuarioTest {

    @Test
    public void quitaElRolEntreParentesisAlFinal() {
        assertEquals("Ing. Carlos Mendoza", NombreUsuario.sinRolAlFinal("Ing. Carlos Mendoza (Administrador)"));
        assertEquals("Ing. Diana Salazar", NombreUsuario.sinRolAlFinal("Ing. Diana Salazar (Supervisora)"));
    }

    @Test
    public void nombreSinParentesis_quedaIgual() {
        assertEquals("Ing. Luis Vera", NombreUsuario.sinRolAlFinal("  Ing. Luis Vera "));
    }

    @Test
    public void parentesisEnMedio_noSeToca() {
        assertEquals("Ana (Coordinadora) Ríos", NombreUsuario.sinRolAlFinal("Ana (Coordinadora) Ríos"));
    }

    @Test
    public void soloParentesis_oNulo_noDejaElNombreVacioPorError() {
        assertEquals("(Admin)", NombreUsuario.sinRolAlFinal("(Admin)"));
        assertEquals("", NombreUsuario.sinRolAlFinal(null));
    }
}
