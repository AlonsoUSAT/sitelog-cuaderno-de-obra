package pe.edu.usat.sitelog.ui.mapa;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.location.UbicacionLiveData;
import pe.edu.usat.sitelog.domain.GeocercaValidator;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.data.repository.ObraRepository;

/**
 * Mapa de la obra (Módulo 7): frentes con su geocerca, asientos por estado, ubicación del usuario
 * y proximidad al frente seleccionado con la regla d + a ≤ r. Todo sale de Room: funciona offline.
 */
public class MapaObraViewModel extends AndroidViewModel {

    /** Proximidad al frente seleccionado (sección 8 aplicada antes de confirmar un asiento). */
    public static final class Proximidad {
        @NonNull public final FrenteEntity frente;
        @NonNull public final UbicacionLiveData.Estado fuente;
        @Nullable public final GeocercaValidator.Evaluacion evaluacion;

        Proximidad(@NonNull FrenteEntity frente, @NonNull UbicacionLiveData.Estado fuente,
                   @Nullable GeocercaValidator.Evaluacion evaluacion) {
            this.frente = frente;
            this.fuente = fuente;
            this.evaluacion = evaluacion;
        }
    }

    /** Frente con su distancia actual (para la lista cuando no hay mapa). */
    public static final class FrenteConDistancia {
        @NonNull public final FrenteEntity frente;
        @Nullable public final GeocercaValidator.Evaluacion evaluacion;

        FrenteConDistancia(@NonNull FrenteEntity frente, @Nullable GeocercaValidator.Evaluacion evaluacion) {
            this.frente = frente;
            this.evaluacion = evaluacion;
        }
    }

    private final LiveData<ObraEntity> obra;
    private final LiveData<List<FrenteEntity>> frentes;
    private final LiveData<List<AsientoConEnvio>> asientos;
    private final UbicacionLiveData ubicacion;
    private final MutableLiveData<CapasMapa> capas = new MutableLiveData<>(CapasMapa.todas());
    private final MutableLiveData<FrenteEntity> frenteSeleccionado = new MutableLiveData<>();
    private final MediatorLiveData<Proximidad> proximidad = new MediatorLiveData<>();
    private final MediatorLiveData<List<AsientoEntity>> asientosVisibles = new MediatorLiveData<>();
    private final MediatorLiveData<List<FrenteConDistancia>> frentesPorDistancia = new MediatorLiveData<>();
    private boolean camaraInicial = true;
    private boolean permisoSolicitado = false;

    public MapaObraViewModel(@NonNull Application app, int idObra) {
        super(app);
        AsientoRepository asientoRepository = new AsientoRepository(app);
        this.obra = new ObraRepository(app).observarObra(idObra);
        this.frentes = asientoRepository.observarFrentes(idObra);
        this.asientos = asientoRepository.observarAsientos(idObra, AsientoRepository.FiltroAsientos.ninguno());
        this.ubicacion = new UbicacionLiveData(app);

        proximidad.addSource(frenteSeleccionado, f -> recalcularProximidad());
        proximidad.addSource(ubicacion, l -> recalcularProximidad());

        asientosVisibles.addSource(asientos, l -> recalcularAsientos());
        asientosVisibles.addSource(capas, c -> recalcularAsientos());

        frentesPorDistancia.addSource(frentes, l -> recalcularDistancias());
        frentesPorDistancia.addSource(ubicacion, l -> recalcularDistancias());
    }

    public LiveData<ObraEntity> getObra() { return obra; }
    public LiveData<List<FrenteEntity>> getFrentes() { return frentes; }
    public LiveData<List<AsientoEntity>> getAsientosVisibles() { return asientosVisibles; }
    public LiveData<CapasMapa> getCapas() { return capas; }
    public LiveData<Proximidad> getProximidad() { return proximidad; }
    public LiveData<FrenteEntity> getFrenteSeleccionado() { return frenteSeleccionado; }
    public LiveData<List<FrenteConDistancia>> getFrentesPorDistancia() { return frentesPorDistancia; }
    public LiveData<UbicacionLiveData.Lectura> getUbicacion() { return ubicacion; }

    public void seleccionarFrente(@Nullable FrenteEntity f) { frenteSeleccionado.setValue(f); }
    public void cambiarCapas(@NonNull CapasMapa c) { capas.setValue(c); }
    public void reintentarUbicacion() { ubicacion.reintentar(); }

    /** La cámara se encuadra en la obra solo la primera vez (no al rotar ni al volver). */
    public boolean consumirCamaraInicial() {
        boolean primera = camaraInicial;
        camaraInicial = false;
        return primera;
    }

    public boolean debeSolicitarPermiso() {
        if (permisoSolicitado) return false;
        permisoSolicitado = true;
        return true;
    }

    // ------------------------------------------------------------------

    private void recalcularProximidad() {
        FrenteEntity f = frenteSeleccionado.getValue();
        if (f == null) {
            proximidad.setValue(null);
            return;
        }
        UbicacionLiveData.Lectura l = ubicacion.getValue();
        UbicacionLiveData.Estado fuente = l != null ? l.estado : UbicacionLiveData.Estado.BUSCANDO;
        proximidad.setValue(new Proximidad(f, fuente, evaluar(l, f)));
    }

    private void recalcularAsientos() {
        List<AsientoConEnvio> lista = asientos.getValue();
        CapasMapa c = capas.getValue() != null ? capas.getValue() : CapasMapa.todas();
        List<AsientoEntity> visibles = new ArrayList<>();
        long ahora = System.currentTimeMillis();
        if (lista != null) {
            for (AsientoConEnvio item : lista) {
                if (c.incluye(item.asiento, ahora)) visibles.add(item.asiento);
            }
        }
        asientosVisibles.setValue(visibles);
    }

    private void recalcularDistancias() {
        List<FrenteEntity> lista = frentes.getValue();
        if (lista == null) {
            frentesPorDistancia.setValue(Collections.emptyList());
            return;
        }
        UbicacionLiveData.Lectura l = ubicacion.getValue();
        List<FrenteConDistancia> resultado = new ArrayList<>();
        for (FrenteEntity f : lista) resultado.add(new FrenteConDistancia(f, evaluar(l, f)));
        // Primero el más cercano; sin ubicación se conserva el orden original.
        Collections.sort(resultado, (a, b) -> {
            if (a.evaluacion == null || b.evaluacion == null) return 0;
            return Double.compare(a.evaluacion.distanciaM, b.evaluacion.distanciaM);
        });
        frentesPorDistancia.setValue(resultado);
    }

    @Nullable
    private static GeocercaValidator.Evaluacion evaluar(@Nullable UbicacionLiveData.Lectura l, @NonNull FrenteEntity f) {
        if (l == null || !l.tieneCoordenadas()) return null;
        return GeocercaValidator.evaluar(l.latitud, l.longitud, l.precisionM, l.esMock, l.antiguedadMs(),
                f.getLatitud(), f.getLongitud(), f.getRadioMetros());
    }
}
