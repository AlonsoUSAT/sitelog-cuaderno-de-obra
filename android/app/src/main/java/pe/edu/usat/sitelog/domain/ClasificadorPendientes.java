package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.local.relation.PendienteConObra;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.model.TipoAsiento;

/**
 * Decide qué asientos abiertos van en la pestaña «Pendientes» y en qué sección, usando las mismas
 * reglas que muestran los botones del detalle ({@link ReglasAsiento}). Así lo que aparece aquí
 * coincide con lo que el usuario puede hacer al abrir el asiento.
 *
 * <p>«Plazo vencido» es un indicador calculado, no un estado (sección 5.1): un asiento vencido
 * aparece una sola vez, en su propia sección, sin importar quién deba actuar.</p>
 */
public final class ClasificadorPendientes {

    private ClasificadorPendientes() {
    }

    /** Secciones en el orden en que se muestran. */
    public enum Seccion {
        VENCIDOS(R.string.pendientes_seccion_vencidos),
        SUBSANAR(R.string.pendientes_seccion_subsanar),
        ABSOLVER(R.string.pendientes_seccion_absolver),
        CONFORMIDAD(R.string.pendientes_seccion_conformidad);

        @StringRes
        public final int titulo;

        Seccion(@StringRes int titulo) {
            this.titulo = titulo;
        }
    }

    public static final class Grupo {
        @NonNull public final Seccion seccion;
        @NonNull public final List<PendienteConObra> asientos;

        Grupo(@NonNull Seccion seccion, @NonNull List<PendienteConObra> asientos) {
            this.seccion = seccion;
            this.asientos = asientos;
        }
    }

    /**
     * @param rol    rol de la sesión; el Administrador ve lo que espera al Supervisor (no actúa)
     * @param userId usuario de la sesión (para saber si es autor y puede subsanar)
     */
    @NonNull
    public static List<Grupo> clasificar(@Nullable List<PendienteConObra> abiertos, @Nullable Rol rol,
                                         int userId, long ahora) {
        if (abiertos == null || rol == null) return Collections.emptyList();
        Rol rolEfectivo = rol == Rol.ADMINISTRADOR ? Rol.SUPERVISOR : rol;

        // Asientos observados que ya tienen una subsanación enviada: ahora esperan al Supervisor.
        Set<Integer> subsanados = new HashSet<>();
        for (PendienteConObra p : abiertos) {
            Integer ref = p.asiento.getIdAsientoReferencia();
            if (ref != null && !p.asiento.esBorrador()) subsanados.add(ref);
        }

        Map<Seccion, List<PendienteConObra>> porSeccion = new EnumMap<>(Seccion.class);
        for (PendienteConObra p : abiertos) {
            Seccion s = seccionDe(p, rolEfectivo, userId, ahora, subsanados);
            if (s == null) continue;
            List<PendienteConObra> lista = porSeccion.get(s);
            if (lista == null) {
                lista = new ArrayList<>();
                porSeccion.put(s, lista);
            }
            lista.add(p);
        }

        List<Grupo> grupos = new ArrayList<>();
        for (Seccion s : Seccion.values()) {
            List<PendienteConObra> lista = porSeccion.get(s);
            if (lista == null || lista.isEmpty()) continue;
            Collections.sort(lista, ORDEN);
            grupos.add(new Grupo(s, lista));
        }
        return grupos;
    }

    /** Total de asientos en la pestaña (número del badge). */
    public static int contar(@NonNull List<Grupo> grupos) {
        int total = 0;
        for (Grupo g : grupos) total += g.asientos.size();
        return total;
    }

    @Nullable
    private static Seccion seccionDe(@NonNull PendienteConObra p, @NonNull Rol rol, int userId, long ahora,
                                     @NonNull Set<Integer> subsanados) {
        EstadoAsiento estado = p.getEstado();
        if (ReglasAsiento.plazoVencido(estado, p.asiento.getFechaLimiteAbsolucion(), ahora)) {
            return Seccion.VENCIDOS;
        }
        TipoAsiento tipo = TipoAsiento.desdeApi(p.asiento.getTipo());
        boolean esAutor = p.asiento.getIdUsuario() == userId;
        List<AccionAsiento> acciones = ReglasAsiento.accionesDisponibles(rol, estado, tipo, esAutor);
        boolean yaSubsanado = p.tieneSubsanacion
                || (p.asiento.getIdServidor() != null && subsanados.contains(p.asiento.getIdServidor()));
        if (acciones.contains(AccionAsiento.SUBSANAR) && !yaSubsanado) return Seccion.SUBSANAR;
        boolean esperaSubsanacion = estado == EstadoAsiento.OBSERVADO && !yaSubsanado;
        if (acciones.contains(AccionAsiento.ABSOLVER) && !esperaSubsanacion) return Seccion.ABSOLVER;
        if (acciones.contains(AccionAsiento.CONFORMIDAD)) return Seccion.CONFORMIDAD;
        return null;
    }

    /** Primero el plazo más próximo (o más vencido); sin plazo, por correlativo. */
    private static final Comparator<PendienteConObra> ORDEN = (x, y) -> {
        Long fx = x.asiento.getFechaLimiteAbsolucion();
        Long fy = y.asiento.getFechaLimiteAbsolucion();
        if (fx != null && fy != null && !fx.equals(fy)) return Long.compare(fx, fy);
        if (fx != null && fy == null) return -1;
        if (fx == null && fy != null) return 1;
        Integer nx = x.asiento.getNumeroCorrelativo();
        Integer ny = y.asiento.getNumeroCorrelativo();
        return Integer.compare(ny != null ? ny : 0, nx != null ? nx : 0);
    };
}
