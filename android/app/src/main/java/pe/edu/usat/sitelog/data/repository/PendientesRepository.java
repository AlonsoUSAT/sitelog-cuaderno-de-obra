package pe.edu.usat.sitelog.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.util.List;

import pe.edu.usat.sitelog.data.local.relation.PendienteConObra;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;

/**
 * Datos de la pestaña «Pendientes». Solo usa endpoints existentes: {@code GET /obras} y luego
 * {@code GET /obras/{id}/asientos} de cada obra. Room sigue siendo la fuente de la UI (offline).
 */
public class PendientesRepository {

    private final ObraRepository obraRepository;
    private final AsientoRepository asientoRepository;

    public PendientesRepository(@NonNull Context context) {
        this.obraRepository = new ObraRepository(context);
        this.asientoRepository = new AsientoRepository(context);
    }

    public LiveData<List<PendienteConObra>> observarAsientosAbiertos() {
        return asientoRepository.observarAsientosAbiertos();
    }

    /** Refresca la lista de obras y después los asientos de todas ellas. */
    public void refrescar(@NonNull ResultCallback<Void> callback) {
        callback.onResult(Resource.loading());
        obraRepository.refrescarObras(obras -> {
            if (obras.isLoading()) return;
            if (obras.status == Resource.Status.ERROR) {
                callback.onResult(obras);
                return;
            }
            asientoRepository.refrescarAsientosDeObras(asientos -> {
                if (!asientos.isLoading()) callback.onResult(asientos);
            });
        });
    }
}
