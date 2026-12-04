// Enrutador del panel (History API): cada vista se monta en <main> y devuelve su limpieza
// (detener el refresco periódico, destruir el mapa) para que nada siga corriendo al salir.
import * as sesion from "./sesion.js";
import { cerrarDialogo, html, pintar } from "./ui.js";
import { vistaLogin } from "./vistas/login.js";
import { vistaObra } from "./vistas/obra.js";
import { vistaObras } from "./vistas/obras.js";
import { vistaVerificar } from "./vistas/verificar.js";

const RUTAS = [
    { patron: /^\/login\/?$/, vista: vistaLogin, publica: true },
    { patron: /^\/verificar\/?$/, vista: vistaVerificar, publica: true },
    { patron: /^\/verificar\/([^/]+)\/?$/, vista: vistaVerificar, publica: true, params: (m) => ({ token: decodeURIComponent(m[1]) }) },
    { patron: /^\/obras\/(\d+)\/?$/, vista: vistaObra, params: (m) => ({ id: Number(m[1]) }) },
    { patron: /^\/?$/, vista: vistaObras },
];

const contenedor = document.getElementById("vista");
const nav = document.getElementById("nav");
let limpiar = null;
let mensajeLogin = null;

export function navegar(ruta, { reemplazar = false } = {}) {
    if (reemplazar) history.replaceState(null, "", ruta);
    else if (ruta !== location.pathname) history.pushState(null, "", ruta);
    render();
}

function pintarNav(ruta) {
    const u = sesion.activa() ? sesion.usuario() : null;
    const actual = (r) => (r === ruta || (r === "/" && ruta.startsWith("/obras")) ? "page" : "false");
    pintar(nav, u
        ? html`<a href="/" data-link aria-current="${actual("/")}">Obras</a>
               <a href="/verificar" data-link aria-current="${ruta.startsWith("/verificar") ? "page" : "false"}">Verificar QR</a>
               <span class="usuario" title="${u.correo}">${u.nombre} · ${u.rol}</span>
               <button type="button" data-salir>Salir</button>`
        : html`<a href="/verificar" data-link aria-current="${ruta.startsWith("/verificar") ? "page" : "false"}">Verificar QR</a>
               <a href="/login" data-link aria-current="${actual("/login")}">Ingresar</a>`);
}

function render() {
    if (limpiar) { try { limpiar(); } catch { /* vista ya desmontada */ } }
    limpiar = null;
    cerrarDialogo();
    document.title = "SiteLog · Panel de monitoreo";

    const ruta = location.pathname;
    let encontrada = null;
    let m = null;
    for (const r of RUTAS) {
        m = ruta.match(r.patron);
        if (m) { encontrada = r; break; }
    }
    if (!encontrada) {
        pintarNav(ruta);
        pintar(contenedor, html`<div class="vacio"><h1>Página no encontrada</h1><p><a href="/" data-link>Volver al inicio</a></p></div>`);
        return;
    }
    if (!encontrada.publica && !sesion.activa()) {
        navegar("/login", { reemplazar: true });
        return;
    }
    if (encontrada === RUTAS[0] && sesion.activa()) {
        navegar("/", { reemplazar: true });
        return;
    }

    pintarNav(ruta);
    const mensaje = mensajeLogin;
    mensajeLogin = null;
    limpiar = encontrada.vista(contenedor, encontrada.params ? encontrada.params(m) : {}, { navegar, mensaje }) || null;
    contenedor.focus({ preventScroll: true });
    window.scrollTo(0, 0);
}

// Enlaces internos sin recargar la página.
document.addEventListener("click", (e) => {
    const a = e.target.closest("a[data-link]");
    if (!a || e.ctrlKey || e.metaKey || e.shiftKey || e.button !== 0) return;
    e.preventDefault();
    navegar(a.getAttribute("href"));
});

nav.addEventListener("click", (e) => {
    if (!e.target.closest("[data-salir]")) return;
    sesion.cerrar();
    navegar("/login", { reemplazar: true });
});

// 401 de la API (JWT vencido o inválido): de vuelta al login con un mensaje claro.
window.addEventListener("sitelog:sesion-expirada", () => {
    if (location.pathname.startsWith("/verificar") || location.pathname.startsWith("/login")) return;
    mensajeLogin = "Tu sesión expiró. Vuelve a iniciar sesión.";
    navegar("/login", { reemplazar: true });
});

window.addEventListener("popstate", render);
render();
