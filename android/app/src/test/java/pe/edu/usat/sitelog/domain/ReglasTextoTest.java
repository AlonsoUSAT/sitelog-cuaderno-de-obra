package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Mismas reglas que valida la API (api/utils/validaciones.py). */
public class ReglasTextoTest {

    @Test
    public void nombreDePersona_letrasYSimbolosDeNombre() {
        assertTrue(ReglasTexto.nombrePersonaValido("Ing. Lucía Vargas (Residente)"));
        assertTrue(ReglasTexto.nombrePersonaValido("María-José O'Neil"));
        assertTrue(ReglasTexto.nombrePersonaValido("Ana M"));
        assertFalse(ReglasTexto.nombrePersonaValido("123"));
        assertFalse(ReglasTexto.nombrePersonaValido("Lu"));          // menos de 3 caracteres
        assertFalse(ReglasTexto.nombrePersonaValido("Ana_Torres"));  // guion bajo no
        assertFalse(ReglasTexto.nombrePersonaValido("A. (.)"));      // una sola letra
    }

    @Test
    public void contrasena_letrasYNumeros() {
        assertTrue(ReglasTexto.passwordValida("Clave2026"));
        assertFalse(ReglasTexto.passwordValida("soloLetras"));
        assertFalse(ReglasTexto.passwordValida("12345678"));
        assertFalse(ReglasTexto.passwordValida("Clave1"));       // menos de 8
        assertFalse(ReglasTexto.passwordValida(" Clave2026"));   // espacio al inicio
    }

    @Test
    public void codigoDeObra_letrasNumerosYGuiones() {
        assertTrue(ReglasTexto.codigoObraValido("OBRA-2026-GRAU-01"));
        assertTrue(ReglasTexto.codigoObraValido("obra-2026-grau-01"));   // se compara en mayúsculas
        assertFalse(ReglasTexto.codigoObraValido("AB"));
        assertFalse(ReglasTexto.codigoObraValido("OBRA 2026"));
        assertFalse(ReglasTexto.codigoObraValido("OBRA_01"));
    }

    @Test
    public void largoEntre_ignoraEspaciosAlBorde() {
        assertTrue(ReglasTexto.largoEntre("  Hola mundo  ", 10, 20));
        assertFalse(ReglasTexto.largoEntre("  Corta  ", 10, 20));
        assertFalse(ReglasTexto.largoEntre(null, 1, 5));
    }
}
