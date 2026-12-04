// Página pública /verificar/{token} (sección 9.3). Es lo que abre el QR de la ficha impresa:
// no requiere sesión. El servidor recalcula hash y sello HMAC y dictamina VÁLIDO / ALTERADO.
import { api, ApiError } from "../api.js";
import { fechaHora, html, metros, numeroAsiento, pintar, tipoRespuesta } from "../ui.js";

const TOKEN = /^[A-Za-z0-9_-]{8,64}$/;

/** Acepta el token o la URL completa del QR (igual que TokenQr de la app). */
export function extraerToken(texto) {
    let t = (texto || "").trim();
    const i = t.indexOf("/verificar/");
    if (i >= 0) t = t.slice(i + "/verificar/".length).split(/[/?#]/)[0];
    return TOKEN.test(t) ? t : null;
}

const VEREDICTOS = {
    "VÁLIDO": { color: "var(--cerrado)", icono: "✓", titulo: "VÁLIDO" },
    "ALTERADO": { color: "var(--vencido)", icono: "✕", titulo: "ALTERADO" },
    "NO_ENCONTRADO": { color: "var(--borrador)", icono: "?", titulo: "NO ENCONTRADO" },
};

export function vistaVerificar(contenedor, { token }, { navegar }) {
    document.title = "Verificar ficha · SiteLog";
    pintar(contenedor, html`
        <section class="verificar">
            <div class="cabecera">
                <div>
                    <h1>Verificación de ficha del Cuaderno de Obra</h1>
                    <p>Comprueba que un asiento cerrado no fue modificado después de su cierre. No necesitas cuenta.</p>
                </div>
            </div>
            <form class="form-token tarjeta" data-form>
                <input type="text" name="token" placeholder="Token de verificación o URL del QR"
                       aria-label="Token de verificación" autocomplete="off" spellcheck="false" value="${token || ""}">
                <button class="boton" type="submit">Verificar</button>
            </form>
            <div data-resultado aria-live="polite"></div>
        </section>`);

    const form = contenedor.querySelector("[data-form]");
    const resultado = contenedor.querySelector("[data-resultado]");

    form.addEventListener("submit", (e) => {
        e.preventDefault();
        const t = extraerToken(form.token.value);
        if (!t) {
            pintar(resultado, html`<p class="error" style="margin-top:16px">El texto no es un token válido. Escribe el token de la ficha o pega la URL del QR.</p>`);
            return;
        }
        navegar(`/verificar/${encodeURIComponent(t)}`);
    });

    if (token) verificar(token);

    async function verificar(t) {
        if (!TOKEN.test(t)) {
            pintar(resultado, veredicto("NO_ENCONTRADO", "El enlace no contiene un token de verificación válido."));
            return;
        }
        pintar(resultado, html`<p class="cargando">Recalculando el sello en el servidor…</p>`);
        try {
            const { data, message } = await api(`/verificar/${encodeURIComponent(t)}`, { auth: false });
            pintar(resultado, html`${veredicto(data.resultado, message)}${detalle(data)}`);
        } catch (e) {
            if (e instanceof ApiError && e.codigo === "NO_ENCONTRADO") {
                pintar(resultado, veredicto("NO_ENCONTRADO", e.message));
            } else {
                pintar(resultado, html`<p class="error" style="margin-top:16px">${e.message}</p>`);
            }
        }
    }
}

function veredicto(resultado, mensaje) {
    const v = VEREDICTOS[resultado] || VEREDICTOS.NO_ENCONTRADO;
    return html`<div class="veredicto" style="--c:${v.color}">
        <div class="icono" aria-hidden="true">${v.icono}</div>
        <div><h1>${v.titulo}</h1><p>${mensaje}</p></div>
    </div>`;
}

function marca(coincide) {
    return coincide ? html`<span class="ok">✓ Coincide</span>` : html`<span class="mal">✕ No coincide</span>`;
}

function detalle(d) {
    const s = d.version_sellada || {};
    const ub = s.ubicacion || {};
    return html`
        <section class="tarjeta">
            <h2>Comparación criptográfica</h2>
            <div class="tabla-envoltura" style="margin-top:10px">
                <table class="comparacion"><tbody>
                    <tr><td>Hash guardado al cerrar</td><td class="mono">${d.hash_guardado}</td></tr>
                    <tr><td>Hash recalculado ahora</td><td class="mono">${d.hash_recalculado}</td></tr>
                    <tr><td>¿El contenido es el mismo?</td><td>${marca(d.hash_coincide)}</td></tr>
                    <tr><td>¿El sello HMAC es auténtico?</td><td>${marca(d.sello_coincide)}</td></tr>
                    <tr><td>Verificado</td><td>${fechaHora(d.verificado_en)}</td></tr>
                </tbody></table>
            </div>
            <p class="nota">Compara con la ficha impresa: los primeros 16 caracteres del hash deben ser
                <span class="hash16">${(d.hash_guardado || "").slice(0, 16)}</span></p>
        </section>

        <section class="tarjeta seccion">
            <h2>Versión sellada</h2>
            <p class="nota">Es el contenido exacto que se selló al cerrar el asiento. Si el texto de la ficha en papel no coincide, el papel fue adulterado.</p>
            <dl class="datos" style="margin-top:12px">
                <dt>Obra</dt><dd>${(s.obra || {}).codigo_contrato || d.obra_codigo}</dd>
                <dt>Asiento</dt><dd>${numeroAsiento(s.numero_correlativo ?? d.numero_correlativo)} · ${s.tipo || d.tipo}</dd>
                <dt>Cierre</dt><dd>${tipoRespuesta(s.tipo_cierre || d.tipo_cierre)} · ${fechaHora(d.fecha_formalizacion)}</dd>
                <dt>Autor</dt><dd>${(s.autor || {}).nombre || "—"}</dd>
                <dt>Frente</dt><dd>${(s.frente || {}).nombre || "—"}</dd>
                <dt>Ubicación</dt><dd>${ub.lat != null ? html`<span class="mono">${ub.lat}, ${ub.lon}</span> · precisión ${metros(ub.precision_m)}` : "—"}</dd>
                <dt>Captura</dt><dd>${fechaHora(s.fecha_captura)}</dd>
                <dt>Registro</dt><dd>${fechaHora(s.fecha_registro)}</dd>
            </dl>
            <div class="bloque" style="margin-top:16px">
                <h3>${s.titulo}</h3>
                <p class="texto">${s.descripcion}</p>
            </div>
            ${(s.respuestas || []).length ? html`<div class="bloque"><h3>Respuestas</h3>${s.respuestas.map((r) => html`
                <div class="respuesta" style="--c:${r.tipo_respuesta === "OBSERVACION" ? "var(--observado)" : "var(--cerrado)"}">
                    <strong>${tipoRespuesta(r.tipo_respuesta)}</strong><span class="nota"> · ${r.autor} · ${fechaHora(r.fecha)}</span>
                    <p class="texto">${r.descripcion}</p>
                </div>`)}</div>` : ""}
            ${(s.incidencias || []).length ? html`<div class="bloque"><h3>Incidencias</h3>${s.incidencias.map((i) => html`
                <p><strong>${i.tipo_incidencia || i.tipo}</strong>: ${i.descripcion}${i.impacto_contractual || i.impacto ? html`<br><span class="nota">Impacto: ${i.impacto_contractual || i.impacto}</span>` : ""}</p>`)}</div>` : ""}
            ${(s.evidencias || []).length ? html`<div class="bloque"><h3>Evidencias (SHA-256 sellado)</h3><ul>${s.evidencias.map((e) => html`
                <li class="mono">${e.hash_sha256 || e.sha256 || JSON.stringify(e)}</li>`)}</ul></div>` : ""}
            <p class="nota" style="margin-top:16px">Token: <span class="mono">${d.token}</span></p>
        </section>`;
}
