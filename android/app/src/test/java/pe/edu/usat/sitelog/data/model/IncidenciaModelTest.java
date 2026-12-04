package pe.edu.usat.sitelog.data.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

import pe.edu.usat.sitelog.data.mapper.IncidenciaMapper;
import pe.edu.usat.sitelog.data.remote.dto.response.EvidenciaResponse;

public class IncidenciaModelTest {

    @Test
    public void cicloDeLaIncidencia_esLineal() {
        assertEquals(EstadoIncidencia.EN_ATENCION, EstadoIncidencia.ABIERTA.siguiente());
        assertEquals(EstadoIncidencia.RESUELTA, EstadoIncidencia.EN_ATENCION.siguiente());
        assertNull(EstadoIncidencia.RESUELTA.siguiente());
    }

    @Test
    public void catalogo_coincideConElBackend() {
        assertEquals(TipoIncidencia.VICIO_OCULTO, TipoIncidencia.desdeApi("Vicio oculto"));
        assertEquals(TipoIncidencia.INTERFERENCIA_TERCEROS, TipoIncidencia.desdeApi("interferencia de terceros"));
        assertNull(TipoIncidencia.desdeApi("Terremoto"));
        assertEquals(EstadoIncidencia.EN_ATENCION, EstadoIncidencia.desdeApi("EN_ATENCION"));
    }

    @Test
    public void evidencias_seLeenDelJsonCacheado() {
        List<EvidenciaResponse> lista = IncidenciaMapper.evidencias(
                "[{\"id\":7,\"hash_sha256\":\"abc123\",\"tipo_mime\":\"image/jpeg\",\"tamano_bytes\":2048}]");
        assertEquals(1, lista.size());
        assertEquals(7, lista.get(0).id);
        assertEquals("abc123", lista.get(0).hashSha256);
        assertTrue(IncidenciaMapper.evidencias(null).isEmpty());
        assertTrue(IncidenciaMapper.evidencias("no es json").isEmpty());
    }
}
