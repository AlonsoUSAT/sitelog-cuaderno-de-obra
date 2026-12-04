package pe.edu.usat.sitelog.ui.obras;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.remote.error.AppError;

public class ObrasUiStateTest {

    private static final AppError SIN_RED = new AppError(AppError.Tipo.SIN_CONEXION, -1, null, null);

    private static List<ObraEntity> unaObra() {
        ObraEntity obra = new ObraEntity();
        obra.setId(1);
        return Collections.singletonList(obra);
    }

    @Test
    public void roomAunNoEmite_muestraCargando() {
        assertEquals(ObrasUiState.Pantalla.CARGANDO, new ObrasUiState(null, false, false, null).pantalla);
    }

    @Test
    public void cacheVaciaYRefrescando_muestraCargando() {
        assertEquals(ObrasUiState.Pantalla.CARGANDO,
                new ObrasUiState(Collections.emptyList(), true, false, null).pantalla);
    }

    @Test
    public void cacheVaciaSinError_muestraVacio() {
        assertEquals(ObrasUiState.Pantalla.VACIO,
                new ObrasUiState(Collections.emptyList(), false, false, null).pantalla);
    }

    @Test
    public void cacheVaciaConError_muestraError() {
        assertEquals(ObrasUiState.Pantalla.ERROR,
                new ObrasUiState(Collections.emptyList(), false, true, SIN_RED).pantalla);
    }

    @Test
    public void conCacheYSinRed_muestraContenidoConBanner() {
        ObrasUiState estado = new ObrasUiState(unaObra(), false, true, SIN_RED);
        assertEquals(ObrasUiState.Pantalla.CONTENIDO, estado.pantalla);
        assertEquals(true, estado.sinConexion);
    }

    @Test
    public void errorDelServidorSinCache_muestraError() {
        AppError servidor = new AppError(AppError.Tipo.SERVIDOR, 500, null, null);
        ObrasUiState estado = new ObrasUiState(Collections.emptyList(), false, false, servidor);
        assertEquals(ObrasUiState.Pantalla.ERROR, estado.pantalla);
        assertEquals(AppError.Tipo.SERVIDOR, estado.error.tipo);
    }

    @Test
    public void errorDelServidorConCache_sigueMostrandoLasObras() {
        AppError servidor = new AppError(AppError.Tipo.SERVIDOR, 500, null, null);
        ObrasUiState estado = new ObrasUiState(unaObra(), false, false, servidor);
        assertEquals(ObrasUiState.Pantalla.CONTENIDO, estado.pantalla);
        assertEquals(1, estado.obras.size());
    }

    @Test
    public void refrescandoConCache_muestraContenidoNoCargando() {
        // Al deslizar para actualizar, la lista sigue visible: solo gira el indicador de arriba.
        ObrasUiState estado = new ObrasUiState(unaObra(), true, false, null);
        assertEquals(ObrasUiState.Pantalla.CONTENIDO, estado.pantalla);
        assertEquals(true, estado.refrescando);
    }

    @Test
    public void listaVaciaSinFiltros_noEsVacioPorFiltro() {
        ObrasUiState estado = new ObrasUiState(Collections.emptyList(), false, false, null, false);
        assertEquals(ObrasUiState.Pantalla.VACIO, estado.pantalla);
        assertEquals(false, estado.vacioPorFiltro);
    }

    @Test
    public void filtrosSinCoincidencias_muestraVacioPorFiltro() {
        ObrasUiState estado = new ObrasUiState(Collections.emptyList(), false, false, null, true);
        assertEquals(ObrasUiState.Pantalla.VACIO, estado.pantalla);
        assertEquals(true, estado.vacioPorFiltro);
    }
}
