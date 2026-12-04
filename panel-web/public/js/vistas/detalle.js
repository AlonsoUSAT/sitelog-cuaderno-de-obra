// Diálogos de detalle: asiento (respuestas, historial, sello) e incidencia (evidencias con SHA-256).
import { api, apiArchivo } from "../api.js";
import {
    abrirDialogo, aviso, bytes, chipEstado, chipIncidencia, ESTADOS_ASIENTO, fechaHora, html,
    indicadores, metros, numeroAsiento, pintar, tipoRespuesta,
} from "../ui.js";

/** Las fotos están protegidas por JWT: se descargan como Blob y se muestran con una URL local. */
async function cargarFotos(cuerpo, urls) {
    for (const img of cuerpo.querySelectorAll("img[data-evidencia]")) {
        try {
            const blob = await apiArchivo(`/incidencias/evidencias/${img.dataset.evidencia}/archivo`);
            const url = URL.createObjectURL(blob);
            urls.push(url);
            img.src = url;
            img.addEventListener("click", () => window.open(url, "_blank", "noopener"));
        } catch (e) {
            img.alt = `No se pudo cargar la foto: ${e.message}`;
        }
    }
}

function fotos(evidencias) {
    if (!evidencias || !evidencias.length) return html`<p class="nota">Sin fotos.</p>`;
    return html`<div class="fotos">${evidencias.map((ev) => html`
        <figure class="foto">
            <img data-evidencia="${ev.id}" alt="Evidencia ${ev.id}">
            <figcaption>SHA-256: <span class="mono" title="${ev.hash_sha256}">${(ev.hash_sha256 || "").slice(0, 16)}…</span><br>
                ${bytes(ev.tamano_bytes)} · ${fechaHora(ev.fecha)}</figcaption>
        </figure>`)}</div>`;
}

function liberar(urls) {
    return () => urls.forEach((u) => URL.revokeObjectURL(u));
}

/* ------------------------------------------------------------------ asiento */

export async function abrirAsiento(id, { numeros } = {}) {
    const titulo = "Detalle del asiento";
    const cuerpo = abrirDialogo(titulo, html`<p class="cargando">Cargando asiento…</p>`);
    let a;
    let historial = [];
    try {
        const [ra, rh] = await Promise.all([api(`/asientos/${id}`), api(`/asientos/${id}/historial`)]);
        a = ra.data;
        historial = rh.data || [];
    } catch (e) {
        pintar(cuerpo, html`<p class="error">${e.message}</p>`);
        return;
    }

    const urls = [];
    document.getElementById("dialogo-titulo").textContent =
        `${numeroAsiento(a.numero_correlativo)} · ${a.tipo} — ${a.obra_codigo}`;
    pintar(cuerpo, html`
        <div class="bloque">
            <div class="acciones" style="align-items:center">${chipEstado(a.estado)}${indicadores(a)}</div>
            <h2 style="margin-top:10px">${a.titulo}</h2>
            <p class="texto" style="margin-top:6px">${a.descripcion}</p>
        </div>
        <div class="bloque">
            <h3>Datos del registro</h3>
            <dl class="datos">
                <dt>Autor</dt><dd>${a.usuario_nombre}</dd>
                <dt>Frente</dt><dd>${a.frente_nombre || "—"}</dd>
                <dt>Ubicación</dt><dd><span class="mono">${a.lat_registro?.toFixed(6)}, ${a.lon_registro?.toFixed(6)}</span> · precisión ${metros(a.precision_m)}</dd>
                <dt>Captura</dt><dd>${fechaHora(a.fecha_captura)}</dd>
                <dt>Registro</dt><dd>${fechaHora(a.fecha_registro)}</dd>
                ${a.fecha_limite_absolucion ? html`<dt>Límite de absolución</dt><dd>${fechaHora(a.fecha_limite_absolucion)}</dd>` : ""}
                ${a.id_asiento_referencia ? html`<dt>En respuesta a</dt><dd>${numeros?.get(a.id_asiento_referencia) ?? `asiento ${a.id_asiento_referencia}`}</dd>` : ""}
            </dl>
        </div>
        ${a.respuestas && a.respuestas.length ? html`
        <div class="bloque">
            <h3>Respuestas</h3>
            ${a.respuestas.map((r) => html`
                <div class="respuesta" style="--c:${r.tipo_respuesta === "OBSERVACION" ? "var(--observado)" : "var(--cerrado)"}">
                    <strong>${tipoRespuesta(r.tipo_respuesta)}</strong>
                    <span class="nota"> · ${r.usuario_nombre} · ${fechaHora(r.fecha_respuesta)}</span>
                    <p class="texto">${r.descripcion}</p>
                </div>`)}
        </div>` : ""}
        ${a.asientos_vinculados && a.asientos_vinculados.length ? html`
        <div class="bloque">
            <h3>Asientos vinculados</h3>
            <ul>${a.asientos_vinculados.map((v) => html`<li>${numeroAsiento(v.numero_correlativo)} · ${v.tipo} · ${v.titulo} ${chipEstado(v.estado)}</li>`)}</ul>
        </div>` : ""}
        ${a.incidencias && a.incidencias.length ? html`
        <div class="bloque">
            <h3>Incidencias</h3>
            ${a.incidencias.map((i) => html`
                <p><strong>${i.tipo_incidencia}</strong> ${chipIncidencia(i.estado)}<br>${i.descripcion}
                ${i.impacto_contractual ? html`<br><span class="nota">Impacto: ${i.impacto_contractual}</span>` : ""}</p>`)}
        </div>` : ""}
        <div class="bloque">
            <h3>Evidencias del asiento</h3>
            ${fotos(a.evidencias)}
        </div>
        <div class="bloque">
            <h3>Historial de estados</h3>
            ${historial.length ? html`<ol class="linea-tiempo">${historial.map((h) => html`
                <li style="--c:${(ESTADOS_ASIENTO[h.estado_nuevo] || {}).color || "var(--primario)"}">
                    <strong>${h.estado_anterior ? `${h.estado_anterior} → ` : ""}${h.estado_nuevo}</strong>
                    <div class="meta">${fechaHora(h.fecha)} · ${h.usuario_nombre || "Sistema"}</div>
                    ${h.comentario ? html`<div>${h.comentario}</div>` : ""}
                </li>`)}</ol>` : html`<p class="nota">Sin cambios registrados.</p>`}
        </div>
        ${a.estado === "CERRADO" && a.token_verificacion ? html`
        <div class="bloque tarjeta" style="background:var(--superficie-2)">
            <h3>Sello de integridad</h3>
            <dl class="datos">
                <dt>Formalizado</dt><dd>${fechaHora(a.fecha_formalizacion)} · ${tipoRespuesta(a.tipo_cierre)}</dd>
                <dt>Hash (16)</dt><dd><span class="hash16">${(a.hash_contenido || "").slice(0, 16)}</span></dd>
                <dt>Token</dt><dd class="mono">${a.token_verificacion}</dd>
            </dl>
            <div class="acciones" style="margin-top:12px">
                <a class="boton" href="/verificar/${encodeURIComponent(a.token_verificacion)}" target="_blank" rel="noopener">Verificar sello</a>
                <button type="button" class="boton secundario" data-ficha>Ver ficha con QR</button>
            </div>
        </div>` : ""}`);

    cargarFotos(cuerpo, urls);
    const ficha = cuerpo.querySelector("[data-ficha]");
    if (ficha) ficha.addEventListener("click", () => abrirDocumento(`/asientos/${a.id}/ficha`, ficha));
    // Liberar las URLs locales de las fotos al cerrar.
    document.getElementById("dialogo").addEventListener("close", liberar(urls), { once: true });
}

/**
 * Documentos imprimibles protegidos con JWT (ficha del asiento, reporte de la obra): se descargan con
 * fetch y se abren en una pestaña nueva desde un Blob, sin poner el token en la URL.
 */
export async function abrirDocumento(ruta, boton) {
    // La ventana se abre antes del await para que el navegador no la bloquee como emergente.
    const ventana = window.open("", "_blank");
    boton.disabled = true;
    try {
        const blob = await apiArchivo(ruta);
        const url = URL.createObjectURL(new Blob([blob], { type: "text/html" }));
        if (ventana) ventana.location.href = url;
        else window.open(url, "_blank");
        setTimeout(() => URL.revokeObjectURL(url), 60000);
    } catch (e) {
        if (ventana) ventana.close();
        aviso(e.message);
    } finally {
        boton.disabled = false;
    }
}

/* ------------------------------------------------------------------ incidencia */

export async function abrirIncidencia(id, { numeros } = {}) {
    const cuerpo = abrirDialogo("Detalle de la incidencia", html`<p class="cargando">Cargando incidencia…</p>`);
    let i;
    try {
        i = (await api(`/incidencias/${id}`)).data;
    } catch (e) {
        pintar(cuerpo, html`<p class="error">${e.message}</p>`);
        return;
    }
    const urls = [];
    document.getElementById("dialogo-titulo").textContent = `Incidencia: ${i.tipo_incidencia}`;
    pintar(cuerpo, html`
        <div class="bloque">
            ${chipIncidencia(i.estado)}
            <p class="texto" style="margin-top:10px">${i.descripcion}</p>
        </div>
        <div class="bloque">
            <dl class="datos">
                <dt>Impacto contractual</dt><dd>${i.impacto_contractual || "—"}</dd>
                <dt>Asiento</dt><dd>${numeros?.get(i.id_asiento) ?? `asiento ${i.id_asiento}`}</dd>
                <dt>Reportada por</dt><dd>${i.usuario_nombre}</dd>
                <dt>Fecha</dt><dd>${fechaHora(i.fecha_registro)}</dd>
            </dl>
        </div>
        <div class="bloque">
            <h3>Evidencias fotográficas</h3>
            ${fotos(i.evidencias)}
            <p class="nota" style="margin-top:8px">El SHA-256 de cada foto lo calcula el servidor al recibirla y forma parte del sello del asiento cuando se cierra.</p>
        </div>`);
    cargarFotos(cuerpo, urls);
    document.getElementById("dialogo").addEventListener("close", liberar(urls), { once: true });
}
