package pe.edu.usat.sitelog.ui.obras;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.remote.error.AppError;

/**
 * Estado de la pantalla de obras: Loading, Content, Empty, Error y Offline (Módulo 2).
 * Se calcula en el ViewModel; el Fragment solo lo dibuja.
 */
public final class ObrasUiState {

    public enum Pantalla { CARGANDO, CONTENIDO, VACIO, ERROR }

    @NonNull
    public final List<ObraEntity> obras;
    @NonNull
    public final Pantalla pantalla;
    /** Indicador de refresco (SwipeRefresh) mientras se consulta la API. */
    public final boolean refrescando;
    /** Banner "sin conexión": se muestra la caché local de Room. */
    public final boolean sinConexion;
    /** Error de la última sincronización; se muestra a pantalla completa solo si no hay caché. */
    @Nullable
    public final AppError error;
    /** La lista está vacía porque los filtros no dejan ninguna obra (no porque no haya obras). */
    public final boolean vacioPorFiltro;

    ObrasUiState(@Nullable List<ObraEntity> obras, boolean refrescando,
                 boolean sinConexion, @Nullable AppError error) {
        this(obras, refrescando, sinConexion, error, false);
    }

    ObrasUiState(@Nullable List<ObraEntity> obras, boolean refrescando,
                 boolean sinConexion, @Nullable AppError error, boolean filtrado) {
        this.obras = obras != null ? obras : Collections.emptyList();
        this.refrescando = refrescando;
        this.sinConexion = sinConexion;
        this.error = error;
        this.vacioPorFiltro = filtrado && this.obras.isEmpty();

        if (vacioPorFiltro) {
            pantalla = Pantalla.VACIO;
        } else if (!this.obras.isEmpty()) {
            pantalla = Pantalla.CONTENIDO;
        } else if (obras == null || (refrescando && error == null)) {
            pantalla = Pantalla.CARGANDO;
        } else if (error != null) {
            pantalla = Pantalla.ERROR;
        } else {
            pantalla = Pantalla.VACIO;
        }
    }
}
