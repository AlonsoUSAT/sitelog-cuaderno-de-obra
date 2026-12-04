// Utilidades de interfaz: HTML seguro, fechas, etiquetas de estado, diálogo y refresco periódico.

/* ------------------------------------------------------------------ HTML seguro */

class HtmlSeguro {
    constructor(texto) { this.texto = texto; }
    toString() { return this.texto; }
}

const ESCAPES = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };

export function escapar(valor) {
    return String(valor).replace(/[&<>"']/g, (c) => ESCAPES[c]);
}

function interpolar(valor) {
    if (valor == null || valor === false) return "";
    if (valor instanceof HtmlSeguro) return valor.texto;
    if (Array.isArray(valor)) return valor.map(interpolar).join("");
    return escapar(valor);
}

/**
 * Plantilla que escapa todo lo interpolado (los textos vienen de la API y los escriben usuarios):
 * html`<p>${asiento.titulo}</p>` nunca inyecta HTML. Las plantillas anidadas se respetan.
 */
export function html(partes, ...valores) {
    let salida = partes[0];
    valores.forEach((v, i) => { salida += interpolar(v) + partes[i + 1]; });
    return new HtmlSeguro(salida);
}

export function pintar(elemento, contenido) {
    elemento.innerHTML = interpolar(contenido);
}

/* ------------------------------------------------------------------ fechas */

const ZONA = "America/Lima";
const fmtFechaHora = new Intl.DateTimeFormat("es-PE", { dateStyle: "medium", timeStyle: "short", timeZone: ZONA });
const fmtFecha = new Intl.DateTimeFormat("es-PE", { dateStyle: "medium", timeZone: ZONA });
const fmtHora = new Intl.DateTimeFormat("es-PE", { timeStyle: "medium", timeZone: ZONA });

/** La API envía ISO 8601 en UTC; sin zona se asume UTC (así lo guarda MySQL). */
export function aFecha(iso) {
    if (!iso) return null;
    const conZona = /([zZ]|[+-]\d{2}:?\d{2})$/.test(iso) ? iso : `${iso}Z`;
    const d = new Date(conZona);
    return Number.isNaN(d.getTime()) ? null : d;
}

export function fechaHora(iso) {
    const d = aFecha(iso);
    return d ? fmtFechaHora.format(d) : "—";
}

export function fecha(iso) {
    const d = aFecha(iso);
    return d ? fmtFecha.format(d) : "—";
}

export function hora(d) {
    return fmtHora.format(d);
}

/* ------------------------------------------------------------------ estados (sección 5.4) */

export const ESTADOS_ASIENTO = {
    BORRADOR: { texto: "Borrador", clase: "c-borrador", color: "#616161" },
    REGISTRADO: { texto: "Registrado", clase: "c-registrado", color: "#1D63B8" },
    OBSERVADO: { texto: "Observado", clase: "c-observado", color: "#B45309" },
    CERRADO: { texto: "Cerrado", clase: "c-cerrado", color: "#2E7D32" },
};
export const COLOR_VENCIDO = "#C62828";
/** Naranja tostado de la marca (bordes de geocercas: 3:1 sobre el mapa). */
export const COLOR_MARCA = "#A8461A";

/** Logo de SiteLog (rascacielos en construcción). Las líneas usan currentColor: sirve en claro y oscuro. */
export const LOGO_SVG = new HtmlSeguro(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96" aria-hidden="true" focusable="false"><path d="M10,86.0h76v3h-76z" fill="currentColor"/><path d="M30.0,79.8h28.0v6.2h-28.0zM33.0,81.39999999999999h5v3.2h-5zM41.5,81.39999999999999h5v3.2h-5zM50.0,81.39999999999999h5v3.2h-5z" fill="#F28C5B" fill-rule="evenodd"/><path d="M30.0,72.8h28.0v6.2h-28.0zM33.0,74.39999999999999h5v3.2h-5zM41.5,74.39999999999999h5v3.2h-5zM50.0,74.39999999999999h5v3.2h-5z" fill="#F28C5B" fill-rule="evenodd"/><path d="M30.0,65.8h28.0v6.2h-28.0zM33.0,67.39999999999999h5v3.2h-5zM41.5,67.39999999999999h5v3.2h-5zM50.0,67.39999999999999h5v3.2h-5z" fill="#F28C5B" fill-rule="evenodd"/><path d="M30.0,58.8h28.0v6.2h-28.0zM33.0,60.4h5v3.2h-5zM41.5,60.4h5v3.2h-5zM50.0,60.4h5v3.2h-5z" fill="#F28C5B" fill-rule="evenodd"/><path d="M30.0,51.8h28.0v6.2h-28.0zM33.0,53.4h5v3.2h-5zM41.5,53.4h5v3.2h-5zM50.0,53.4h5v3.2h-5z" fill="#F28C5B" fill-rule="evenodd"/><path d="M30.0,44.8h28.0v6.2h-28.0zM33.0,46.4h5v3.2h-5zM41.5,46.4h5v3.2h-5zM50.0,46.4h5v3.2h-5z" fill="#F28C5B" fill-rule="evenodd"/><path d="M30.0,37.8h28.0v6.2h-28.0zM33.0,39.4h5v3.2h-5zM41.5,39.4h5v3.2h-5zM50.0,39.4h5v3.2h-5z" fill="#F28C5B" fill-rule="evenodd"/><path d="M30.0,30.8h3v6.2h-3z M55.0,30.8h3v6.2h-3z M41.0,32.8h3v4.2h-3z M30.0,30.8h28.0v1.6h-28.0z" fill="#F28C5B" fill-rule="evenodd"/><g><path d="M66,14h4v72.0h-4z" fill="#F7C948"/><path d="M66,20L70,26L66,32L70,38L66,44L70,50L66,56L70,62L66,68L70,74L66,80L70,86" fill="none" stroke="currentColor" stroke-width="0.8"/><path d="M22,12h58v3.5h-58z M66,12L68,5L70,12z" fill="#F7C948"/><path d="M68,5L24,12 M68,5L79,12" fill="none" stroke="currentColor" stroke-width="0.7"/><path d="M73,15.5h7v5h-7z M61.5,15.5h4.5v4h-4.5z M36.5,15.5h4v2h-4z" fill="currentColor"/></g><g transform="translate(0 0)"><path d="M38.5,17.5V22" fill="none" stroke="currentColor" stroke-width="0.8"/><path d="M36,22h5v3h-5z" fill="currentColor"/><path d="M38.5,25L32,27.2 M38.5,25L45,27.2" fill="none" stroke="currentColor" stroke-width="0.6"/><path d="M30.5,27.2h16v1.8h-16z" fill="#F7C948"/></g></svg>`);

export const ESTADOS_INCIDENCIA = {
    ABIERTA: { texto: "Abierta", clase: "c-vencido" },
    EN_ATENCION: { texto: "En atención", clase: "c-atencion" },
    RESUELTA: { texto: "Resuelta", clase: "c-cerrado" },
};

export const ESTADOS_OBRA = {
    "En ejecución": "c-registrado",
    "Con observaciones": "c-observado",
    "Paralizada": "c-vencido",
    "Concluida": "c-cerrado",
};

export const TIPOS_ASIENTO = ["Consulta", "Notificación", "Instrucción", "Solicitud de modificación"];

export const TIPOS_RESPUESTA = {
    OBSERVACION: "Observación",
    ABSOLUCION: "Absolución",
    CONFORMIDAD: "Conformidad",
    SUBSANACION: "Subsanación",
};

export function chipEstado(estado) {
    const e = ESTADOS_ASIENTO[estado] || { texto: estado || "—", clase: "c-neutro" };
    return html`<span class="chip ${e.clase}">${e.texto}</span>`;
}

export function chipIncidencia(estado) {
    const e = ESTADOS_INCIDENCIA[estado] || { texto: estado || "—", clase: "c-neutro" };
    return html`<span class="chip ${e.clase}">${e.texto}</span>`;
}

export function chipObra(estado) {
    return html`<span class="chip ${ESTADOS_OBRA[estado] || "c-neutro"}">${estado || "—"}</span>`;
}

/** «Plazo vencido» y «Sin absolver» son indicadores, nunca estados del asiento. */
export function indicadores(a) {
    return html`${a.plazo_vencido ? html` <span class="chip lleno c-vencido">Plazo vencido</span>` : ""}${
        !a.plazo_vencido && a.consulta_sin_absolver ? html` <span class="chip c-observado">Sin absolver</span>` : ""}`;
}

export function numeroAsiento(n) {
    return n != null ? `N.º ${n}` : "S/N";
}

export function tipoRespuesta(t) {
    return TIPOS_RESPUESTA[t] || t || "—";
}

export function metros(m) {
    if (m == null) return "—";
    return m >= 1000 ? `${(m / 1000).toFixed(2)} km` : `${Math.round(m)} m`;
}

export function bytes(n) {
    if (n == null) return "";
    if (n < 1024) return `${n} B`;
    return n >= 1048576 ? `${(n / 1048576).toFixed(1)} MB` : `${Math.round(n / 1024)} KB`;
}

/* ------------------------------------------------------------------ aviso y diálogo */

let temporizadorAviso = null;

export function aviso(texto) {
    const el = document.getElementById("aviso");
    el.textContent = texto;
    el.hidden = false;
    clearTimeout(temporizadorAviso);
    temporizadorAviso = setTimeout(() => { el.hidden = true; }, 4000);
}

const dialogo = document.getElementById("dialogo");
const alCerrarDialogo = [];

dialogo.addEventListener("click", (e) => {
    // Clic en el fondo (fuera del contenido) o en el botón ✕ cierra el diálogo.
    if (e.target === dialogo || e.target.closest("[data-cerrar]")) dialogo.close();
});
dialogo.addEventListener("close", () => {
    while (alCerrarDialogo.length) alCerrarDialogo.pop()();
    document.getElementById("dialogo-cuerpo").innerHTML = "";
});

/** Abre el diálogo de detalle. Devuelve el contenedor del cuerpo. */
export function abrirDialogo(titulo, contenido, { alCerrar } = {}) {
    document.getElementById("dialogo-titulo").textContent = titulo;
    const cuerpo = document.getElementById("dialogo-cuerpo");
    pintar(cuerpo, contenido);
    if (alCerrar) alCerrarDialogo.push(alCerrar);
    if (!dialogo.open) dialogo.showModal();
    cuerpo.scrollTop = 0;
    return cuerpo;
}

export function cerrarDialogo() {
    if (dialogo.open) dialogo.close();
}

/* ------------------------------------------------------------------ refresco periódico */

/**
 * Ejecuta `cargar` cada `segundos` sin recargar la página (R5: «actualización periódica»).
 * Se pausa con la pestaña oculta y se reanuda al volver. `indicador` muestra la última hora.
 */
export function refrescoPeriodico(cargar, { segundos = 30, indicador } = {}) {
    let temporizador = null;
    let enCurso = false;
    let detenido = false;

    function mostrar(estado, texto) {
        if (!indicador) return;
        indicador.classList.toggle("con-error", estado === "error");
        indicador.classList.toggle("pausado", estado === "pausado");
        indicador.querySelector("[data-texto]").textContent = texto;
    }

    async function ejecutar() {
        if (detenido || enCurso) return;
        enCurso = true;
        clearTimeout(temporizador);
        try {
            await cargar();
            mostrar("ok", `Actualizado a las ${hora(new Date())} · cada ${segundos} s`);
        } catch (e) {
            if (e.name !== "AbortError") mostrar("error", `Sin actualizar: ${e.message}`);
        } finally {
            enCurso = false;
            if (!detenido && !document.hidden) temporizador = setTimeout(ejecutar, segundos * 1000);
        }
    }

    function alCambiarVisibilidad() {
        if (document.hidden) {
            clearTimeout(temporizador);
            mostrar("pausado", "Actualización en pausa (pestaña oculta)");
        } else {
            ejecutar();
        }
    }

    document.addEventListener("visibilitychange", alCambiarVisibilidad);
    if (indicador) {
        const boton = indicador.querySelector("[data-actualizar]");
        if (boton) boton.addEventListener("click", ejecutar);
    }

    return {
        primera: ejecutar,
        detener() {
            detenido = true;
            clearTimeout(temporizador);
            document.removeEventListener("visibilitychange", alCambiarVisibilidad);
        },
    };
}

export function indicadorRefresco() {
    return html`<div class="refresco" data-refresco>
        <span class="punto" aria-hidden="true"></span><span data-texto>Cargando…</span>
        <button type="button" class="boton secundario pequeno" data-actualizar>Actualizar ahora</button>
    </div>`;
}
