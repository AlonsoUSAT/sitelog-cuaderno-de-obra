# SiteLog · Panel web de monitoreo y verificación

Panel para el **Supervisor** y la **Entidad (Administrador)** que consume la **misma API REST** de SiteLog con JWT.
No tiene acceso a la base de datos: todo lo que muestra sale de la API, con el formato único
`{ data, message, status }`.

| Funcionalidad | Dónde está |
|---|---|
| Consume la misma API con JWT, sin acceso directo a la BD | `public/js/api.js` (un solo punto que agrega `Authorization: Bearer`) |
| Estado de obras | Inicio: KPIs contractuales + tarjetas de obra con su resumen |
| Asientos | Detalle de obra: tabla con filtros (estado, tipo, plazo vencido, sin absolver, búsqueda) y diálogo con respuestas, historial y sello |
| Incidencias | Pestaña «Incidencias» con fotos de evidencia y su SHA-256 |
| Mapa de frentes con geocercas | Leaflet + OpenStreetMap: círculo por frente (centro + radio) y asientos coloreados por estado |
| Actualización periódica sin recargar | Cada 30 s (`refrescoPeriodico` en `ui.js`); se pausa con la pestaña oculta |
| Página pública `/verificar/{token}` | `public/js/vistas/verificar.js`: VÁLIDO / ALTERADO / NO ENCONTRADO con la versión sellada |

## Requisitos

- Python 3.10 o superior (solo la librería estándar: **no hay que instalar nada**).
- El backend (carpeta `api/`) en ejecución (`python app.py`, puerto 5000).
- Conexión a internet para el mapa (Leaflet desde unpkg.com y teselas de OpenStreetMap). Sin internet el panel funciona igual, solo sin mapa.

## Ejecutar

```bash
cd panel-web
python servidor.py
```

Abre **http://localhost:8080** e ingresa con una cuenta de Supervisor o Administrador:

| Rol | Correo | Contraseña |
|---|---|---|
| Supervisor | `supervisor@sitelog.pe` | `supervisor123` |
| Administrador | `admin@sitelog.pe` | `admin123` |

El Residente no entra al panel: trabaja desde la app móvil.

### Variables de entorno (opcionales)

| Variable | Por defecto | Para qué |
|---|---|---|
| `SITELOG_API_URL` | mismo host del panel, puerto 5000 | URL de la API si está en otro equipo |
| `PANEL_PUERTO` | `8080` | Puerto del panel (o `--puerto 8081`) |
| `PANEL_HOST` | `0.0.0.0` | Interfaz de red donde escucha |

Sin `SITELOG_API_URL`, el panel llama a `http://<host con el que lo abriste>:5000`. Así funciona igual
desde la PC (`localhost`) y desde un celular de la misma red (`192.168.X.X`).

## El QR de la ficha apunta al panel

El backend arma el QR con `PANEL_BASE_URL` + `/verificar/{token}`. En el `.env` del backend:

```
PANEL_BASE_URL=http://localhost:8080
```

Para escanear la ficha impresa con la **cámara** del celular, el QR debe llevar la IP de tu PC en la red
(compruébala con `ipconfig`) y el celular debe estar en la misma Wi-Fi:

```
PANEL_BASE_URL=http://192.168.0.81:8080
```

Después de cambiar el `.env`, reinicia Flask. Con el lector QR de la app no hace falta: la app toma el token de cualquier URL `/verificar/...`.

## Demostración: un asiento VÁLIDO y otro ALTERADO

1. Inicia sesión y abre una obra. En «Asientos», filtra por **Cerrado** y abre uno.
2. Pulsa **Verificar sello**: se abre `/verificar/{token}` y aparece **VÁLIDO** (los hashes coinciden y el sello HMAC es auténtico).
3. Simula un ataque directo a la BD sobre **otro** asiento cerrado (desde la carpeta del backend):
   ```bash
   flask --app app.py demo-alterar <token>
   ```
4. Abre `/verificar/<token>` de ese asiento: aparece **ALTERADO**, con el hash guardado y el recalculado distintos.

## Estructura

```
panel-web/
├── servidor.py            # Servidor estático + /config.js; devuelve index.html para las rutas del panel
└── public/
    ├── index.html
    ├── css/panel.css      # Mismos colores y estados que la app (sección 5.4)
    ├── img/icono.svg
    └── js/
        ├── app.js         # Enrutador (History API); cada vista limpia su refresco y su mapa al salir
        ├── api.js         # Cliente REST: JWT, formato único, 401 → login, tiempo máximo 15 s
        ├── sesion.js      # JWT en sessionStorage (se borra al cerrar la pestaña) y control de expiración
        ├── ui.js          # HTML escapado, fechas en hora de Lima, etiquetas de estado, diálogo, refresco
        ├── mapa.js        # Leaflet: geocercas y asientos por estado / plazo vencido
        └── vistas/        # login, obras (inicio), obra (detalle), detalle (diálogos), verificar (pública)
```

## Decisiones técnicas

- **Sin framework ni compilación** (HTML + CSS + JavaScript con módulos ES): se ejecuta con Python, sin `npm install`, y cada línea es fácil de explicar en la evaluación individual.
- **Leaflet 1.9.4 (licencia BSD-2-Clause) + OpenStreetMap**: el mapa no necesita API key ni facturación, y la clave de Google Maps de la app (restringida a Android) queda solo en la app. Se carga con integridad SRI.
- **Inter 4.1 (licencia SIL OFL 1.1, `public/fonts/`)**: misma tipografía y escala que la app (12 · 14 · 16 · 20 · 24 · 32 px), cifras tabulares en indicadores y tablas. El diseño (paleta cálida, tarjetas de 24 px, botones píldora, modo oscuro automático) es el mismo de la app y cumple WCAG 2.2 AA.
- **Seguridad**: todo texto que viene de la API se escapa antes de insertarlo (evita XSS); el JWT vive en `sessionStorage`; las fotos y la ficha, que exigen JWT, se descargan con `fetch` y se muestran desde un `Blob` local, sin poner el token en la URL.
- **Mismos estados en todas las capas**: Registrado (azul), Observado (ámbar), Cerrado (verde). «Plazo vencido» y «Sin absolver» son indicadores, no estados.
