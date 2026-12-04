package pe.edu.usat.sitelog.ui.supervision;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import pe.edu.usat.sitelog.sharedpreferences.KpiCache;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.data.repository.SupervisionRepository;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Panel por rol (Módulo 8). Supervisor: lo que requiere su acción y el avance de su obra.
 * Administrador: obras y equipo, y cumplimiento de todas las obras. Si la API falla se muestra la
 * última copia guardada.
 */
public class PanelSupervisionViewModel extends AndroidViewModel {

    /** Lo que dibuja la pantalla: KPIs (actuales o en caché) y el error de la última consulta. */
    public static final class Estado {
        @Nullable public final KpiCache.Copia copia;
        public final boolean cargando;
        @Nullable public final AppError error;

        Estado(@Nullable KpiCache.Copia copia, boolean cargando, @Nullable AppError error) {
            this.copia = copia;
            this.cargando = cargando;
            this.error = error;
        }

        /** Hay datos, pero vienen de la caché porque la última consulta falló. */
        public boolean esCopiaAntigua() {
            return copia != null && error != null;
        }
    }

    private final SupervisionRepository repository;
    private final MutableLiveData<Estado> estado = new MutableLiveData<>();

    public PanelSupervisionViewModel(@NonNull Application app) {
        super(app);
        this.repository = new SupervisionRepository(app);
        estado.setValue(new Estado(repository.ultimaCopia(), true, null));
        refrescar();
    }

    public LiveData<Estado> getEstado() {
        return estado;
    }

    /** El Administrador ve la gestión de todas las obras; el Supervisor, lo de su obra. */
    public boolean esAdministrador() {
        return repository.getRol() == Rol.ADMINISTRADOR;
    }

    public void refrescar() {
        Estado actual = estado.getValue();
        KpiCache.Copia previa = actual != null ? actual.copia : null;
        estado.setValue(new Estado(previa, true, null));
        repository.refrescarKpis(r -> {
            if (r.status == Resource.Status.LOADING) return;
            if (r.status == Resource.Status.SUCCESS) {
                estado.postValue(new Estado(r.data, false, null));
            } else {
                estado.postValue(new Estado(repository.ultimaCopia(), false, r.error));
            }
        });
    }
}
