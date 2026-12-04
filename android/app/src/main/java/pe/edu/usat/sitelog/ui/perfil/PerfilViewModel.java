package pe.edu.usat.sitelog.ui.perfil;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;

import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.data.repository.ObraRepository;
import pe.edu.usat.sitelog.sharedpreferences.AparienciaPreferences;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.sharedpreferences.SyncPreferences;
import pe.edu.usat.sitelog.sync.SyncScheduler;
import pe.edu.usat.sitelog.data.remote.ServidorMonitor;

/**
 * Pestaña «Perfil». No llama a ningún endpoint nuevo: los datos del usuario son los que guardó el
 * login, las obras salen de la caché de {@code GET /obras} y la sincronización de Room/WorkManager.
 */
public class PerfilViewModel extends AndroidViewModel {

    private final SessionManager sesion;
    private final LiveData<List<ObraEntity>> obras;
    private final LiveData<Integer> pendientesEnvio;
    private final LiveData<Integer> borradores;
    private final LiveData<Boolean> sincronizando;
    private final LiveData<SyncPreferences.UltimaSync> ultimaSync;
    private final LiveData<Boolean> conexion;

    public PerfilViewModel(@NonNull Application application) {
        super(application);
        sesion = SessionManager.getInstance(application);
        obras = new ObraRepository(application).observarObras();
        AsientoRepository asientos = new AsientoRepository(application);
        pendientesEnvio = asientos.observarPendientesTotales();
        borradores = asientos.observarBorradores();
        sincronizando = SyncScheduler.observarSincronizando(application);
        ultimaSync = SyncPreferences.getInstance(application).observar();
        conexion = ServidorMonitor.getInstance(application);
    }

    @NonNull public String getNombre() { return sesion.getNombre(); }
    @NonNull public String getCorreo() { return sesion.getCorreo(); }
    @NonNull public String getColegiatura() { return sesion.getColegiatura(); }
    @Nullable public Rol getRol() { return sesion.getRol(); }

    public LiveData<List<ObraEntity>> getObras() { return obras; }
    public LiveData<Integer> getPendientesEnvio() { return pendientesEnvio; }
    public LiveData<Integer> getBorradores() { return borradores; }
    public LiveData<Boolean> getSincronizando() { return sincronizando; }
    public LiveData<SyncPreferences.UltimaSync> getUltimaSync() { return ultimaSync; }
    public LiveData<Boolean> getConexion() { return conexion; }

    public int getModoTema() {
        return AparienciaPreferences.getModo(getApplication());
    }

    public void setModoTema(int modo) {
        if (modo != getModoTema()) AparienciaPreferences.setModo(getApplication(), modo);
    }
}
