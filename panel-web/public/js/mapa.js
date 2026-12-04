// Mapa de frentes y asientos con Leaflet + OpenStreetMap (sin API key).
// Frente = círculo de su geocerca (centro + radio_metros). Asiento = punto en la ubicación de
// registro, coloreado por estado oficial; los de plazo vencido se pintan en rojo (indicador).

import { COLOR_VENCIDO, ESTADOS_ASIENTO, escapar, metros, numeroAsiento, COLOR_MARCA } from "./ui.js";

// Servidor oficial de teselas (sin subdominios a/b/c, ya obsoletos). Su política de uso exige que el
// navegador envíe la cabecera Referer: sin ella responde 403 «Access blocked».
const TESELAS = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
const ATRIBUCION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>';

export function leafletDisponible() {
    return typeof window.L !== "undefined";
}

export class MapaObra {
    /**
     * @param {HTMLElement} contenedor
     * @param {{alElegirAsiento?: (id:number)=>void, alElegirObra?: (id:number)=>void}} acciones
     */
    constructor(contenedor, acciones = {}) {
        this.acciones = acciones;
        this.encuadrado = false;
        this.mapa = L.map(contenedor, { scrollWheelZoom: false });
        // Solo se envía el origen (http://host:puerto), nunca la ruta: el token de /verificar/{token} no sale.
        L.tileLayer(TESELAS, {
            maxZoom: 19, attribution: ATRIBUCION, referrerPolicy: "strict-origin-when-cross-origin",
        }).addTo(this.mapa);
        this.mapa.setView([-6.77, -79.84], 12); // Chiclayo, hasta tener datos

        this.capas = {
            frentes: L.featureGroup().addTo(this.mapa),
            REGISTRADO: L.featureGroup().addTo(this.mapa),
            OBSERVADO: L.featureGroup().addTo(this.mapa),
            CERRADO: L.featureGroup().addTo(this.mapa),
            vencidos: L.featureGroup().addTo(this.mapa),
        };
        L.control.layers(null, {
            "Geocercas de frentes": this.capas.frentes,
            "Registrados": this.capas.REGISTRADO,
            "Observados": this.capas.OBSERVADO,
            "Cerrados": this.capas.CERRADO,
            "Plazo vencido": this.capas.vencidos,
        }, { collapsed: false }).addTo(this.mapa);
        L.control.scale({ imperial: false }).addTo(this.mapa);

        // Los botones dentro de los popups abren el detalle (delegación: el popup se recrea).
        contenedor.addEventListener("click", (e) => {
            const b = e.target.closest("[data-asiento],[data-obra]");
            if (!b) return;
            if (b.dataset.asiento && this.acciones.alElegirAsiento) this.acciones.alElegirAsiento(Number(b.dataset.asiento));
            if (b.dataset.obra && this.acciones.alElegirObra) this.acciones.alElegirObra(Number(b.dataset.obra));
        });
    }

    /** Dibuja las geocercas. `obraDe` (opcional) añade el código de obra al popup (mapa general). */
    frentes(frentes, obraDe) {
        this.capas.frentes.clearLayers();
        for (const f of frentes) {
            if (f.latitud == null || f.longitud == null) continue;
            const obra = obraDe ? obraDe(f) : null;
            const popup = `<strong>${escapar(f.nombre_sector)}</strong><br>`
                + (obra ? `${escapar(obra.codigo_contrato)}<br>` : "")
                + `Geocerca: radio ${escapar(metros(f.radio_metros))}<br>`
                + `<span class="mono">${f.latitud.toFixed(6)}, ${f.longitud.toFixed(6)}</span>`
                + (f.activo === false ? "<br><em>Frente inactivo</em>" : "")
                + (obra ? `<br><button type="button" class="boton pequeno" data-obra="${obra.id}">Abrir obra</button>` : "");
            L.circle([f.latitud, f.longitud], {
                radius: f.radio_metros || 50,
                color: f.activo === false ? "#616161" : COLOR_MARCA,
                weight: 2, fillOpacity: 0.12, dashArray: f.activo === false ? "4 4" : null,
            }).bindPopup(popup).bindTooltip(f.nombre_sector).addTo(this.capas.frentes);
            L.circleMarker([f.latitud, f.longitud], { radius: 3, color: COLOR_MARCA, weight: 2, fillOpacity: 1 })
                .addTo(this.capas.frentes);
        }
    }

    asientos(asientos) {
        for (const k of ["REGISTRADO", "OBSERVADO", "CERRADO", "vencidos"]) this.capas[k].clearLayers();
        for (const a of asientos) {
            if (a.lat_registro == null || a.lon_registro == null) continue;
            const estado = ESTADOS_ASIENTO[a.estado] || ESTADOS_ASIENTO.REGISTRADO;
            const color = a.plazo_vencido ? COLOR_VENCIDO : estado.color;
            const capa = a.plazo_vencido ? this.capas.vencidos : (this.capas[a.estado] || this.capas.REGISTRADO);
            const popup = `<strong>${escapar(numeroAsiento(a.numero_correlativo))} · ${escapar(a.tipo)}</strong><br>`
                + `${escapar(a.titulo)}<br>`
                + `<span style="color:${color};font-weight:600">${escapar(estado.texto)}`
                + `${a.plazo_vencido ? " · Plazo vencido" : ""}</span><br>`
                + `Precisión GPS: ${escapar(metros(a.precision_m))}<br>`
                + `<button type="button" class="boton pequeno" data-asiento="${a.id}">Ver detalle</button>`;
            L.circleMarker([a.lat_registro, a.lon_registro], {
                radius: 8, color: "#fff", weight: 2, fillColor: color, fillOpacity: 1,
            }).bindPopup(popup)
                .bindTooltip(`${numeroAsiento(a.numero_correlativo)} · ${a.tipo}`)
                .addTo(capa);
        }
    }

    /** Encadra todo solo la primera vez: los refrescos no deben mover la vista del usuario. */
    encuadrar() {
        if (this.encuadrado) return;
        const limites = L.featureGroup(Object.values(this.capas)).getBounds();
        if (limites.isValid()) {
            this.mapa.fitBounds(limites, { padding: [30, 30], maxZoom: 18 });
            this.encuadrado = true;
        }
    }

    destruir() {
        this.mapa.remove();
    }
}
