# 📜 Contrato Técnico de la API REST — SiteLog Versión 2
> **Base Oficial para el Desarrollo e Integración con la App Android (Retrofit + Gson + Room + WorkManager)**  

---

## 1. Convenciones y Reglas Generales

- **URL Base:** `http://<ip_servidor>:5000` (en emulador Android: `http://10.0.2.2:5000`).
- **Formato:** JSON UTF-8 en peticiones y respuestas (excepto subida multipart y descarga de ficha HTML / archivos).
- **Autenticación:** Cabecera HTTP `Authorization: Bearer <token_jwt>`.
- **Estados del Asiento (Valores exactos en BD, API y App):**
  - `"REGISTRADO"` (Asiento oficial validado en el servidor).
  - `"OBSERVADO"` (Asiento formulado con observaciones por el Supervisor).
  - `"CERRADO"` (Asiento formalizado y sellado con hash SHA-256 + HMAC-SHA256).
  *(Nota: `"BORRADOR"` existe exclusivamente en el Room local de la app y no se envía como estado a la API).*
- **Estados de Incidencia:** `"ABIERTA"`, `"EN_ATENCION"`, `"RESUELTA"`.
- **Tipos de Asiento:**
  - Residente: `"Consulta"`, `"Notificación"`, `"Solicitud de modificación"`.
  - Supervisor: `"Instrucción"`.

---

## 2. Formato Único de Respuesta

**Todas** las respuestas JSON tienen la misma forma (construida solo por `utils/response.py`). Cada dato aparece **una sola vez**.

### Éxito
```json
{
  "status": true,
  "message": "Texto legible para el usuario",
  "data": { ... }
}
```
- `data` es un **objeto** (un recurso), una **lista** (una colección, sin `count` ni `total`: se usa su longitud) o `null` (acciones sin contenido).

### Error
```json
{
  "status": false,
  "message": "Explicación legible de la causa del rechazo",
  "codigo": "CODIGO_MAQUINA",
  "data": null
}
```
- `codigo` **siempre** está presente en los errores y la app decide con él; el usuario lee `message`.
- Códigos por estado HTTP: `SOLICITUD_INVALIDA` (400), `NO_AUTORIZADO` (401), `PROHIBIDO` (403), `NO_ENCONTRADO` (404), `METODO_NO_PERMITIDO` (405), `CONFLICTO` (409), `ARCHIVO_DEMASIADO_GRANDE` (413), `VALIDACION` (422), `LIMITE_EXCEDIDO` (429), `ERROR_INTERNO` (500).
- Códigos específicos: `TOKEN_FALTANTE`, `TOKEN_INVALIDO`, `TOKEN_EXPIRADO` (401) y los de la geocerca (422): `FUERA_DE_GEOCERCA`, `PRECISION_INSUFICIENTE`, `UBICACION_SIMULADA`, `LECTURA_ANTIGUA`.
- Excepciones (no son JSON): la ficha `GET /asientos/{id}/ficha` (HTML), el reporte `GET /obras/{id}/reporte` (HTML) y la foto `GET /incidencias/evidencias/{id}/archivo` (imagen).

### Códigos HTTP Clave
- `200 OK`: Petición exitosa o reintento idempotente reconocido.
- `201 Created`: Nuevo recurso creado (asiento, incidencia).
- `400 Bad Request`: Parámetros de consulta o sintaxis JSON inválida.
- `401 Unauthorized`: Falta token JWT, token corrupto o expirado.
- `403 Forbidden`: El rol no tiene permiso para la acción o el usuario no está asignado a la obra.
- `404 Not Found`: Recurso no encontrado.
- `409 Conflict`: Transición de estado no permitida o asiento inmutable.
- `422 Unprocessable Entity`: Falla de validación de reglas de negocio (geocerca `d + a > r`, campos obligatorios faltantes, etc.).
- `429 Too Many Requests`: Límite de peticiones excedido (endpoint público `/verificar/<token>`).
- `500 Internal Server Error`: Error no controlado del servidor.

---

## 3. Matriz de Endpoints

### 🔐 3.1 Módulo 1: Autenticación y Sesión

#### `POST /auth/login` (Público)
- **Request Body:**
  ```json
  {
    "correo": "residente@sitelog.pe",
    "password": "residente123"
  }
  ```
- **Response `200 OK`:** el token aparece una sola vez y los datos del usuario una sola vez.
  ```json
  {
    "status": true,
    "message": "Autenticación exitosa",
    "data": {
      "token": "eyJhbGciOi...",
      "usuario": {
        "id": 2,
        "nombre": "Ing. Alonso Pérez (Residente)",
        "correo": "residente@sitelog.pe",
        "rol": "Residente",
        "colegiatura": "CIP-245890"
      }
    }
  }
  ```

#### `POST /auth/fcm-token` (Autenticado)
- **Request Body:** `{"fcm_token": "token_del_dispositivo"}`
- **Response `200 OK`:** `{"status": true, "message": "Token FCM actualizado correctamente", "data": null}`

#### `DELETE /auth/fcm-token` (Autenticado - Logout)
- **Response `200 OK`:** `{"status": true, "message": "Token FCM desasociado correctamente", "data": null}`

---

### 🏢 3.2 Módulo 2: Obras y Frentes

#### `GET /obras`
- Lista obras visibles para el usuario autenticado (Filtros: `?estado=En ejecución&residente=2`).
- Residente y Supervisor reciben su obra vigente y las obras en las que estuvieron antes. Cada obra trae
  `asignacion_vigente` (`true`: puede registrar y responder; `false`: obra anterior, solo lectura) y
  `asignacion_fin` (fecha en que dejó la obra). También `id_administrador` y `administrador_nombre`.
- `estado` es el que se muestra: «En ejecución», «Paralizada», «Concluida» o **«Con observaciones»**, que no se
  guarda: lo muestra una obra en ejecución mientras tenga algún asiento OBSERVADO. El filtro `?estado=` acepta
  los cuatro.

#### `POST /obras` (Administrador)
- **Request Body:**
  ```json
  {"codigo_contrato": "OBRA-2026-LAM-03", "nombre": "Mejoramiento de pistas en Lambayeque",
   "lat_referencia": -6.70, "lon_referencia": -79.90, "plazo_absolucion_dias": 7,
   "estado": "En ejecución", "id_residente": 6, "id_supervisor": 7}
  ```
  `id_residente` e `id_supervisor` son opcionales (se pueden asignar después). El Administrador que la
  registra queda como `id_administrador`. Toda obra nace **«En ejecución»** (`estado` es opcional; cualquier
  otro valor responde `422`): Paralizada y Concluida se registran después con `PUT /obras/{id}/estado`.
- **Response `201 Created`:** la obra creada (`ultimo_correlativo = 0`, sin frentes).
- `409 CODIGO_DUPLICADO` si el código ya existe; `409 USUARIO_OCUPADO` si el Residente o el Supervisor ya
  está a cargo de otra obra no concluida; `422` si faltan datos o las coordenadas están fuera de rango.

#### `PUT /obras/{id}/estado` (Administrador)
- **Request Body:** `{"estado": "Paralizada", "comentario": "Paralización por lluvias intensas"}`
- Transiciones: En ejecución ↔ Paralizada, y cualquiera de las dos → **Concluida** (final). El motivo
  (`comentario`, mín. 5 caracteres) es obligatorio y queda en `historial_obra`; `GET /obras/{id}` lo devuelve
  en `historial_estados` (del más reciente al más antiguo).
- Paralizada **sigue aceptando asientos** (la paralización se registra en el cuaderno). Concluida deja la obra
  en **solo lectura**: libera a su Residente y a su Supervisor y responde `409 OBRA_CONCLUIDA` a nuevos asientos,
  cambios de responsables, frentes, estado de incidencias y otro cambio de estado.
- `422` si el estado no existe, si se pide «Con observaciones» (se calcula) o falta el motivo;
  `409 MISMO_ESTADO`; `409 OBRA_CON_PENDIENTES` si se intenta concluir con asientos REGISTRADO u OBSERVADO.

#### `POST /obras/{id}/frentes` (Administrador)
- **Request Body:** `{"nombre_sector": "Sector A", "latitud": -6.70, "longitud": -79.90, "radio_metros": 50}`
- **Response `201 Created`:** el frente. `422` si el radio no está entre 10 y 500 m o faltan datos.

#### `GET /obras/{id}`
- Detalle general de la obra con array de frentes y objeto `resumen` de métricas y contadores de asientos.

#### `GET /obras/{id}/frentes`
- Lista los frentes de la obra. Cada elemento incluye:
  ```json
  {
    "id": 1,
    "nombre_sector": "Sector A: Intersección Av. Bolognesi",
    "latitud": -6.77100,
    "longitud": -79.84050,
    "radio_metros": 50.0,
    "activo": true
  }
  ```
  *(La app Room debe guardar estos frentes para validar la geocerca offline).*

#### `GET /usuarios` · `POST /usuarios` · `PUT /usuarios/{id}` · `PUT /usuarios/{id}/estado` · `DELETE /usuarios/{id}` (Administrador)
- `GET`: todas las cuentas con `rol`, `activo`, `id_obra_actual`, `obra_actual` y `tiene_registros` (si ya registró
  asientos, respuestas, incidencias o tuvo obras).
- `POST`: `{"nombre": "...", "correo": "...", "rol": "Residente|Supervisor|Administrador", "colegiatura": "CIP-...",
  "password": "contraseña inicial (mín. 8)"}` → **201**. `409 CORREO_DUPLICADO`; `422` si faltan datos.
  La `colegiatura` es opcional; si se envía, se guarda en mayúsculas y debe tener de 6 a 10 caracteres
  (letras, números y guion, p. ej. `CIP-245890`); si no, `422`.
- `PUT .../estado`: `{"activo": false}` desactiva la cuenta: sus tokens dejan de valer al instante
  (**401 USUARIO_INACTIVO**) y deja de recibir notificaciones. `409 PROPIA_CUENTA` (no se desactiva a sí mismo)
  y `409 USUARIO_CON_OBRA` (primero se le reasigna la obra).
- `PUT /usuarios/{id}`: edita solo los campos enviados: `nombre`, `colegiatura`, `correo`, `rol` y `password`
  (sin `password`, la contraseña no cambia) → **200**. `409 CORREO_DUPLICADO`; `409 USUARIO_CON_REGISTROS` si se
  cambia el rol de una cuenta con registros u obras; `409 PROPIA_CUENTA` si el Administrador cambia su propio rol.
- `DELETE /usuarios/{id}`: borra una cuenta **sin registros** → **200** `{"id": …}`. Con registros responde
  `409 USUARIO_CON_REGISTROS` (los asientos son inmutables y guardan a su autor: se desactiva en su lugar);
  `409 PROPIA_CUENTA`; `404` si no existe. El token de una cuenta eliminada responde 401.

#### `PUT /obras/{id}/asignacion` (Administrador)
- **Request Body:** `{"id_residente": 2, "id_supervisor": 3}`
- Regla: un Residente o Supervisor solo puede estar a cargo de una obra no concluida a la vez
  (`409 USUARIO_OCUPADO`). Cada cambio queda en `asignaciones_obra` (fecha de inicio y fin); quien sale de
  la obra la sigue viendo en solo lectura.
- `GET /usuarios/residentes` y `GET /usuarios/supervisores` incluyen `id_obra_actual` y `obra_actual`
  (`null` si está libre).

#### `GET /obras/{id}/reporte` (Supervisor / Administrador)
- **Response `200 OK`:** HTML imprimible (no JSON) con el estado de la obra, sus KPIs, los frentes con su geocerca, el registro cronológico de asientos y las incidencias. Se imprime o guarda como PDF desde la app («Reporte de la obra») o el panel web.
- `403` para el Residente; `404` si la obra no existe.

#### `GET /obras/{id}/asientos`
- Lista cronológica de asientos de la obra.
- **Filtros soportados:** `?tipo=Consulta&estado=REGISTRADO&plazo_vencido=true&id_frente=1&fecha_inicio=2026-10-01&fecha_fin=2026-11-05`

---

### 📝 3.3 Módulo 3: Asientos del Cuaderno de Obra

#### `POST /asientos` (Residente / Supervisor)
Registra un asiento con correlativo transaccional en el servidor.  
**Idempotente:** Si se reenvía el mismo `uuid_operacion`, retorna `200 OK` con el asiento previo.
- **Request Body:**
  ```json
  {
    "uuid_operacion": "c8b417e2-45e1-4c55-b28e-8cf4b84b8f01",
    "id_obra": 1,
    "id_frente": 1,
    "tipo": "Consulta",
    "titulo": "Interferencia con tubería de agua no identificada",
    "descripcion": "Se encontró tubería de PVC de 4 pulgadas a profundidad de -1.20 m.",
    "id_asiento_referencia": null,
    "lat_registro": -6.77102,
    "lon_registro": -79.84048,
    "precision_m": 8.5,
    "fecha_captura": "2026-11-05T15:30:00Z",
    "timestamp_ubicacion": "2026-11-05T15:29:55Z",
    "es_mock": false
  }
  ```
- **Response `201 Created`:** `data` es el asiento con `numero_correlativo`, `fecha_registro` oficial y `estado: "REGISTRADO"`. Un reintento con el mismo `uuid_operacion` responde `200` con el mismo asiento.
- **Response `422 Unprocessable Entity` (Falla de geocerca):**
  ```json
  {
    "status": false,
    "message": "Precisión GPS insuficiente: d + a = 55.0 m supera el radio de 50.0 m",
    "codigo": "PRECISION_INSUFICIENTE",
    "data": null
  }
  ```

#### `GET /asientos/{id}`
- Detalle completo del asiento, incluyendo `respuestas`, `incidencias`, `evidencias` y `asientos_vinculados`.

#### `POST /asientos/{id}/observar` (Supervisor)
- **Request Body:** `{"comentario": "Falta adjuntar el ensayo técnico de mecánica de suelos."}`
- Pasa el asiento de `REGISTRADO` a `OBSERVADO`.

#### `POST /asientos/{id}/absolver` (Supervisor)
- Para `Consulta` o `Solicitud de modificación`. Si el asiento estaba `OBSERVADO`, exige que exista al menos un asiento de subsanación (`REGISTRADO` o `CERRADO`) que lo referencie; si aún no existe responde `409` con `codigo: "SIN_SUBSANACION"`.
- **Request Body:** `{"descripcion": "Se absuelve técnicamente aprobando el procedimiento propuesto."}`
- Pasa el asiento a `CERRADO`, genera el `hash_contenido`, `sello_hmac` y `token_verificacion`.

#### `POST /asientos/{id}/conformidad` (Contraparte)
- Notificación ➔ la otorga el Supervisor.
- Instrucción ➔ la otorga el Residente.
- **Request Body:** `{"comentario": "Conforme con lo notificado."}`
- Pasa el asiento a `CERRADO` y aplica el sellado criptográfico.

#### `GET /asientos/{id}/historial`
- Lista ordenada de transiciones registradas en `historial_cambios`.

#### `GET /asientos/{id}/ficha`
- Devuelve la ficha HTML imprimible con código QR SVG embebido (solo disponible para asientos `CERRADO`).

---

### 🔍 3.4 Módulo 4: Verificación Pública

#### `GET /verificar/{token}` (Público, Rate Limited)
- Recalcula el documento canónico en base a los datos actuales de la BD y contrasta hash y HMAC:
  ```json
  {
    "status": true,
    "message": "Documento íntegro: coincide con el sello emitido al cerrarse.",
    "data": {
      "resultado": "VÁLIDO",
      "token": "4vL7M_n_R9q3P1aBcDeFgA",
      "numero_correlativo": 1,
      "obra_codigo": "OBRA-2026-CHIC-01",
      "tipo": "Notificación",
      "tipo_cierre": "CONFORMIDAD",
      "fecha_formalizacion": "2026-10-28T19:41:26",
      "hash_guardado": "7a8b9c0d1e2f3a4b…",
      "hash_recalculado": "7a8b9c0d1e2f3a4b…",
      "hash_coincide": true,
      "sello_coincide": true,
      "version_sellada": { "titulo": "…", "descripcion": "…", "respuestas": [] },
      "verificado_en": "2026-11-09T14:00:00Z"
    }
  }
  ```
  `data.resultado` es `VÁLIDO` o `ALTERADO`. Si el token no existe: `404` con `codigo: "NO_ENCONTRADO"`.

---

### ⚠️ 3.5 Módulo 5: Incidencias y Evidencias

#### `POST /asientos/{id}/incidencias` (Residente)
- Permite JSON o `multipart/form-data` con archivo de imagen en campo `fotos`.
- Rechazado con `409 Conflict` si el asiento ya está `CERRADO`.

#### `PUT /incidencias/{id}/estado` (Supervisor)
- Transición estricta: `ABIERTA` ➔ `EN_ATENCION` ➔ `RESUELTA`.
- **Request Body:** `{"estado": "RESUELTA", "impacto_contractual": "Ampliación de plazo de 2 días"}` (el impacto es opcional).
- El impacto evaluado se guarda en `impacto_evaluado`; el `impacto_contractual` reportado por el Residente no cambia (el trigger `trg_incidencias_bu` lo hace inmutable).

#### `GET /incidencias/evidencias/{id}/archivo`
- Descarga el archivo de imagen para previsualización en la app móvil.

---

### 📊 3.6 Módulo 6: Supervisión y KPIs

#### `GET /supervision/kpis-contractuales` (Supervisor / Administrador)
- Devuelve contadores de obras, asientos por estado, consultas pendientes, plazos vencidos e incidencias abiertas.

#### `GET /usuarios/residentes` (Supervisor / Administrador)
- Lista de residentes disponibles para asignación a proyectos.

#### `GET /usuarios/supervisores` (Administrador)
- Lista de supervisores activos para asignar a una obra. `data` = lista de `{id, nombre, correo, rol, colegiatura, activo}`.
- La app la usa en «Asignar responsables» (detalle de obra, solo Administrador) junto con `PUT /obras/{id}/asignacion`.
