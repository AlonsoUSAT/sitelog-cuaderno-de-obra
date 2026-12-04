// Detalle de una obra: resumen, mapa (geocercas + asientos por estado), asientos e incidencias.
import { api, ApiError } from "../api.js";
import { leafletDisponible, MapaObra } from "../mapa.js";
import {
    chipEstado, chipIncidencia, chipObra, ESTADOS_ASIENTO, ESTADOS_INCIDENCIA, fecha, fechaHora, html,
    indicadores, indicadorRefresco, numeroAsiento, pintar, refrescoPeriodico, TIPOS_ASIENTO,
} from "../ui.js";
import { abrirAsiento, abrirDocumento, abrirIncidencia } from "./detalle.js";

export function vistaObra(contenedor, { id }) {
    pintar(contenedor, html`
        <div class="migas"><a href="/" data-link>← Obras</a></div>
        <div class="cabecera">
            <div data-encabezado><h1>Cargando obra…</h1></div>
            <div class="acciones" style="flex-direction:column;align-items:flex-end">
                ${indicadorRefresco()}
                <button type="button" class="boton secundario pequeno" data-reporte>Reporte de la obra (imprimir / PDF)</button>
            </div>
        </div>
        <p class="error" role="alert" data-error hidden></p>
        <div data-resumen></div>
        <section class="seccion">
            <h2>Mapa de la obra</h2>
            <div class="mapa" data-mapa></div>
            <div class="leyenda">
                <span><i class="circulo"></i>Geocerca del frente</span>
                <span><i style="--c:var(--registrado)"></i>Registrado</span>
                <span><i style="--c:var(--observado)"></i>Observado</span>
                <span><i style="--c:var(--cerrado)"></i>Cerrado</span>
                <span><i style="--c:var(--vencido)"></i>Plazo vencido</span>
            </div>
        </section>
        <section class="seccion">
            <div class="pestanas" role="tablist">
                <button type="button" role="tab" aria-selected="true" data-tab="asientos">Asientos <span data-n-asientos></span></button>
                <button type="button" role="tab" aria-selected="false" data-tab="incidencias">Incidencias <span data-n-incidencias></span></button>
            </div>
            <div data-panel="asientos">
                <form class="filtros" data-filtros>
                    <input type="search" name="texto" placeholder="Buscar por título, autor o N.º" aria-label="Buscar">
                    <select name="estado" aria-label="Estado">
                        <option value="">Todos los estados</option>
                        ${Object.entries(ESTADOS_ASIENTO).filter(([k]) => k !== "BORRADOR")
                            .map(([k, e]) => html`<option value="${k}">${e.texto}</option>`)}
                    </select>
                    <select name="tipo" aria-label="Tipo">
                        <option value="">Todos los tipos</option>
                        ${TIPOS_ASIENTO.map((t) => html`<option>${t}</option>`)}
                    </select>
                    <label class="check"><input type="checkbox" name="vencido"> Solo plazo vencido</label>
                    <label class="check"><input type="checkbox" name="sinAbsolver"> Solo sin absolver</label>
                </form>
                <div class="tabla-envoltura">
                    <table>
                        <thead><tr><th>N.º</th><th>Asiento</th><th>Estado</th><th class="ocultar-movil">Frente</th><th>Registro</th><th class="ocultar-movil">Límite</th></tr></thead>
                        <tbody data-asientos><tr><td colspan="6" class="cargando">Cargando…</td></tr></tbody>
                    </table>
                </div>
            </div>
            <div data-panel="incidencias" hidden>
                <div class="tabla-envoltura">
                    <table>
                        <thead><tr><th>Incidencia</th><th>Estado</th><th>Asiento</th><th class="ocultar-movil">Reportada</th><th>Fotos</th></tr></thead>
                        <tbody data-incidencias><tr><td colspan="5" class="cargando">Cargando…</td></tr></tbody>
                    </table>
                </div>
            </div>
        </section>`);

    const $ = (s) => contenedor.querySelector(s);
    const error = $("[data-error]");
    const filtros = $("[data-filtros]");
    let asientos = [];
    let incidencias = [];
    let numeros = new Map(); // id del asiento → «N.º 3 · Consulta»

    const mapa = leafletDisponible()
        ? new MapaObra($("[data-mapa]"), { alElegirAsiento: (idAsiento) => abrirAsiento(idAsiento, { numeros }) })
        : null;
    if (!mapa) pintar($("[data-mapa]"), html`<p class="vacio">No se pudo cargar el mapa (sin acceso a unpkg.com).</p>`);

    // Pestañas
    contenedor.querySelectorAll("[data-tab]").forEach((b) => b.addEventListener("click", () => {
        contenedor.querySelectorAll("[data-tab]").forEach((x) => x.setAttribute("aria-selected", String(x === b)));
        contenedor.querySelectorAll("[data-panel]").forEach((p) => { p.hidden = p.dataset.panel !== b.dataset.tab; });
    }));

    // Sección 4: el Administrador (y el Supervisor) emiten el reporte imprimible de la obra.
    const botonReporte = $("[data-reporte]");
    botonReporte.addEventListener("click", () => abrirDocumento(`/obras/${id}/reporte`, botonReporte));

    filtros.addEventListener("input", pintarAsientos);
    filtros.addEventListener("submit", (e) => e.preventDefault());

    $("[data-asientos]").addEventListener("click", (e) => {
        const fila = e.target.closest("tr[data-id]");
        if (fila) abrirAsiento(Number(fila.dataset.id), { numeros });
    });
    $("[data-incidencias]").addEventListener("click", (e) => {
        const fila = e.target.closest("tr[data-id]");
        if (fila) abrirIncidencia(Number(fila.dataset.id), { numeros });
    });
    // Accesible con teclado: Enter sobre una fila abre su detalle.
    contenedor.addEventListener("keydown", (e) => {
        if (e.key === "Enter" && e.target.matches("tr[data-id]")) e.target.click();
    });

    async function cargar() {
        let obra;
        try {
            const [ro, ra, ri] = await Promise.all([
                api(`/obras/${id}`),
                api(`/obras/${id}/asientos`),
                api(`/incidencias?id_obra=${encodeURIComponent(id)}`),
            ]);
            obra = ro.data;
            asientos = ra.data || [];
            incidencias = ri.data || [];
        } catch (e) {
            error.textContent = e instanceof ApiError && e.status === 404
                ? "La obra no existe."
                : e.message;
            error.hidden = false;
            throw e;
        }
        error.hidden = true;
        numeros = new Map(asientos.map((a) => [a.id, `${numeroAsiento(a.numero_correlativo)} · ${a.tipo}`]));

        document.title = `${obra.codigo_contrato} · SiteLog Panel`;
        pintar($("[data-encabezado]"), html`
            <div class="acciones" style="align-items:center">
                <span class="codigo" style="color:var(--primario)">${obra.codigo_contrato}</span>${chipObra(obra.estado)}
            </div>
            <h1 style="margin-top:4px">${obra.nombre}</h1>
            <p>Residente: ${obra.residente_nombre || "Sin asignar"} · Supervisor: ${obra.supervisor_nombre || "Sin asignar"}
               · Plazo de absolución: ${obra.plazo_absolucion_dias} días</p>`);

        const r = obra.resumen || {};
        pintar($("[data-resumen]"), html`<div class="kpis">
            ${[["registrados", "Registrados", "--registrado"], ["observados", "Observados", "--observado"],
               ["cerrados", "Cerrados", "--cerrado"], ["consultas_sin_absolver", "Sin absolver", "--observado", true],
               ["plazo_vencido", "Plazo vencido", "--vencido", true], ["incidencias_abiertas", "Incidencias abiertas", "--vencido", true],
               ["total_asientos", "Total de asientos", "--primario"]]
                .map(([k, t, c, alerta]) => html`<div class="kpi ${alerta && r[k] > 0 ? "alerta" : ""}" style="--c:var(${c})">
                    <div class="valor">${r[k] ?? 0}</div><div class="etiqueta">${t}</div></div>`)}
            <div class="kpi" style="--c:var(--primario)"><div class="valor">${(obra.frentes || []).length}</div><div class="etiqueta">Frentes con geocerca</div></div>
        </div>`);

        if (mapa) {
            mapa.frentes(obra.frentes || []);
            mapa.asientos(asientos);
            mapa.encuadrar();
        }
        $("[data-n-asientos]").textContent = `(${asientos.length})`;
        $("[data-n-incidencias]").textContent = `(${incidencias.length})`;
        pintarAsientos();
        pintarIncidencias();
    }

    function pintarAsientos() {
        const f = Object.fromEntries(new FormData(filtros));
        const texto = (f.texto || "").trim().toLowerCase();
        const lista = asientos.filter((a) =>
            (!f.estado || a.estado === f.estado)
            && (!f.tipo || a.tipo === f.tipo)
            && (!f.vencido || a.plazo_vencido)
            && (!f.sinAbsolver || a.consulta_sin_absolver)
            && (!texto || [a.titulo, a.usuario_nombre, a.frente_nombre, String(a.numero_correlativo)]
                .some((v) => (v || "").toLowerCase().includes(texto))));
        const cuerpo = $("[data-asientos]");
        if (!lista.length) {
            pintar(cuerpo, html`<tr><td colspan="6" class="vacio">${asientos.length ? "Ningún asiento coincide con los filtros." : "La obra aún no tiene asientos."}</td></tr>`);
            return;
        }
        pintar(cuerpo, lista.map((a) => html`
            <tr data-id="${a.id}" tabindex="0">
                <td class="num">${numeroAsiento(a.numero_correlativo)}</td>
                <td><strong>${a.titulo}</strong><span class="sub">${a.tipo} · ${a.usuario_nombre}</span></td>
                <td>${chipEstado(a.estado)}${indicadores(a)}</td>
                <td class="ocultar-movil">${a.frente_nombre || "—"}</td>
                <td>${fechaHora(a.fecha_registro)}</td>
                <td class="ocultar-movil">${a.fecha_limite_absolucion ? fecha(a.fecha_limite_absolucion) : "—"}</td>
            </tr>`));
    }

    function pintarIncidencias() {
        const cuerpo = $("[data-incidencias]");
        if (!incidencias.length) {
            pintar(cuerpo, html`<tr><td colspan="5" class="vacio">La obra no tiene incidencias.</td></tr>`);
            return;
        }
        const orden = Object.keys(ESTADOS_INCIDENCIA);
        const lista = [...incidencias].sort((x, y) => orden.indexOf(x.estado) - orden.indexOf(y.estado));
        pintar(cuerpo, lista.map((i) => html`
            <tr data-id="${i.id}" tabindex="0">
                <td><strong>${i.tipo_incidencia}</strong><span class="sub">${i.descripcion}</span></td>
                <td>${chipIncidencia(i.estado)}</td>
                <td>${numeros.get(i.id_asiento) || `asiento ${i.id_asiento}`}</td>
                <td class="ocultar-movil">${fechaHora(i.fecha_registro)}<span class="sub">${i.usuario_nombre}</span></td>
                <td>${(i.evidencias || []).length || "—"}</td>
            </tr>`));
    }

    const refresco = refrescoPeriodico(cargar, { segundos: 30, indicador: $("[data-refresco]") });
    refresco.primera();

    return () => {
        refresco.detener();
        if (mapa) mapa.destruir();
    };
}
