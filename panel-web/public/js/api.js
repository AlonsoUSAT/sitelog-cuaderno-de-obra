// Cliente de la API REST de SiteLog. El panel NO accede a la base de datos: todo pasa por aquí,
// con el JWT en la cabecera Authorization (un único punto, como el interceptor de la app).
//
// Formato único de la API:  { data, message, status }  y en errores además  codigo.

import * as sesion from "./sesion.js";

const configurada = window.SITELOG_CONFIG && window.SITELOG_CONFIG.apiUrl;
/** Sin configuración, la API está en el mismo host que el panel, puerto 5000 (sirve en PC y celular). */
export const API_URL = (configurada || `${location.protocol}//${location.hostname}:5000`).replace(/\/$/, "");

const TIEMPO_MAXIMO_MS = 15000;

export class ApiError extends Error {
    constructor(message, status, codigo) {
        super(message);
        this.status = status;
        this.codigo = codigo;
    }
}

async function solicitar(ruta, { method = "GET", body, auth = true, signal } = {}) {
    const headers = { Accept: "application/json" };
    if (body !== undefined) headers["Content-Type"] = "application/json";
    const jwt = auth ? sesion.token() : null;
    if (auth && !jwt) {
        avisarSesionExpirada();
        throw new ApiError("Tu sesión terminó. Vuelve a iniciar sesión.", 401, "TOKEN_EXPIRADO");
    }
    if (jwt) headers.Authorization = `Bearer ${jwt}`;

    const tiempo = new AbortController();
    const temporizador = setTimeout(() => tiempo.abort(), TIEMPO_MAXIMO_MS);
    if (signal) signal.addEventListener("abort", () => tiempo.abort(), { once: true });

    try {
        return await fetch(API_URL + ruta, {
            method, headers, signal: tiempo.signal,
            body: body !== undefined ? JSON.stringify(body) : undefined,
        });
    } catch (e) {
        if (signal && signal.aborted) throw e;
        const msg = tiempo.signal.aborted
            ? "La API tardó demasiado en responder. Inténtalo de nuevo."
            : `No hay conexión con la API (${API_URL}). Revisa que el backend esté en ejecución.`;
        throw new ApiError(msg, 0, tiempo.signal.aborted ? "TIEMPO_AGOTADO" : "SIN_CONEXION");
    } finally {
        clearTimeout(temporizador);
    }
}

function avisarSesionExpirada() {
    sesion.cerrar();
    window.dispatchEvent(new CustomEvent("sitelog:sesion-expirada"));
}

/** Llama a un endpoint JSON y devuelve { data, message }. Lanza ApiError si status es false. */
export async function api(ruta, opciones = {}) {
    const r = await solicitar(ruta, opciones);
    let cuerpo = null;
    try { cuerpo = await r.json(); } catch { /* respuesta sin JSON */ }

    if (!r.ok || !cuerpo || cuerpo.status !== true) {
        const error = new ApiError(
            (cuerpo && cuerpo.message) || `Error HTTP ${r.status}`,
            r.status,
            (cuerpo && cuerpo.codigo) || "ERROR",
        );
        // 401 con sesión iniciada = JWT vencido o inválido: vuelta al login (como la app).
        if (r.status === 401 && opciones.auth !== false) avisarSesionExpirada();
        throw error;
    }
    return { data: cuerpo.data, message: cuerpo.message };
}

/** Descarga un recurso protegido que no es JSON (foto de evidencia, ficha HTML) como Blob. */
export async function apiArchivo(ruta, opciones = {}) {
    const r = await solicitar(ruta, opciones);
    if (!r.ok) {
        let msg = `Error HTTP ${r.status}`;
        try { msg = (await r.json()).message || msg; } catch { /* no era JSON */ }
        if (r.status === 401) avisarSesionExpirada();
        throw new ApiError(msg, r.status, "ERROR");
    }
    return r.blob();
}
