package pe.edu.usat.sitelog.ui.obras;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import pe.edu.usat.sitelog.data.model.EstadoObra;
import pe.edu.usat.sitelog.data.model.ObraEntity;

/** Filtros de la lista de obras: estado de la obra y «Plazo vencido» (Flujo 3). Inmutable. */
public final class FiltroObras {

    public static final FiltroObras NINGUNO = new FiltroObras(null, false);

    @Nullable
    public final EstadoObra estado;
    public final boolean soloPlazoVencido;

    public FiltroObras(@Nullable EstadoObra estado, boolean soloPlazoVencido) {
        this.estado = estado;
        this.soloPlazoVencido = soloPlazoVencido;
    }

    public boolean activo() {
        return estado != null || soloPlazoVencido;
    }

    public boolean coincide(@NonNull ObraEntity obra) {
        if (estado != null && estado != EstadoObra.desdeApi(obra.getEstado())) return false;
        return !soloPlazoVencido || obra.getPlazosVencidos() > 0;
    }
}
