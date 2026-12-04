package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;

import pe.edu.usat.sitelog.R;

/** Validación local de los formularios «Nuevo usuario» y «Editar usuario». */
public class ValidadorUsuarioTest {

    @Test
    public void datosCompletos_sinErrores() {
        assertTrue(ValidadorUsuario.validar("Ing. Ana", "ana@sitelog.pe", "Residente", "clave1234").isEmpty());
    }

    @Test
    public void camposVaciosOInvalidos_seMarcanUnoPorUno() {
        Map<ValidadorUsuario.Campo, Integer> e = ValidadorUsuario.validar(" ", "sin-arroba", "", "corta");
        assertEquals(Integer.valueOf(R.string.usuario_error_nombre), e.get(ValidadorUsuario.Campo.NOMBRE));
        assertEquals(Integer.valueOf(R.string.usuario_error_correo), e.get(ValidadorUsuario.Campo.CORREO));
        assertEquals(Integer.valueOf(R.string.usuario_error_rol), e.get(ValidadorUsuario.Campo.ROL));
        assertEquals(Integer.valueOf(R.string.usuario_error_password), e.get(ValidadorUsuario.Campo.PASSWORD));
    }

    @Test
    public void contrasenaConEspaciosAlBordeNoSeAcepta() {
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", " clave1234 ")
                .containsKey(ValidadorUsuario.Campo.PASSWORD));
    }

    @Test
    public void colegiatura_opcionalODe6a10CaracteresEnMayusculas() {
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", "", "clave1234", true).isEmpty());
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", "CIP-245890", "clave1234", true).isEmpty());
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", "245890", "clave1234", true).isEmpty());
        // se escribe en minúsculas: se valida (y se guarda) en mayúsculas
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", "cip-245890", "clave1234", true).isEmpty());
        assertEquals("CIP-245890", ValidadorUsuario.normalizarColegiatura(" cip-245890 "));
        for (String mala : new String[]{"CIP-1", "CIP-12345678", "CIP 2458", "CIP_245890"}) {
            assertEquals(mala, Integer.valueOf(R.string.usuario_error_colegiatura),
                    ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", mala, "clave1234", true)
                            .get(ValidadorUsuario.Campo.COLEGIATURA));
        }
    }

    @Test
    public void alEditar_contrasenaVaciaSignificaNoCambiarla() {
        assertTrue(ValidadorUsuario.validar("Ing. Ana", "ana@sitelog.pe", "Residente", "", false).isEmpty());
        assertTrue(ValidadorUsuario.validar("Ing. Ana", "ana@sitelog.pe", "Residente", null, false).isEmpty());
    }

    @Test
    public void alEditar_unaContrasenaNuevaSigueLasMismasReglas() {
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", "corta", false)
                .containsKey(ValidadorUsuario.Campo.PASSWORD));
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", "nuevaclave9", false).isEmpty());
        // al crear, la contraseña vacía sí es un error
        assertTrue(ValidadorUsuario.validar("Ing. Ana Torres", "a@b.pe", "Residente", "").containsKey(ValidadorUsuario.Campo.PASSWORD));
    }
}
