// Inicio del panel: KPIs contractuales, obras asignadas y mapa general de frentes.
import { api } from "../api.js";
import { leafletDisponible, MapaObra } from "../mapa.js";
import * as sesion from "../sesion.js";
import { chipObra, html, indicadorRefresco, pintar, refrescoPeriodico } from "../ui.js";

const GRUPOS_KPI = [
    ["Requieren atención", [
        ["consultas_sin_absolver", "Consultas sin absolver", "--observado", true],
        ["plazos_vencidos", "Plazos vencidos", "--vencido", true],
        ["plazos_por_vencer_48h", "Plazos por vencer (48 h)", "--observado", true],
        ["incidencias_abiertas", "Incidencias abiertas", "--vencido", true],
    ]],
    ["Asientos", [
        ["asientos_registrados", "Registrados", "--registrado"],
        ["asientos_observados", "Observados", "--observado"],
        ["asientos_cerrados", "Cerrados", "--cerrado"],
        ["total_asientos", "Total de asientos", "--primario"],
    ]],
    ["Obras", [
        ["obras_en_ejecucion", "En ejecución", "--registrado"],
        ["obras_con_observaciones", "Con observaciones", "--observado"],
        ["obras_paralizadas", "Paralizadas", "--vencido"],
        ["obras_concluidas", "Concluidas", "--cerrado"],
    ]],
];

export function vistaObras(contenedor, _params, { navegar }) {
    const usuario = sesion.usuario();
    pintar(contenedor, html`
        <div class="cabecera">
            <div>
                <h1>${usuario.rol === "Administrador" ? "Todas las obras" : "Mis obras"}</h1>
                <p>Indicadores contractuales y estado de las obras en tiempo real.</p>
            </div>
            ${indicadorRefresco()}
        </div>
        <p class="error" role="alert" data-error hidden></p>
        <section data-kpis><p class="cargando">Cargando indicadores…</p></section>
        <section class="seccion">
            <h2>Obras</h2>
            <div class="obras" data-obras></div>
        </section>
        <section class="seccion">
            <h2>Mapa general de frentes</h2>
            <div class="mapa" data-mapa></div>
            <div class="leyenda"><span><i class="circulo"></i>Geocerca del frente (centro y radio)</span></div>
        </section>`);

    const $ = (s) => contenedor.querySelector(s);
    const error = $("[data-error]");
    let mapa = null;
    if (leafletDisponible()) {
        mapa = new MapaObra($("[data-mapa]"), { alElegirObra: (id) => navegar(`/obras/${id}`) });
    } else {
        pintar($("[data-mapa]"), html`<p class="vacio">No se pudo cargar el mapa (sin acceso a unpkg.com).</p>`);
    }

    async function cargar() {
        const [kpis, obras] = await Promise.all([
            api("/supervision/kpis-contractuales"),
            api("/obras"),
        ]).catch((e) => {
            error.textContent = e.message;
            error.hidden = false;
            throw e;
        });
        error.hidden = true;
        pintarKpis(kpis.data);
        pintarObras(obras.data);
        if (mapa) {
            const porId = new Map(obras.data.map((o) => [o.id, o]));
            mapa.frentes(obras.data.flatMap((o) => o.frentes || []), (f) => porId.get(f.id_obra));
            mapa.encuadrar();
        }
    }

    function pintarKpis(k) {
        pintar($("[data-kpis]"), GRUPOS_KPI.map(([titulo, items]) => html`
            <div class="grupo-kpi">
                <h3>${titulo}</h3>
                <div class="kpis">
                    ${items.map(([clave, etiqueta, color, alerta]) => html`
                        <div class="kpi ${alerta && k[clave] > 0 ? "alerta" : ""}" style="--c: var(${color})">
                            <div class="valor">${k[clave] ?? 0}</div>
                            <div class="etiqueta">${etiqueta}</div>
                        </div>`)}
                </div>
            </div>`));
    }

    function pintarObras(obras) {
        if (!obras.length) {
            pintar($("[data-obras]"), html`<p class="vacio">No tienes obras asignadas.</p>`);
            return;
        }
        pintar($("[data-obras]"), obras.map((o) => {
            const r = o.resumen || {};
            return html`
            <a class="obra tarjeta" href="/obras/${o.id}" data-link>
                <div style="display:flex;justify-content:space-between;gap:8px;align-items:center">
                    <span class="codigo">${o.codigo_contrato}</span>${chipObra(o.estado)}
                </div>
                <h3>${o.nombre}</h3>
                <dl class="datos">
                    <dt>Residente</dt><dd>${o.residente_nombre || "Sin asignar"}</dd>
                    <dt>Supervisor</dt><dd>${o.supervisor_nombre || "Sin asignar"}</dd>
                    <dt>Frentes</dt><dd>${(o.frentes || []).length} · plazo de absolución ${o.plazo_absolucion_dias} días</dd>
                </dl>
                <div class="contadores">
                    <span class="chip c-registrado">${r.registrados ?? 0} registrados</span>
                    <span class="chip c-observado">${r.observados ?? 0} observados</span>
                    <span class="chip c-cerrado">${r.cerrados ?? 0} cerrados</span>
                    ${r.consultas_sin_absolver ? html`<span class="chip c-observado">${r.consultas_sin_absolver} sin absolver</span>` : ""}
                    ${r.plazo_vencido ? html`<span class="chip lleno c-vencido">${r.plazo_vencido} plazo vencido</span>` : ""}
                    ${r.incidencias_abiertas ? html`<span class="chip c-vencido">${r.incidencias_abiertas} incidencias abiertas</span>` : ""}
                </div>
            </a>`;
        }));
    }

    const refresco = refrescoPeriodico(cargar, { segundos: 30, indicador: $("[data-refresco]") });
    refresco.primera();

    return () => {
        refresco.detener();
        if (mapa) mapa.destruir();
    };
}
