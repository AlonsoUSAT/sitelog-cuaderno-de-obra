package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.model.TipoAsiento;

/** Tabla de transiciones de la sección 5.2 tal como la refleja la app. */
public class ReglasAsientoTest {

    private static List<AccionAsiento> acciones(Rol rol, EstadoAsiento estado, TipoAsiento tipo, boolean autor) {
        return ReglasAsiento.accionesDisponibles(rol, estado, tipo, autor);
    }

    @Test
    public void supervisor_consultaRegistrada_puedeObservarYAbsolver() {
        assertEquals(Arrays.asList(AccionAsiento.OBSERVAR, AccionAsiento.ABSOLVER),
                acciones(Rol.SUPERVISOR, EstadoAsiento.REGISTRADO, TipoAsiento.CONSULTA, false));
    }

    @Test
    public void supervisor_notificacionRegistrada_puedeObservarODarConformidad() {
        assertEquals(Arrays.asList(AccionAsiento.OBSERVAR, AccionAsiento.CONFORMIDAD),
                acciones(Rol.SUPERVISOR, EstadoAsiento.REGISTRADO, TipoAsiento.NOTIFICACION, false));
    }

    @Test
    public void supervisor_observado_soloAbsolver() {
        assertEquals(Collections.singletonList(AccionAsiento.ABSOLVER),
                acciones(Rol.SUPERVISOR, EstadoAsiento.OBSERVADO, TipoAsiento.NOTIFICACION, false));
    }

    @Test
    public void supervisor_noObservaSusPropiasInstrucciones() {
        assertTrue(acciones(Rol.SUPERVISOR, EstadoAsiento.REGISTRADO, TipoAsiento.INSTRUCCION, true).isEmpty());
    }

    @Test
    public void residente_daConformidadALaInstruccion() {
        assertEquals(Arrays.asList(AccionAsiento.REPORTAR_INCIDENCIA, AccionAsiento.CONFORMIDAD),
                acciones(Rol.RESIDENTE, EstadoAsiento.REGISTRADO, TipoAsiento.INSTRUCCION, false));
    }

    @Test
    public void residente_subsanaSoloSusAsientosObservados() {
        assertEquals(Arrays.asList(AccionAsiento.REPORTAR_INCIDENCIA, AccionAsiento.SUBSANAR),
                acciones(Rol.RESIDENTE, EstadoAsiento.OBSERVADO, TipoAsiento.CONSULTA, true));
        assertFalse(acciones(Rol.RESIDENTE, EstadoAsiento.OBSERVADO, TipoAsiento.CONSULTA, false)
                .contains(AccionAsiento.SUBSANAR));
    }

    @Test
    public void incidencias_soloResidente_yNuncaSobreCerrado() {
        assertTrue(acciones(Rol.RESIDENTE, EstadoAsiento.REGISTRADO, TipoAsiento.CONSULTA, true)
                .contains(AccionAsiento.REPORTAR_INCIDENCIA));
        assertFalse(acciones(Rol.SUPERVISOR, EstadoAsiento.REGISTRADO, TipoAsiento.CONSULTA, false)
                .contains(AccionAsiento.REPORTAR_INCIDENCIA));
        assertFalse(acciones(Rol.RESIDENTE, EstadoAsiento.CERRADO, TipoAsiento.CONSULTA, true)
                .contains(AccionAsiento.REPORTAR_INCIDENCIA));
    }

    @Test
    public void cerrado_esFinal_paraTodos() {
        for (Rol rol : Rol.values()) {
            for (TipoAsiento tipo : TipoAsiento.values()) {
                assertTrue(acciones(rol, EstadoAsiento.CERRADO, tipo, true).isEmpty());
            }
        }
    }

    @Test
    public void administrador_noRedactaNiTransiciona() {
        assertFalse(ReglasAsiento.puedeRedactar(Rol.ADMINISTRADOR));
        assertTrue(acciones(Rol.ADMINISTRADOR, EstadoAsiento.REGISTRADO, TipoAsiento.CONSULTA, false).isEmpty());
    }

    @Test
    public void tiposPorRol() {
        assertEquals(Arrays.asList(TipoAsiento.CONSULTA, TipoAsiento.NOTIFICACION, TipoAsiento.SOLICITUD_MODIFICACION),
                ReglasAsiento.tiposPermitidos(Rol.RESIDENTE));
        assertEquals(Collections.singletonList(TipoAsiento.INSTRUCCION), ReglasAsiento.tiposPermitidos(Rol.SUPERVISOR));
    }

    @Test
    public void plazoVencido_esIndicador_noEstado() {
        long ahora = 1_000_000L;
        assertTrue(ReglasAsiento.plazoVencido(EstadoAsiento.REGISTRADO, ahora - 1, ahora));
        assertTrue(ReglasAsiento.plazoVencido(EstadoAsiento.OBSERVADO, ahora - 1, ahora));
        assertFalse(ReglasAsiento.plazoVencido(EstadoAsiento.CERRADO, ahora - 1, ahora));
        assertFalse(ReglasAsiento.plazoVencido(EstadoAsiento.REGISTRADO, ahora + 1, ahora));
        assertFalse(ReglasAsiento.plazoVencido(EstadoAsiento.REGISTRADO, null, ahora));
    }

    @Test
    public void tieneSubsanacion_soloConUnAsientoRegistradoOCerradoQueLoReferencie() {
        org.junit.Assert.assertFalse(ReglasAsiento.tieneSubsanacion(null));
        org.junit.Assert.assertFalse(ReglasAsiento.tieneSubsanacion(java.util.Arrays.asList("BORRADOR")));
        org.junit.Assert.assertTrue(ReglasAsiento.tieneSubsanacion(java.util.Arrays.asList("BORRADOR", "REGISTRADO")));
        org.junit.Assert.assertTrue(ReglasAsiento.tieneSubsanacion(java.util.Arrays.asList("CERRADO")));
    }
}
