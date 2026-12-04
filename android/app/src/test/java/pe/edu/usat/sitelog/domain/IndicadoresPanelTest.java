package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.KpisResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.util.FechaUtils;

/** Indicadores del Panel que se cuentan en la app con APIs existentes (sin cambiar la API). */
public class IndicadoresPanelTest {

    private static final TimeZone LIMA = TimeZone.getTimeZone("America/Lima");
    /** 17/11/2026 12:00 hora de Lima. */
    private static final long AHORA = FechaUtils.isoAEpoch("2026-11-17T17:00:00Z");

    private static AsientoResponse asiento(String estado, String registro, String formalizacion) {
        AsientoResponse a = new AsientoResponse();
        a.estado = estado;
        a.fechaRegistro = registro;
        a.fechaFormalizacion = formalizacion;
        return a;
    }

    private static UsuarioResponse usuario(Boolean activo, Integer idObraActual) {
        UsuarioResponse u = new UsuarioResponse();
        u.activo = activo;
        u.idObraActual = idObraActual;
        return u;
    }

    // ---------------------------------------------------------------- Supervisor: cerrados este mes

    @Test
    public void cerradosEsteMes_cuentaSoloLosCerradosDelMesActual() {
        List<AsientoResponse> asientos = Arrays.asList(
                asiento("CERRADO", "2026-11-02T10:00:00", "2026-11-10T15:00:00"),   // sí
                asiento("CERRADO", "2026-10-20T10:00:00", "2026-10-28T15:00:00"),   // mes anterior
                asiento("REGISTRADO", "2026-11-12T10:00:00", null),                 // no está cerrado
                asiento("OBSERVADO", "2026-11-05T10:00:00", "2026-11-06T10:00:00")); // no está cerrado
        assertEquals(1, IndicadoresPanel.cerradosEnElMes(asientos, AHORA, LIMA));
    }

    @Test
    public void cerradosEsteMes_usaLaHoraLocalEnElCambioDeMes() {
        // 01/11 03:00 UTC = 31/10 22:00 en Lima: pertenece a octubre, no a noviembre.
        List<AsientoResponse> asientos = Collections.singletonList(
                asiento("CERRADO", "2026-10-30T10:00:00", "2026-11-01T03:00:00Z"));
        assertEquals(0, IndicadoresPanel.cerradosEnElMes(asientos, AHORA, LIMA));
    }

    @Test
    public void cerradosEsteMes_listaVaciaONula_esCero() {
        assertEquals(0, IndicadoresPanel.cerradosEnElMes(Collections.emptyList(), AHORA, LIMA));
        assertEquals(0, IndicadoresPanel.cerradosEnElMes(null, AHORA, LIMA));
    }

    // ---------------------------------------------------------------- Supervisor: actividad de la semana

    @Test
    public void actividadDeLaSemana_cuentaLosRegistradosEnLosUltimos7Dias() {
        List<AsientoResponse> asientos = Arrays.asList(
                asiento("REGISTRADO", "2026-11-16T10:00:00", null),   // ayer
                asiento("CERRADO", "2026-11-11T10:00:00", "2026-11-12T10:00:00"), // hace 6 días
                asiento("REGISTRADO", "2026-11-09T10:00:00", null),   // hace 8 días
                asiento("REGISTRADO", null, null));                    // sin fecha: no cuenta
        assertEquals(2, IndicadoresPanel.registradosUltimos7Dias(asientos, AHORA));
    }

    // ---------------------------------------------------------------- Administrador: personal libre

    @Test
    public void libres_soloCuentasActivasSinObra() {
        List<UsuarioResponse> usuarios = Arrays.asList(
                usuario(true, null),    // libre
                usuario(null, null),    // activo por defecto y libre
                usuario(true, 3),       // a cargo de una obra
                usuario(false, null));  // desactivado: no se puede asignar
        assertEquals(2, IndicadoresPanel.libres(usuarios));
    }

    @Test
    public void libres_listaNula_esCero() {
        assertEquals(0, IndicadoresPanel.libres(null));
    }

    // ---------------------------------------------------------------- Administrador: obras activas

    @Test
    public void obrasActivas_sonTodasMenosLasConcluidas() {
        KpisResponse k = new KpisResponse();
        k.totalObras = 5;
        k.obrasConcluidas = 2;
        assertEquals(3, k.obrasActivas());
    }
}
