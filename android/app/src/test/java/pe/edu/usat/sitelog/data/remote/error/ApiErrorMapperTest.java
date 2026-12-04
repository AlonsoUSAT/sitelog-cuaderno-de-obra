package pe.edu.usat.sitelog.data.remote.error;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;

public class ApiErrorMapperTest {

    @Test
    public void codigosHttp_seMapeanSegunSuNaturaleza() {
        assertEquals(AppError.Tipo.SOLICITUD_INVALIDA, ApiErrorMapper.tipoPorCodigo(400));
        assertEquals(AppError.Tipo.NO_AUTORIZADO, ApiErrorMapper.tipoPorCodigo(401));
        assertEquals(AppError.Tipo.PROHIBIDO, ApiErrorMapper.tipoPorCodigo(403));
        assertEquals(AppError.Tipo.NO_ENCONTRADO, ApiErrorMapper.tipoPorCodigo(404));
        assertEquals(AppError.Tipo.CONFLICTO, ApiErrorMapper.tipoPorCodigo(409));
        assertEquals(AppError.Tipo.VALIDACION, ApiErrorMapper.tipoPorCodigo(422));
        assertEquals(AppError.Tipo.SERVIDOR, ApiErrorMapper.tipoPorCodigo(500));
        assertEquals(AppError.Tipo.SERVIDOR, ApiErrorMapper.tipoPorCodigo(503));
        assertEquals(AppError.Tipo.DESCONOCIDO, ApiErrorMapper.tipoPorCodigo(418));
    }

    @Test
    public void timeout_esReintentableYDeConectividad() {
        AppError error = ApiErrorMapper.desdeExcepcion(new SocketTimeoutException());
        assertEquals(AppError.Tipo.TIMEOUT, error.tipo);
        assertTrue(error.esDeConectividad());
        assertTrue(error.esReintentable());
    }

    @Test
    public void sinRed_seDetectaComoSinConexion() {
        AppError error = ApiErrorMapper.desdeExcepcion(new IOException("unreachable"));
        assertEquals(AppError.Tipo.SIN_CONEXION, error.tipo);
        assertEquals(-1, error.httpCode);
    }

    @Test
    public void error422_noEsReintentable() {
        AppError error = new AppError(AppError.Tipo.VALIDACION, 422, "Fuera de la geocerca", "FUERA_GEOCERCA");
        assertFalse(error.esReintentable());
        assertFalse(error.esDeConectividad());
    }
}
