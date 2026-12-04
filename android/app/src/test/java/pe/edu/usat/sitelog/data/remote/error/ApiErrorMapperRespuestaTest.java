package pe.edu.usat.sitelog.data.remote.error;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import okhttp3.MediaType;
import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Lectura de las respuestas de error reales de la API (formato único:
 * {@code {"data": null, "message", "status": false, "codigo"}}) y de las fallas de red.
 * Casos: pérdida de conexión, error del servidor y errores de negocio.
 */
public class ApiErrorMapperRespuestaTest {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private static Response<Object> respuestaError(int codigo, String cuerpo) {
        return Response.error(codigo, ResponseBody.create(cuerpo, JSON));
    }

    @Test
    public void error401_leeElMensajeDelServidor() {
        AppError e = ApiErrorMapper.desdeRespuesta(respuestaError(401,
                "{\"data\":null,\"message\":\"Credenciales inválidas\",\"status\":false}"));
        assertEquals(AppError.Tipo.NO_AUTORIZADO, e.tipo);
        assertEquals(401, e.httpCode);
        assertEquals("Credenciales inválidas", e.mensajeServidor);
        assertFalse(e.esReintentable());
    }

    @Test
    public void error422_leeElCodigoEspecifico() {
        AppError e = ApiErrorMapper.desdeRespuesta(respuestaError(422,
                "{\"data\":null,\"message\":\"Estás fuera del frente\",\"status\":false,"
                        + "\"codigo\":\"FUERA_DE_GEOCERCA\"}"));
        assertEquals(AppError.Tipo.VALIDACION, e.tipo);
        assertEquals("FUERA_DE_GEOCERCA", e.codigoServidor);
    }

    @Test
    public void error409_esConflictoYNoSeReintenta() {
        AppError e = ApiErrorMapper.desdeRespuesta(respuestaError(409,
                "{\"data\":null,\"message\":\"El usuario ya tiene una obra\",\"status\":false,"
                        + "\"codigo\":\"USUARIO_OCUPADO\"}"));
        assertEquals(AppError.Tipo.CONFLICTO, e.tipo);
        assertEquals("USUARIO_OCUPADO", e.codigoServidor);
        assertFalse(e.esReintentable());
    }

    @Test
    public void error500_esDelServidorYSeReintenta() {
        AppError e = ApiErrorMapper.desdeRespuesta(respuestaError(500,
                "{\"data\":null,\"message\":\"Error interno del servidor\",\"status\":false}"));
        assertEquals(AppError.Tipo.SERVIDOR, e.tipo);
        assertTrue(e.esReintentable());
        assertFalse(e.esDeConectividad());
    }

    @Test
    public void cuerpoQueNoEsJson_usaElMensajePorDefecto() {
        // P. ej. una página HTML de un proxy caído: no se rompe la app, se usa el texto de strings.xml.
        AppError e = ApiErrorMapper.desdeRespuesta(respuestaError(502, "<html>Bad Gateway</html>"));
        assertEquals(AppError.Tipo.SERVIDOR, e.tipo);
        assertNull(e.mensajeServidor);
        assertNull(e.codigoServidor);
    }

    @Test
    public void cuerpoVacio_noRompeLaLectura() {
        AppError e = ApiErrorMapper.desdeRespuesta(respuestaError(404, ""));
        assertEquals(AppError.Tipo.NO_ENCONTRADO, e.tipo);
        assertNull(e.mensajeServidor);
    }

    @Test
    public void respuestaSinCuerpoConStatusFalse_esDesconocido() {
        AppError e = ApiErrorMapper.desdeCuerpo(200, null);
        assertEquals(AppError.Tipo.DESCONOCIDO, e.tipo);
        assertEquals(200, e.httpCode);
        assertNull(e.mensajeServidor);
    }

    @Test
    public void excepcionQueNoEsDeRed_esDesconocida() {
        AppError e = ApiErrorMapper.desdeExcepcion(new IllegalStateException("JSON mal formado"));
        assertEquals(AppError.Tipo.DESCONOCIDO, e.tipo);
        assertEquals(-1, e.httpCode);
        assertFalse(e.esReintentable());
    }
}
