package pe.edu.usat.sitelog.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.model.TipoAsiento;

/**
 * Refleja en la app la tabla de transiciones de la sección 5.2 para mostrar u ocultar botones.
 * La autoridad es el servidor: vuelve a validar todo y responde 409 si la transición no procede.
 */
public final class ReglasAsiento {

    private ReglasAsiento() {
    }

    /** Tipos que el rol puede redactar; vacío para el Administrador. */
    @NonNull
    public static List<TipoAsiento> tiposPermitidos(@Nullable Rol rol) {
        List<TipoAsiento> tipos = new ArrayList<>();
        for (TipoAsiento tipo : TipoAsiento.values()) {
            if (tipo.puedeSerCreadoPor(rol)) tipos.add(tipo);
        }
        return tipos;
    }

    /**
     * Un asiento OBSERVADO solo se puede absolver cuando el Residente ya registró su subsanación
     * (un asiento REGISTRADO o CERRADO que lo referencia). Recibe los estados de los asientos vinculados.
     */
    public static boolean tieneSubsanacion(@Nullable List<String> estadosVinculados) {
        if (estadosVinculados == null) return false;
        for (String e : estadosVinculados) {
            if (EstadoAsiento.REGISTRADO.name().equals(e) || EstadoAsiento.CERRADO.name().equals(e)) return true;
        }
        return false;
    }

    public static boolean puedeRedactar(@Nullable Rol rol) {
        return !tiposPermitidos(rol).isEmpty();
    }

    /** «Plazo vencido» es un indicador calculado, nunca un estado (sección 5.1). */
    public static boolean plazoVencido(@Nullable EstadoAsiento estado, @Nullable Long fechaLimite, long ahora) {
        return fechaLimite != null && fechaLimite < ahora
                && (estado == EstadoAsiento.REGISTRADO || estado == EstadoAsiento.OBSERVADO);
    }

    /**
     * Acciones disponibles para el usuario actual.
     *
     * @param esAutor si el usuario actual redactó el asiento
     */
    @NonNull
    public static List<AccionAsiento> accionesDisponibles(@Nullable Rol rol, @Nullable EstadoAsiento estado,
                                                          @Nullable TipoAsiento tipo, boolean esAutor) {
        if (rol == null || estado == null || tipo == null) return Collections.emptyList();
        List<AccionAsiento> acciones = new ArrayList<>();

        boolean deResidente = tipo == TipoAsiento.CONSULTA || tipo == TipoAsiento.NOTIFICACION
                || tipo == TipoAsiento.SOLICITUD_MODIFICACION;
        boolean conPlazo = tipo == TipoAsiento.CONSULTA || tipo == TipoAsiento.SOLICITUD_MODIFICACION;

        if (rol == Rol.SUPERVISOR) {
            if (estado == EstadoAsiento.REGISTRADO && deResidente) acciones.add(AccionAsiento.OBSERVAR);
            // Un OBSERVADO (de cualquier tipo observable) se cierra por absolución tras su subsanación;
            // un REGISTRADO solo si es Consulta o Solicitud de modificación.
            if ((estado == EstadoAsiento.REGISTRADO && conPlazo) || estado == EstadoAsiento.OBSERVADO) {
                acciones.add(AccionAsiento.ABSOLVER);
            }
            if (estado == EstadoAsiento.REGISTRADO && tipo == TipoAsiento.NOTIFICACION) {
                acciones.add(AccionAsiento.CONFORMIDAD);
            }
        } else if (rol == Rol.RESIDENTE) {
            if (estado == EstadoAsiento.REGISTRADO && tipo == TipoAsiento.INSTRUCCION) {
                acciones.add(AccionAsiento.CONFORMIDAD);
            }
            if (estado == EstadoAsiento.OBSERVADO && esAutor) acciones.add(AccionAsiento.SUBSANAR);
            // Las incidencias no se admiten sobre un asiento CERRADO (409 en el servidor).
            if (estado == EstadoAsiento.REGISTRADO || estado == EstadoAsiento.OBSERVADO) {
                acciones.add(0, AccionAsiento.REPORTAR_INCIDENCIA);
            }
        }
        return acciones;
    }
}
