package pe.edu.usat.sitelog.domain;

import androidx.annotation.StringRes;

import pe.edu.usat.sitelog.R;

/** Acciones que la app puede ofrecer sobre un asiento (sección 5.2). */
public enum AccionAsiento {

    /** REGISTRADO → OBSERVADO (Supervisor; comentario obligatorio). */
    OBSERVAR(R.string.accion_observar, R.string.accion_observar_hint, true),
    /** REGISTRADO/OBSERVADO → CERRADO con absolución (Supervisor; respuesta obligatoria). */
    ABSOLVER(R.string.accion_absolver, R.string.accion_absolver_hint, true),
    /** REGISTRADO → CERRADO con conformidad (contraparte; comentario opcional). */
    CONFORMIDAD(R.string.accion_conformidad, R.string.accion_conformidad_hint, false),
    /** Nuevo asiento del Residente que referencia a un asiento suyo OBSERVADO. */
    SUBSANAR(R.string.accion_subsanar, 0, false),
    /** Incidencia técnica con evidencia sobre un asiento REGISTRADO u OBSERVADO (Residente, Módulo 4). */
    REPORTAR_INCIDENCIA(R.string.accion_reportar_incidencia, 0, false);

    @StringRes public final int titulo;
    @StringRes public final int hint;
    /** Si el texto del diálogo es obligatorio. */
    public final boolean textoObligatorio;

    AccionAsiento(@StringRes int titulo, @StringRes int hint, boolean textoObligatorio) {
        this.titulo = titulo;
        this.hint = hint;
        this.textoObligatorio = textoObligatorio;
    }
}
