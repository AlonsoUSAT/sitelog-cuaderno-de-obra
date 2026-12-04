package pe.edu.usat.sitelog.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class FechaUtilsTest {

    /** 2026-11-05T15:30:00Z en epoch ms. */
    private static final long REFERENCIA = 1_793_892_600_000L;

    @Test
    public void isoSinZona_seInterpretaComoUtc() {
        assertEquals(Long.valueOf(REFERENCIA), FechaUtils.isoAEpoch("2026-11-05T15:30:00"));
    }

    @Test
    public void isoConMicrosegundos_ignoraLaFraccion() {
        assertEquals(Long.valueOf(REFERENCIA), FechaUtils.isoAEpoch("2026-11-05T15:30:00.123456"));
    }

    @Test
    public void isoConZ_yConOffset() {
        assertEquals(Long.valueOf(REFERENCIA), FechaUtils.isoAEpoch("2026-11-05T15:30:00Z"));
        assertEquals(Long.valueOf(REFERENCIA), FechaUtils.isoAEpoch("2026-11-05T10:30:00-05:00"));
    }

    @Test
    public void valoresVaciosOInvalidos_devuelvenNull() {
        assertNull(FechaUtils.isoAEpoch(null));
        assertNull(FechaUtils.isoAEpoch(""));
        assertNull(FechaUtils.isoAEpoch("no-es-fecha"));
    }

    @Test
    public void epochAIso_formatoQueAceptaElServidor() {
        assertEquals("2026-11-05T15:30:00Z", FechaUtils.epochAIso(REFERENCIA));
    }
}
