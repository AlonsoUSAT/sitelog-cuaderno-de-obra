// Sesión del panel. El JWT se guarda en sessionStorage: se borra al cerrar la pestaña y no se
// comparte entre pestañas, lo que reduce la ventana de exposición en equipos compartidos.

const CLAVE_TOKEN = "sitelog.token";
const CLAVE_USUARIO = "sitelog.usuario";

/** Roles que pueden usar el panel (R5: Supervisor y Entidad/Administrador). */
export const ROLES_PANEL = ["Supervisor", "Administrador"];

function leer(clave) {
    try { return sessionStorage.getItem(clave); } catch { return null; }
}

function escribir(clave, valor) {
    try {
        if (valor == null) sessionStorage.removeItem(clave);
        else sessionStorage.setItem(clave, valor);
    } catch { /* almacenamiento bloqueado: la sesión dura solo mientras la página esté abierta */ }
}

let enMemoria = { token: null, usuario: null };

/** Lee el campo exp del JWT (sin verificar firma: eso lo hace el servidor). */
function expiraEn(token) {
    try {
        const payload = JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
        return typeof payload.exp === "number" ? payload.exp * 1000 : null;
    } catch {
        return null;
    }
}

export function iniciar(token, usuario) {
    enMemoria = { token, usuario };
    escribir(CLAVE_TOKEN, token);
    escribir(CLAVE_USUARIO, JSON.stringify(usuario));
}

export function cerrar() {
    enMemoria = { token: null, usuario: null };
    escribir(CLAVE_TOKEN, null);
    escribir(CLAVE_USUARIO, null);
}

export function token() {
    const t = enMemoria.token || leer(CLAVE_TOKEN);
    if (!t) return null;
    const exp = expiraEn(t);
    if (exp && exp <= Date.now()) {
        cerrar();
        return null;
    }
    return t;
}

export function usuario() {
    if (enMemoria.usuario) return enMemoria.usuario;
    try { return JSON.parse(leer(CLAVE_USUARIO) || "null"); } catch { return null; }
}

export function activa() {
    return token() !== null && usuario() !== null;
}
