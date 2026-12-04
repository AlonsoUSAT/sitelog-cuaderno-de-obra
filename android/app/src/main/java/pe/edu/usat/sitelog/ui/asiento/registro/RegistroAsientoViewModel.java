package pe.edu.usat.sitelog.ui.asiento.registro;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.location.UbicacionLiveData;
import pe.edu.usat.sitelog.domain.GeocercaValidator;
import pe.edu.usat.sitelog.domain.ReglasTexto;
import pe.edu.usat.sitelog.domain.ReglasAsiento;
import pe.edu.usat.sitelog.data.model.TipoAsiento;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.data.repository.AsientoRepository.ResultadoGuardado;
import pe.edu.usat.sitelog.util.Event;
import pe.edu.usat.sitelog.util.Resource;

/**
 * Redacción de un asiento (Módulo 3): BORRADOR editable en Room y confirmación de envío
 * condicionada a la geocerca del frente seleccionado (d + a ≤ r, sección 8).
 */
public class RegistroAsientoViewModel extends AndroidViewModel {

    public static final int MAX_TITULO = 150;

    /** Estado de la validación de ubicación que dibuja la tarjeta de geocerca. */
    public static final class EstadoGeocerca {
        @NonNull public final UbicacionLiveData.Estado fuente;
        @Nullable public final GeocercaValidator.Evaluacion evaluacion;
        public final boolean sinFrente;

        EstadoGeocerca(@NonNull UbicacionLiveData.Estado fuente,
                       @Nullable GeocercaValidator.Evaluacion evaluacion, boolean sinFrente) {
            this.fuente = fuente;
            this.evaluacion = evaluacion;
            this.sinFrente = sinFrente;
        }

        public boolean permiteConfirmar() {
            return evaluacion != null && evaluacion.esValida();
        }
    }

    /** Errores de validación local por campo (ids de strings; null = sin error). */
    public static final class ErroresFormulario {
        @Nullable @StringRes public final Integer tipo, frente, titulo, descripcion;

        ErroresFormulario(Integer tipo, Integer frente, Integer titulo, Integer descripcion) {
            this.tipo = tipo;
            this.frente = frente;
            this.titulo = titulo;
            this.descripcion = descripcion;
        }

        boolean hayErrores() {
            return tipo != null || frente != null || titulo != null || descripcion != null;
        }
    }

    /** Campos del formulario cuyo error se quita apenas se corrigen. */
    public enum Campo { TIPO, FRENTE, TITULO, DESCRIPCION }

    /** Quita el error de un campo (al escribir o elegir); los demás se conservan. */
    public void limpiarError(@NonNull Campo campo) {
        ErroresFormulario e = errores.getValue();
        if (e == null) return;
        Integer actual = campo == Campo.TIPO ? e.tipo : campo == Campo.FRENTE ? e.frente
                : campo == Campo.TITULO ? e.titulo : e.descripcion;
        if (actual == null) return; // ese campo no tenía error: no hace falta volver a dibujar
        errores.setValue(new ErroresFormulario(
                campo == Campo.TIPO ? null : e.tipo, campo == Campo.FRENTE ? null : e.frente,
                campo == Campo.TITULO ? null : e.titulo, campo == Campo.DESCRIPCION ? null : e.descripcion));
    }

    private final AsientoRepository repository;
    private final SessionManager session;
    private final int idObra;
    /** Asiento de referencia fijado por navegación (subsanación); 0 si no aplica. */
    private final int idReferenciaFija;
    private long localIdActual;
    /** uuid_operacion del borrador; se conserva entre guardados para no romper la idempotencia. */
    @Nullable private String uuidActual;

    private final List<TipoAsiento> tiposPermitidos;
    private final LiveData<List<FrenteEntity>> frentes;
    private final LiveData<List<AsientoEntity>> referenciables;
    private final LiveData<AsientoConEnvio> borradorExistente;
    private final UbicacionLiveData ubicacion;

    private final MutableLiveData<TipoAsiento> tipo = new MutableLiveData<>();
    private final MutableLiveData<FrenteEntity> frente = new MutableLiveData<>();
    private final MutableLiveData<Integer> idReferencia = new MutableLiveData<>();
    private final MediatorLiveData<EstadoGeocerca> estadoGeocerca = new MediatorLiveData<>();
    private final MutableLiveData<ErroresFormulario> errores = new MutableLiveData<>();
    private final MutableLiveData<Boolean> guardando = new MutableLiveData<>(false);
    private final MutableLiveData<Event<ResultadoGuardado>> resultado = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> mensaje = new MutableLiveData<>();

    private boolean prellenado = false;
    private boolean permisoSolicitado = false;

    public RegistroAsientoViewModel(@NonNull Application app, int idObra, long localId, int idReferencia) {
        super(app);
        this.repository = new AsientoRepository(app);
        this.session = SessionManager.getInstance(app);
        this.idObra = idObra;
        this.localIdActual = localId;
        this.idReferenciaFija = idReferencia;
        this.tiposPermitidos = ReglasAsiento.tiposPermitidos(session.getRol());
        this.frentes = repository.observarFrentes(idObra);
        this.referenciables = repository.observarReferenciables(idObra);
        this.borradorExistente = localId > 0 ? repository.observarAsiento(localId) : new MutableLiveData<>(null);
        this.ubicacion = new UbicacionLiveData(app);

        if (idReferencia > 0) this.idReferencia.setValue(idReferencia);
        if (tiposPermitidos.size() == 1) tipo.setValue(tiposPermitidos.get(0));

        estadoGeocerca.addSource(ubicacion, l -> recalcularGeocerca());
        estadoGeocerca.addSource(frente, f -> recalcularGeocerca());
    }

    // ------------------------------------------------------------------ Lectura

    public List<TipoAsiento> getTiposPermitidos() { return Collections.unmodifiableList(tiposPermitidos); }
    public LiveData<List<FrenteEntity>> getFrentes() { return frentes; }
    public LiveData<List<AsientoEntity>> getReferenciables() { return referenciables; }
    public LiveData<AsientoConEnvio> getBorradorExistente() { return borradorExistente; }
    public LiveData<TipoAsiento> getTipo() { return tipo; }
    public LiveData<FrenteEntity> getFrente() { return frente; }
    public LiveData<Integer> getIdReferencia() { return idReferencia; }
    public LiveData<EstadoGeocerca> getEstadoGeocerca() { return estadoGeocerca; }
    public LiveData<ErroresFormulario> getErrores() { return errores; }
    public LiveData<Boolean> getGuardando() { return guardando; }
    public LiveData<Event<ResultadoGuardado>> getResultado() { return resultado; }
    public LiveData<Event<Integer>> getMensaje() { return mensaje; }

    public boolean esSubsanacion() { return idReferenciaFija > 0; }
    public boolean esEdicion() { return localIdActual > 0; }

    // ------------------------------------------------------------------ Entradas

    public void seleccionarTipo(@Nullable TipoAsiento t) {
        tipo.setValue(t);
        if (t != null) limpiarError(Campo.TIPO);
    }

    public void seleccionarFrente(@Nullable FrenteEntity f) {
        frente.setValue(f);
        if (f != null) limpiarError(Campo.FRENTE);
    }

    public void seleccionarReferencia(@Nullable Integer idServidor) {
        if (esSubsanacion()) return; // La referencia de una subsanación no se cambia.
        idReferencia.setValue(idServidor);
    }

    public void reintentarUbicacion() { ubicacion.reintentar(); }

    /** Devuelve true solo la primera vez, para pedir el permiso de ubicación una sola vez. */
    public boolean debeSolicitarPermiso() {
        if (permisoSolicitado) return false;
        permisoSolicitado = true;
        return true;
    }

    /** Selecciona tipo/frente/referencia del borrador que se edita (una sola vez). */
    public boolean prellenarDesde(@NonNull AsientoConEnvio existente, @Nullable List<FrenteEntity> listaFrentes) {
        if (prellenado) return false;
        prellenado = true;
        AsientoEntity a = existente.asiento;
        tipo.setValue(TipoAsiento.desdeApi(a.getTipo()));
        if (listaFrentes != null) {
            for (FrenteEntity f : listaFrentes) {
                if (f.getId() == a.getIdFrente()) frente.setValue(f);
            }
        }
        if (!esSubsanacion()) idReferencia.setValue(a.getIdAsientoReferencia());
        return true;
    }

    // ------------------------------------------------------------------ Guardado

    /**
     * @param confirmar false = «Guardar borrador» (editable); true = «Confirmar envío» (a la cola).
     */
    public void guardar(@Nullable String titulo, @Nullable String descripcion, boolean confirmar) {
        if (Boolean.TRUE.equals(guardando.getValue())) return;

        AsientoConEnvio existente = borradorExistente.getValue();
        if (existente != null && !existente.esEditable()) {
            mensaje.setValue(new Event<>(R.string.registro_no_editable));
            return;
        }

        String t = titulo != null ? titulo.trim() : "";
        String d = descripcion != null ? descripcion.trim() : "";
        ErroresFormulario err = validar(tipo.getValue() != null, frente.getValue() != null, t, d, confirmar);
        errores.setValue(err);
        if (err.hayErrores()) return;

        AsientoEntity borrador = existente != null ? existente.asiento : new AsientoEntity();
        borrador.setLocalId(localIdActual);
        if (uuidActual != null) borrador.setUuidOperacion(uuidActual);
        borrador.setIdObra(idObra);
        FrenteEntity f = frente.getValue();
        borrador.setIdFrente(f.getId());
        borrador.setFrenteNombre(f.getNombreSector());
        borrador.setTipo(tipo.getValue().getValorApi());
        borrador.setTitulo(t);
        borrador.setDescripcion(d);
        borrador.setIdAsientoReferencia(idReferencia.getValue());
        borrador.setIdUsuario(session.getUserId());
        borrador.setUsuarioNombre(session.getNombre());
        borrador.setFechaCaptura(System.currentTimeMillis());

        if (confirmar) {
            UbicacionLiveData.Lectura lectura = ubicacion.getValue();
            GeocercaValidator.Evaluacion eval = evaluar(lectura, f);
            if (eval == null || !eval.esValida()) {
                recalcularGeocerca();
                mensaje.setValue(new Event<>(R.string.registro_error_geocerca));
                return;
            }
            borrador.setLatRegistro(lectura.latitud);
            borrador.setLonRegistro(lectura.longitud);
            borrador.setPrecisionM(lectura.precisionM);
            borrador.setEsMock(lectura.esMock);
            borrador.setTimestampUbicacion(lectura.timestamp);
        }

        guardando.setValue(true);
        repository.guardarBorrador(borrador, confirmar, r -> {
            if (r.status == Resource.Status.LOADING) return;
            guardando.postValue(false);
            if (r.data != null && r.data.asiento != null) {
                // Las siguientes ediciones actualizan la misma fila (y el mismo uuid_operacion).
                localIdActual = r.data.asiento.asiento.getLocalId();
                uuidActual = r.data.asiento.asiento.getUuidOperacion();
                resultado.postValue(new Event<>(r.data));
            }
        });
    }

    /**
     * Validación local del formulario. Se usan {@code Integer} explícitos: un ternario anidado
     * {@code int / null} se desempaqueta a {@code int} y lanza NullPointerException.
     *
     * @param titulo      título ya recortado
     * @param descripcion descripción ya recortada (solo obligatoria al confirmar)
     */
    @NonNull
    static ErroresFormulario validar(boolean hayTipo, boolean hayFrente, @NonNull String titulo,
                                     @NonNull String descripcion, boolean confirmar) {
        Integer errTipo = null;
        Integer errFrente = null;
        Integer errTitulo = null;
        Integer errDescripcion = null;
        if (!hayTipo) errTipo = R.string.registro_error_tipo;
        if (!hayFrente) errFrente = R.string.registro_error_frente;
        if (titulo.isEmpty()) {
            errTitulo = R.string.registro_error_titulo;
        } else if (!ReglasTexto.largoEntre(titulo, ReglasTexto.TITULO_MIN, ReglasTexto.TITULO_MAX)) {
            errTitulo = R.string.registro_error_titulo_largo;
        }
        // Al enviar la descripción es obligatoria y con sustento; un borrador puede guardarse incompleto.
        if (confirmar && descripcion.isEmpty()) {
            errDescripcion = R.string.registro_error_descripcion;
        } else if (confirmar && !ReglasTexto.largoEntre(descripcion, ReglasTexto.DESCRIPCION_ASIENTO_MIN,
                ReglasTexto.DESCRIPCION_ASIENTO_MAX)) {
            errDescripcion = R.string.registro_error_descripcion_largo;
        } else if (descripcion.length() > ReglasTexto.DESCRIPCION_ASIENTO_MAX) {
            errDescripcion = R.string.registro_error_descripcion_largo;
        }
        return new ErroresFormulario(errTipo, errFrente, errTitulo, errDescripcion);
    }

    // ------------------------------------------------------------------ Geocerca

    private void recalcularGeocerca() {
        UbicacionLiveData.Lectura lectura = ubicacion.getValue();
        FrenteEntity f = frente.getValue();
        UbicacionLiveData.Estado fuente = lectura != null ? lectura.estado : UbicacionLiveData.Estado.BUSCANDO;
        estadoGeocerca.setValue(new EstadoGeocerca(fuente, evaluar(lectura, f), f == null));
    }

    @Nullable
    private static GeocercaValidator.Evaluacion evaluar(@Nullable UbicacionLiveData.Lectura lectura,
                                                        @Nullable FrenteEntity f) {
        if (lectura == null || !lectura.tieneCoordenadas() || f == null) return null;
        return GeocercaValidator.evaluar(lectura.latitud, lectura.longitud, lectura.precisionM,
                lectura.esMock, lectura.antiguedadMs(), f.getLatitud(), f.getLongitud(), f.getRadioMetros());
    }
}
