package pe.edu.usat.sitelog.ui.incidencia;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.File;

import pe.edu.usat.sitelog.domain.ReglasTexto;
import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.data.local.relation.IncidenciaConEnvio;
import pe.edu.usat.sitelog.data.model.TipoIncidencia;
import pe.edu.usat.sitelog.data.repository.IncidenciaRepository;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Reporte de incidencia técnica con evidencia fotográfica (Módulo 4 / Flujo 2 / reto R3).
 * La foto se comprime al elegirla; el envío multipart lo hace la cola de sincronización.
 */
public class RegistroIncidenciaViewModel extends AndroidViewModel {

    public static final String IMPACTO_POR_DEFECTO = "Por evaluar";

    private final IncidenciaRepository repository;
    private final SessionManager session;
    private final int idAsientoServidor;
    private final int idObra;

    private final MutableLiveData<TipoIncidencia> tipo = new MutableLiveData<>();
    private final MutableLiveData<File> foto = new MutableLiveData<>();
    private final MutableLiveData<Boolean> procesandoFoto = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> guardando = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> errorTipo = new MutableLiveData<>();
    private final MutableLiveData<Integer> errorDescripcion = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> mensaje = new MutableLiveData<>();
    private final MutableLiveData<Event<IncidenciaConEnvio>> resultado = new MutableLiveData<>();

    public RegistroIncidenciaViewModel(@NonNull Application app, int idAsientoServidor, int idObra) {
        super(app);
        this.repository = new IncidenciaRepository(app);
        this.session = SessionManager.getInstance(app);
        this.idAsientoServidor = idAsientoServidor;
        this.idObra = idObra;
    }

    public LiveData<TipoIncidencia> getTipo() { return tipo; }
    public LiveData<File> getFoto() { return foto; }
    public LiveData<Boolean> getProcesandoFoto() { return procesandoFoto; }
    public LiveData<Boolean> getGuardando() { return guardando; }
    public LiveData<Integer> getErrorTipo() { return errorTipo; }
    public LiveData<Integer> getErrorDescripcion() { return errorDescripcion; }
    public LiveData<Event<Integer>> getMensaje() { return mensaje; }
    public LiveData<Event<IncidenciaConEnvio>> getResultado() { return resultado; }

    public void seleccionarTipo(@Nullable TipoIncidencia t) {
        tipo.setValue(t);
        if (t != null && errorTipo.getValue() != null) errorTipo.setValue(null);
    }

    /** Quita el error de la descripción apenas se escribe. */
    public void limpiarErrorDescripcion() {
        if (errorDescripcion.getValue() != null) errorDescripcion.setValue(null);
    }

    /** Recibe la foto de la cámara o de la galería y la comprime en segundo plano. */
    public void usarFoto(@NonNull Uri origen) {
        procesandoFoto.setValue(true);
        repository.prepararFoto(origen, r -> {
            if (r.status == Resource.Status.LOADING) return;
            procesandoFoto.postValue(false);
            if (r.status == Resource.Status.SUCCESS && r.data != null) {
                File anterior = foto.getValue();
                if (anterior != null) //noinspection ResultOfMethodCallIgnored
                    anterior.delete();
                foto.postValue(r.data);
            } else {
                mensaje.postValue(new Event<>(R.string.incidencia_error_foto));
            }
        });
    }

    public void quitarFoto() {
        File actual = foto.getValue();
        if (actual != null) //noinspection ResultOfMethodCallIgnored
            actual.delete();
        foto.setValue(null);
    }

    public void registrar(@Nullable String descripcion, @Nullable String impacto) {
        if (Boolean.TRUE.equals(guardando.getValue()) || Boolean.TRUE.equals(procesandoFoto.getValue())) return;
        String d = descripcion != null ? descripcion.trim() : "";
        String i = impacto != null ? impacto.trim() : "";

        Integer errT = tipo.getValue() == null ? R.string.incidencia_error_tipo : null;
        // Sin ternario anidado: «int : (cond ? int : null)» se desempaqueta a int y lanza NullPointerException.
        Integer errD = null;
        if (d.isEmpty()) {
            errD = R.string.incidencia_error_descripcion;
        } else if (!ReglasTexto.largoEntre(d, ReglasTexto.DESCRIPCION_INCIDENCIA_MIN,
                ReglasTexto.DESCRIPCION_INCIDENCIA_MAX)) {
            errD = R.string.incidencia_error_descripcion_largo;
        }
        errorTipo.setValue(errT);
        errorDescripcion.setValue(errD);
        if (errT != null || errD != null) return;

        IncidenciaEntity nueva = new IncidenciaEntity();
        nueva.setIdAsientoServidor(idAsientoServidor);
        nueva.setIdObra(idObra);
        nueva.setTipoIncidencia(tipo.getValue().getValorApi());
        nueva.setDescripcion(d);
        nueva.setImpactoContractual(i.isEmpty() ? IMPACTO_POR_DEFECTO : i);
        nueva.setIdUsuario(session.getUserId());
        nueva.setUsuarioNombre(session.getNombre());
        File f = foto.getValue();
        nueva.setRutaFotoLocal(f != null ? f.getAbsolutePath() : null);

        guardando.setValue(true);
        repository.registrar(nueva, r -> {
            if (r.status == Resource.Status.LOADING) return;
            guardando.postValue(false);
            if (r.data != null) resultado.postValue(new Event<>(r.data));
        });
    }

    /** Si el usuario sale sin registrar, se borra la foto comprimida que no se usó. */
    @Override
    protected void onCleared() {
        boolean registrada = resultado.getValue() != null || Boolean.TRUE.equals(guardando.getValue());
        File actual = foto.getValue();
        if (!registrada && actual != null) //noinspection ResultOfMethodCallIgnored
            actual.delete();
    }
}
