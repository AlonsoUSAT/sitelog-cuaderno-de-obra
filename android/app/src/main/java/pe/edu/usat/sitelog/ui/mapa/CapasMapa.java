package pe.edu.usat.sitelog.ui.mapa;

import androidx.annotation.NonNull;

import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.domain.ReglasAsiento;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;

/**
 * Capas visibles del mapa de obra (Módulo 7: «el Supervisor ve la distribución de frentes y de
 * asientos Registrados, Observados y con plazo vencido»). Inmutable; sin dependencias de Android.
 */
public final class CapasMapa {

    public final boolean frentes;
    public final boolean registrados;
    public final boolean observados;
    public final boolean cerrados;
    /** Si está activa, solo se muestran los asientos con plazo de absolución vencido. */
    public final boolean soloPlazoVencido;

    public CapasMapa(boolean frentes, boolean registrados, boolean observados, boolean cerrados,
                     boolean soloPlazoVencido) {
        this.frentes = frentes;
        this.registrados = registrados;
        this.observados = observados;
        this.cerrados = cerrados;
        this.soloPlazoVencido = soloPlazoVencido;
    }

    @NonNull
    public static CapasMapa todas() {
        return new CapasMapa(true, true, true, true, false);
    }

    /** ¿Se dibuja este asiento? Solo los que tienen ubicación de registro. */
    public boolean incluye(@NonNull AsientoEntity a, long ahora) {
        if (a.getLatRegistro() == null || a.getLonRegistro() == null) return false;
        EstadoAsiento estado = EstadoAsiento.desdeApi(a.getEstado());
        if (estado == null || estado == EstadoAsiento.BORRADOR) return false;
        if (soloPlazoVencido) {
            return ReglasAsiento.plazoVencido(estado, a.getFechaLimiteAbsolucion(), ahora);
        }
        switch (estado) {
            case REGISTRADO: return registrados;
            case OBSERVADO: return observados;
            case CERRADO: return cerrados;
            default: return false;
        }
    }

    @NonNull public CapasMapa conFrentes(boolean v) { return new CapasMapa(v, registrados, observados, cerrados, soloPlazoVencido); }
    @NonNull public CapasMapa conRegistrados(boolean v) { return new CapasMapa(frentes, v, observados, cerrados, soloPlazoVencido); }
    @NonNull public CapasMapa conObservados(boolean v) { return new CapasMapa(frentes, registrados, v, cerrados, soloPlazoVencido); }
    @NonNull public CapasMapa conCerrados(boolean v) { return new CapasMapa(frentes, registrados, observados, v, soloPlazoVencido); }
    @NonNull public CapasMapa conSoloPlazoVencido(boolean v) { return new CapasMapa(frentes, registrados, observados, cerrados, v); }
}
