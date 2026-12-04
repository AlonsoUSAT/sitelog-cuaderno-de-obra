package pe.edu.usat.sitelog.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.remote.error.AppError;

/**
 * Estados de carga, éxito y error: cada repositorio entrega un {@link Resource}
 * y la pantalla decide qué dibujar según su {@code status}.
 */
public class ResourceTest {

    @Test
    public void cargando_noTraeDatosNiError() {
        Resource<String> r = Resource.loading();
        assertEquals(Resource.Status.LOADING, r.status);
        assertTrue(r.isLoading());
        assertNull(r.data);
        assertNull(r.error);
    }

    @Test
    public void exito_traeLosDatos() {
        Resource<String> r = Resource.success("OBRA-2026-CHIC-01");
        assertEquals(Resource.Status.SUCCESS, r.status);
        assertFalse(r.isLoading());
        assertEquals("OBRA-2026-CHIC-01", r.data);
        assertNull(r.error);
    }

    @Test
    public void exitoConListaVacia_sigueSiendoExito() {
        // Una lista vacía no es un error: la pantalla muestra el estado «vacío», no el de error.
        List<String> vacia = Collections.emptyList();
        Resource<List<String>> r = Resource.success(vacia);
        assertEquals(Resource.Status.SUCCESS, r.status);
        assertTrue(r.data.isEmpty());
        assertNull(r.error);
    }

    @Test
    public void error_traeElErrorYNoLosDatos() {
        AppError servidor = new AppError(AppError.Tipo.SERVIDOR, 500, null, null);
        Resource<String> r = Resource.error(servidor);
        assertEquals(Resource.Status.ERROR, r.status);
        assertFalse(r.isLoading());
        assertNull(r.data);
        assertSame(servidor, r.error);
    }
}
