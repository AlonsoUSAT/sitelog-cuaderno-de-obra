package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import pe.edu.usat.sitelog.data.local.relation.PendienteConObra;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.domain.ClasificadorPendientes.Grupo;
import pe.edu.usat.sitelog.domain.ClasificadorPendientes.Seccion;

public class ClasificadorPendientesTest {

    private static final int RESIDENTE = 2;
    private static final int SUPERVISOR = 3;
    private static final long AHORA = 1_000_000_000L;

    private static PendienteConObra asiento(long localId, String tipo, String estado, int autor, Long limite) {
        PendienteConObra p = new PendienteConObra();
        p.asiento.setLocalId(localId);
        p.asiento.setTipo(tipo);
        p.asiento.setEstado(estado);
        p.asiento.setIdUsuario(autor);
        p.asiento.setFechaLimiteAbsolucion(limite);
        p.codigoObra = "OBRA-01";
        return p;
    }

    private final List<PendienteConObra> abiertos = Arrays.asList(
            asiento(1, "Consulta", "REGISTRADO", RESIDENTE, AHORA + 3_600_000L),   // Supervisor absuelve
            asiento(2, "Notificación", "REGISTRADO", RESIDENTE, null),             // Supervisor da conformidad
            asiento(3, "Instrucción", "REGISTRADO", SUPERVISOR, null),             // Residente da conformidad
            asiento(4, "Notificación", "OBSERVADO", RESIDENTE, null),              // Residente subsana
            asiento(5, "Consulta", "OBSERVADO", RESIDENTE, AHORA - 1L));           // plazo vencido

    private static Seccion seccionDe(List<Grupo> grupos, long localId) {
        for (Grupo g : grupos) {
            for (PendienteConObra p : g.asientos) if (p.asiento.getLocalId() == localId) return g.seccion;
        }
        return null;
    }

    @Test
    public void residente_veSubsanarConformidadYVencidos() {
        List<Grupo> g = ClasificadorPendientes.clasificar(abiertos, Rol.RESIDENTE, RESIDENTE, AHORA);
        assertEquals(Seccion.CONFORMIDAD, seccionDe(g, 3));
        assertEquals(Seccion.SUBSANAR, seccionDe(g, 4));
        assertEquals(Seccion.VENCIDOS, seccionDe(g, 5));
        assertEquals(null, seccionDe(g, 1)); // su Consulta espera al Supervisor: no es acción suya
        assertEquals(3, ClasificadorPendientes.contar(g));
    }

    @Test
    public void supervisor_veAbsolverConformidadYVencidos() {
        List<Grupo> g = ClasificadorPendientes.clasificar(abiertos, Rol.SUPERVISOR, SUPERVISOR, AHORA);
        assertEquals(Seccion.ABSOLVER, seccionDe(g, 1));
        assertEquals(Seccion.CONFORMIDAD, seccionDe(g, 2));
        assertEquals(null, seccionDe(g, 4)); // OBSERVADO sin subsanación: espera al Residente
        assertEquals(Seccion.VENCIDOS, seccionDe(g, 5));
        assertEquals(null, seccionDe(g, 3)); // su Instrucción espera al Residente
    }

    @Test
    public void vencidosVanPrimero_yNoSeRepiten() {
        List<Grupo> g = ClasificadorPendientes.clasificar(abiertos, Rol.SUPERVISOR, SUPERVISOR, AHORA);
        assertEquals(Seccion.VENCIDOS, g.get(0).seccion);
        assertEquals(3, ClasificadorPendientes.contar(g)); // 1 vencido + 1 por absolver + 1 conformidad
    }

    @Test
    public void sinRolOListaVacia_noHayPendientes() {
        assertTrue(ClasificadorPendientes.clasificar(abiertos, null, RESIDENTE, AHORA).isEmpty());
        assertTrue(ClasificadorPendientes.clasificar(null, Rol.RESIDENTE, RESIDENTE, AHORA).isEmpty());
    }

    @Test
    public void observadoYaSubsanado_dejaDeEstarPorSubsanar() {
        PendienteConObra observado = asiento(10, "Notificación", "OBSERVADO", RESIDENTE, null);
        observado.asiento.setIdServidor(100);
        PendienteConObra subsanacion = asiento(11, "Notificación", "REGISTRADO", RESIDENTE, null);
        subsanacion.asiento.setIdServidor(101);
        subsanacion.asiento.setIdAsientoReferencia(100);
        List<Grupo> g = ClasificadorPendientes.clasificar(Arrays.asList(observado, subsanacion),
                Rol.RESIDENTE, RESIDENTE, AHORA);
        assertEquals(null, seccionDe(g, 10));   // ya subsanado: espera al Supervisor
        assertEquals(0, ClasificadorPendientes.contar(g));
        // y para el Supervisor sigue pendiente de absolver
        assertEquals(Seccion.ABSOLVER, seccionDe(ClasificadorPendientes.clasificar(
                Arrays.asList(observado, subsanacion), Rol.SUPERVISOR, SUPERVISOR, AHORA), 10));
    }

    @Test
    public void observadoSinSubsanacion_noFiguraPorAbsolverParaElSupervisor() {
        PendienteConObra observado = asiento(20, "Consulta", "OBSERVADO", RESIDENTE, AHORA + 3_600_000L);
        observado.asiento.setIdServidor(200);
        List<Grupo> g = ClasificadorPendientes.clasificar(Arrays.asList(observado), Rol.SUPERVISOR, SUPERVISOR, AHORA);
        assertEquals(null, seccionDe(g, 20));          // espera la subsanación del Residente
        observado.tieneSubsanacion = true;             // su subsanación ya existe (aunque esté cerrada)
        g = ClasificadorPendientes.clasificar(Arrays.asList(observado), Rol.SUPERVISOR, SUPERVISOR, AHORA);
        assertEquals(Seccion.ABSOLVER, seccionDe(g, 20));
    }
}
