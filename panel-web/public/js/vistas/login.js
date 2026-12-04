import { api } from "../api.js";
import * as sesion from "../sesion.js";
import { html, pintar, LOGO_SVG } from "../ui.js";

export function vistaLogin(contenedor, _params, { navegar, mensaje }) {
    pintar(contenedor, html`
        <section class="login tarjeta">
            <span class="logo" aria-hidden="true">${LOGO_SVG}</span>
            <h1>Panel de monitoreo</h1>
            <p class="ayuda">Ingresa con tu cuenta de Supervisor o de la Entidad (Administrador).</p>
            ${mensaje ? html`<p class="error" role="alert">${mensaje}</p>` : ""}
            <p class="error" role="alert" data-error hidden></p>
            <form novalidate>
                <div class="campo">
                    <label for="correo">Correo</label>
                    <input id="correo" name="correo" type="email" autocomplete="username" required autofocus>
                </div>
                <div class="campo">
                    <label for="password">Contraseña</label>
                    <input id="password" name="password" type="password" autocomplete="current-password" required>
                </div>
                <button class="boton" type="submit" style="width:100%">Ingresar</button>
            </form>
            <p class="nota" style="margin-top:16px">¿Tienes una ficha impresa? <a href="/verificar" data-link>Verifica su QR sin iniciar sesión</a>.</p>
        </section>`);

    const form = contenedor.querySelector("form");
    const error = contenedor.querySelector("[data-error]");
    const boton = form.querySelector("button");

    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        const correo = form.correo.value.trim();
        const password = form.password.value;
        error.hidden = true;
        if (!correo || !password) {
            mostrarError("Ingresa tu correo y tu contraseña.");
            return;
        }
        boton.disabled = true;
        boton.textContent = "Ingresando…";
        try {
            const { data } = await api("/auth/login", { method: "POST", body: { correo, password }, auth: false });
            if (!sesion.ROLES_PANEL.includes(data.usuario.rol)) {
                mostrarError("El panel es para Supervisor y Administrador. El Residente usa la app móvil.");
                return;
            }
            sesion.iniciar(data.token, data.usuario);
            navegar("/", { reemplazar: true });
        } catch (err) {
            mostrarError(err.message);
        } finally {
            boton.disabled = false;
            boton.textContent = "Ingresar";
        }
    });

    function mostrarError(texto) {
        error.textContent = texto;
        error.hidden = false;
    }
}
