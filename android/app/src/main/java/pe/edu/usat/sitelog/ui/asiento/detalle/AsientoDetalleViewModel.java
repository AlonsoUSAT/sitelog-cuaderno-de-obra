package pe.edu.usat.sitelog.ui.asiento.detalle;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.local.relation.IncidenciaConEnvio;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.domain.AccionAsiento;
import pe.edu.usat.sitelog.fcm.CambiosDelServidor;
import pe.edu.usat.sitelog.domain.ReglasAsiento;
import pe.edu.usat.sitelog.data.model.EstadoIncidencia;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.model.TipoAsiento;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.data.repository.AsientoRepository.DetalleAsiento;
import pe.edu.usat.sitelog.data.repository.IncidenciaRepository;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Detalle de un asiento. El contenido sale de Room (disponible offline); respuestas,
 * vínculos e historial se consultan a la API cuando el asiento ya existe en el servidor.
 */
public class AsientoDetalleViewModel extends AndroidViewModel {

    private final AsientoRepository repository;
    private final SessionManager session;
    private final LiveData<AsientoConEnvio> asiento;
    /** Obra del asiento: si ya no es del usuario (obra anterior) no se ofrecen acciones. */
    private final LiveData<pe.edu.usat.sitelog.data.model.ObraEntity> obra;
    private final MutableLiveData<Resource<DetalleAsiento>> detalleRemoto = new MutableLiveData<>();
    private final MutableLiveData<Boolean> procesando = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> mensaje = new MutableLiveData<>();
    private final MutableLiveData<Event<AppError>> error = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> eliminado = new MutableLiveData<>();

    private final IncidenciaRepository incidenciaRepository;
    private final LiveData<java.util.List<IncidenciaConEnvio>> incidencias;

    private final Observer<AsientoConEnvio> cargaInicial;
    private Integer idServidorCargado;
    private long avisoAtendido;
    private final Observer<Long> alAvisar = t -> {
        if (t != null && t > avisoAtendido) {
            avisoAtendido = t;
            cargarDetalleRemoto();
        }
    };

    public AsientoDetalleViewModel(@NonNull Application app, long localId) {
        super(app);
        this.repository = new AsientoRepository(app);
        this.session = SessionManager.getInstance(app);
        this.asiento = repository.observarAsiento(localId);
        pe.edu.usat.sitelog.data.repository.ObraRepository obras =
                new pe.edu.usat.sitelog.data.repository.ObraRepository(app);
        this.obra = androidx.lifecycle.Transformations.switchMap(
                androidx.lifecycle.Transformations.distinctUntilChanged(
                        androidx.lifecycle.Transformations.map(asiento, a -> a != null ? a.asiento.getIdObra() : -1)),
                id -> obras.observarObra(id));

        // Cuando el asiento tiene id de servidor (o lo obtiene al sincronizarse) se carga su detalle.
        cargaInicial = a -> {
            if (a != null && a.asiento.getIdServidor() != null
                    && !a.asiento.getIdServidor().equals(idServidorCargado)) {
                idServidorCargado = a.asiento.getIdServidor();
                cargarDetalleRemoto();
            }
        };
        asiento.observeForever(cargaInicial);
        // Notificación push con el asiento abierto (p. ej., lo observaron o cerraron): se recarga solo.
        avisoAtendido = CambiosDelServidor.ultimo();
        CambiosDelServidor.observar().observeForever(alAvisar);

        this.incidenciaRepository = new IncidenciaRepository(app);
        // Incidencias desde Room: incluye las pendientes de envío y las del servidor ya cacheadas.
        this.incidencias = androidx.lifecycle.Transformations.switchMap(asiento, a ->
                a != null && a.asiento.getIdServidor() != null
                        ? incidenciaRepository.observarDeAsiento(a.asiento.getIdServidor())
                        : new MutableLiveData<>(java.util.Collections.emptyList()));
    }

    public LiveData<AsientoConEnvio> getAsiento() { return asiento; }

    public LiveData<java.util.List<IncidenciaConEnvio>> getIncidencias() { return incidencias; }

    /** El Supervisor hace avanzar el ciclo propio de la incidencia (ABIERTA → EN_ATENCION → RESUELTA). */
    public boolean puedeGestionarIncidencias() {
        return getRol() == Rol.SUPERVISOR && esObraVigente();
    }

    public void avanzarIncidencia(@NonNull IncidenciaConEnvio item) {
        avanzarIncidencia(item, null);
    }

    /** @param impacto impacto contractual evaluado por el Supervisor (null o vacío: se mantiene). */
    public void avanzarIncidencia(@NonNull IncidenciaConEnvio item, @Nullable String impacto) {
        Integer id = item.incidencia.getIdServidor();
        EstadoIncidencia actual = EstadoIncidencia.desdeApi(item.incidencia.getEstado());
        EstadoIncidencia siguiente = actual != null ? actual.siguiente() : null;
        if (id == null || siguiente == null || Boolean.TRUE.equals(procesando.getValue())) return;
        procesando.setValue(true);
        String evaluado = impacto != null && !impacto.trim().isEmpty() ? impacto.trim() : null;
        incidenciaRepository.cambiarEstado(id, siguiente, evaluado, r -> {
            if (r.status == Resource.Status.LOADING) return;
            procesando.postValue(false);
            if (r.status == Resource.Status.SUCCESS) {
                mensaje.postValue(new Event<>(getApplication().getString(R.string.incidencia_estado_cambiado,
                        getApplication().getString(siguiente.getEtiqueta()))));
            } else if (r.error != null) {
                error.postValue(new Event<>(r.error));
            }
        });
    }

    /** Descarta una incidencia local que el servidor rechazó. */
    public void descartarIncidencia(@NonNull IncidenciaConEnvio item) {
        incidenciaRepository.eliminarLocal(item.incidencia.getLocalId(), r -> { });
    }

    /** Asiento citado como referencia (para mostrar su correlativo en lugar del id interno). */
    public LiveData<pe.edu.usat.sitelog.data.model.AsientoEntity> getReferencia() {
        return androidx.lifecycle.Transformations.switchMap(asiento, a ->
                a != null && a.asiento.getIdAsientoReferencia() != null
                        ? repository.observarPorIdServidor(a.asiento.getIdAsientoReferencia())
                        : new MutableLiveData<>(null));
    }
    public LiveData<Resource<DetalleAsiento>> getDetalleRemoto() { return detalleRemoto; }
    public LiveData<Boolean> getProcesando() { return procesando; }
    public LiveData<Event<String>> getMensaje() { return mensaje; }
    public LiveData<Event<AppError>> getError() { return error; }
    public LiveData<Event<Boolean>> getEliminado() { return eliminado; }

    @Nullable
    public Rol getRol() { return session.getRol(); }

    public LiveData<pe.edu.usat.sitelog.data.model.ObraEntity> getObra() { return obra; }

    /** false si el asiento es de una obra anterior del usuario o de una obra Concluida (solo lectura). */
    public boolean esObraVigente() {
        pe.edu.usat.sitelog.data.model.ObraEntity o = obra.getValue();
        if (o == null) return true;
        return o.isAsignacionVigente()
                && pe.edu.usat.sitelog.data.model.EstadoObra.desdeApi(o.getEstado())
                != pe.edu.usat.sitelog.data.model.EstadoObra.CONCLUIDA;
    }

    /** Acciones de la sección 5.2 que el usuario actual puede ejecutar sobre este asiento. */
    @NonNull
    public List<AccionAsiento> getAcciones(@Nullable AsientoConEnvio a) {
        if (a == null || a.asiento.esBorrador() || !esObraVigente()) return Collections.emptyList();
        boolean esAutor = a.asiento.getIdUsuario() == session.getUserId();
        List<AccionAsiento> acciones = ReglasAsiento.accionesDisponibles(getRol(), a.getEstado(),
                TipoAsiento.desdeApi(a.asiento.getTipo()), esAutor);
        if (esperaSubsanacion(a) && acciones.contains(AccionAsiento.ABSOLVER)) {
            acciones = new java.util.ArrayList<>(acciones);
            acciones.remove(AccionAsiento.ABSOLVER);
        }
        return acciones;
    }

    /**
     * El asiento está OBSERVADO y el servidor aún no tiene su subsanación: el Supervisor espera al
     * Residente. Sin el detalle del servidor (p. ej., sin conexión) no se puede saber y decide el servidor.
     */
    public boolean esperaSubsanacion(@Nullable AsientoConEnvio a) {
        if (a == null || a.getEstado() != pe.edu.usat.sitelog.data.model.EstadoAsiento.OBSERVADO) return false;
        Resource<DetalleAsiento> r = detalleRemoto.getValue();
        if (r == null || r.data == null || r.data.asiento == null) return false;
        List<String> estados = new java.util.ArrayList<>();
        if (r.data.asiento.asientosVinculados != null) {
            for (pe.edu.usat.sitelog.data.remote.dto.response.AsientoVinculadoResponse v
                    : r.data.asiento.asientosVinculados) estados.add(v.estado);
        }
        return !ReglasAsiento.tieneSubsanacion(estados);
    }

    public void cargarDetalleRemoto() {
        if (idServidorCargado == null) return;
        repository.cargarDetalle(idServidorCargado, detalleRemoto::postValue);
    }

    public void ejecutarAccion(@NonNull AccionAsiento accion, @Nullable String texto) {
        AsientoConEnvio a = asiento.getValue();
        if (a == null || a.asiento.getIdServidor() == null || Boolean.TRUE.equals(procesando.getValue())) return;
        procesando.setValue(true);
        repository.ejecutarAccion(a.asiento.getIdServidor(), accion, texto, r -> {
            if (r.status == Resource.Status.LOADING) return;
            procesando.postValue(false);
            if (r.status == Resource.Status.SUCCESS) {
                AsientoResponse nuevo = r.data;
                mensaje.postValue(new Event<>(getApplication().getString(R.string.detalle_accion_ok,
                        getApplication().getString(accion.titulo),
                        nuevo != null ? nuevo.estado : "")));
                cargarDetalleRemoto();
            } else if (r.error != null) {
                error.postValue(new Event<>(r.error));
            }
        });
    }

    public void reintentarEnvio() {
        if (Boolean.TRUE.equals(procesando.getValue())) return;
        procesando.setValue(true);
        repository.reintentarEnvios(r -> {
            if (r.status == Resource.Status.LOADING) return;
            procesando.postValue(false);
            if (r.error != null) error.postValue(new Event<>(r.error));
        });
    }

    /**
     * Solo en debug (reto R1): reenvía este asiento con su mismo uuid_operacion. El servidor debe
     * responder 200 con el MISMO asiento, demostrando que un reintento no duplica el correlativo.
     */
    public void probarIdempotencia() {
        AsientoConEnvio a = asiento.getValue();
        if (a == null || Boolean.TRUE.equals(procesando.getValue())) return;
        procesando.setValue(true);
        repository.probarIdempotencia(a.asiento.getLocalId(), r -> {
            if (r.status == Resource.Status.LOADING) return;
            procesando.postValue(false);
            if (r.status == Resource.Status.SUCCESS && r.data != null) {
                AsientoRepository.PruebaIdempotencia p = r.data;
                String numero = p.correlativoDevuelto != null ? String.valueOf(p.correlativoDevuelto) : "?";
                mensaje.postValue(new Event<>(getApplication().getString(p.sinDuplicado()
                                ? R.string.detalle_idempotencia_ok : R.string.detalle_idempotencia_duplicado,
                        p.httpCode, numero)));
            } else if (r.error != null) {
                error.postValue(new Event<>(r.error));
            }
        });
    }

    public void eliminarBorrador() {
        AsientoConEnvio a = asiento.getValue();
        if (a == null) return;
        repository.eliminarBorrador(a.asiento.getLocalId(), r -> {
            if (Boolean.TRUE.equals(r.data)) eliminado.postValue(new Event<>(true));
        });
    }

    @Override
    protected void onCleared() {
        asiento.removeObserver(cargaInicial);
        CambiosDelServidor.observar().removeObserver(alAvisar);
    }
}
