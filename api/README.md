# 🏗️ SiteLog - API REST Backend (Flask + MySQL + JWT) — Versión 2 Oficial
> **Sistema móvil para la gestión y trazabilidad del Cuaderno de Obra digital**  

---

## 📋 Novedades y Ajustes de la Versión 2

1. **Ciclo de Vida Oficial Único:**
   - Estados oficiales en BD y API: `REGISTRADO`, `OBSERVADO` y `CERRADO`.
   - `BORRADOR` existe exclusivamente en el dispositivo móvil (Room local).
   - Indicadores calculados (no se guardan en la columna `estado`): *Consulta sin absolver* y *Plazo vencido*.
   - Se eliminaron definitivamente términos en desuso (`PENDIENTE_SINCRONIZACION`, `EMITIDO`, `ABSUELTO`, `CONCLUIDO`).

2. **Integridad Transaccional e Idempotencia:**
   - Separación estricta entre `uuid_operacion` (generado por Android para reintentos y trabajo offline) y `numero_correlativo` (generado única y consecutivamente por MySQL bajo `SELECT ... FOR UPDATE` sobre la fila de la obra).
   - Respuestas ante reintento de sincronización con mismo UUID: `200 OK` devolviendo el asiento ya registrado sin consumir nuevo número ni duplicar.

3. **Geocerca Circular Rigurosa (Sección 8):**
   - Centro `(latitud, longitud)` y `radio_metros` definidos por frente de trabajo.
   - Cumplimiento de la regla: **`d + a ≤ r`** (donde $d$ es la distancia geodésica Haversine, $a$ la precisión reportada por el GPS y $r$ el radio del frente).
   - Detección y rechazo de lecturas simuladas (`es_mock = true`) y lecturas con más de 60 segundos de antigüedad.

4. **Sellado Criptográfico e Inalterabilidad con QR (Sección 9):**
   - Al formalizar el paso a `CERRADO`: cálculo del SHA-256 sobre el documento canónico JSON ordenado (incluye metadatos, respuestas, incidencias y huella SHA-256 de evidencias).
   - Generación de `token_verificacion` aleatorio seguro de 128 bits.
   - Firma `sello_hmac = HMAC-SHA256(SITELOG_SELLO_KEY, token + "|" + hash)`.
   - Endpoint público `/verificar/<token>` con límite de tasa (rate limiting) que recalcula en vivo y dictamina: `VÁLIDO`, `ALTERADO` o `NO_ENCONTRADO`.

5. **Triggers de Inmutabilidad en Base de Datos (MySQL InnoDB):**
   - Triggers `BEFORE UPDATE` y `BEFORE DELETE` en `sql/sitelog.sql` y `sql/triggers.sql` que impiden editar el contenido sustantivo de asientos registrados y bloquean cualquier alteración en asientos cerrados.

---

## 📂 Estructura del Backend

```text
api/
├── app.py                    # Punto de entrada: fábrica de la app, Blueprints, errores JSON y comandos CLI
├── config.py                 # Configuración por entorno (desarrollo, pruebas, producción)
├── database.py               # Instancias de SQLAlchemy, JWTManager y CORS
├── models/                   # Entidades SQLAlchemy (usuario, obra, frente, asiento, respuesta, incidencia…)
├── routes/                   # Capa HTTP: *_routes.py (auth, obra, asiento, incidencia, supervision, usuario, verificacion)
├── services/                 # Lógica de negocio: *_service.py (estados, correlativo, geocerca, sello, ficha, reporte, FCM)
├── repositories/             # Acceso a datos: *_repository.py
├── utils/                    # response.py (formato único), decoradores de rol, geocerca, rate limit, tiempo
├── firebase/
│   └── fcm.py                # Envío de notificaciones push (firebase-admin)
├── scripts/
│   ├── db_setup.py           # Instalación de los triggers de inmutabilidad
│   └── seed.py               # Datos de demostración con sellos HMAC válidos
├── sql/
│   ├── sitelog.sql           # DDL completo: tablas, UNIQUE y triggers
│   └── triggers.sql          # Triggers de inmutabilidad
├── postman/
│   └── SiteLog_Pruebas_por_Rol.postman_collection.json  # 46 peticiones organizadas por rol
├── tests/
│   └── test_api.py           # 26 pruebas con pytest
├── uploads/                  # Fotos de evidencia (no se versiona)
├── secrets/                  # Credencial de Firebase (no se versiona)
├── requirements.txt          # Dependencias principales
├── requirements-dev.txt      # Dependencias para pruebas
├── requirements-fcm.txt      # Dependencia opcional de Firebase Admin
└── .env.example              # Plantilla de variables de entorno
```

---

## ⚙️ Instalación y Puesta en Marcha

### 1. Requisitos Previos
- Python 3.10 o superior (compatible con Python 3.11 / 3.12 / 3.13 / 3.15).
- Servidor MySQL 8.0+ o MariaDB 10.5+ (ej. vía XAMPP, WampServer o servicio local en puerto 3306).

### 2. Configuración del Entorno Virtual y Dependencias
```bash
# Crear entorno virtual
python -m venv venv

# Activar en Windows PowerShell
.\venv\Scripts\Activate.ps1

# Activar en Windows CMD
.\venv\Scripts\activate.bat

# Instalar dependencias
pip install -r requirements.txt
pip install -r requirements-dev.txt
```

### 3. Configuración del archivo `.env`
Copia `.env.example` como `.env` y configura los accesos a tu base de datos y la clave del sello HMAC:
```ini
FLASK_ENV=development
FLASK_DEBUG=True
PORT=5000

SECRET_KEY=clave_secreta_flask_desarrollo
JWT_SECRET_KEY=clave_secreta_jwt_desarrollo
JWT_ACCESS_TOKEN_EXPIRES=86400

# Clave secreta del servidor para el sello HMAC-SHA256 (nunca exponer en repositorio ni BD)
SITELOG_SELLO_KEY=mi_clave_secreta_para_sello_hmac_2026_segura
PANEL_BASE_URL=http://localhost:8080

DB_HOST=localhost
DB_PORT=3306
DB_USER=root
DB_PASSWORD=
DB_NAME=sitelog_db
```

### 4. Inicialización y Carga de Datos Semilla
Ejecuta los comandos CLI provistos en `app.py`:

```bash
# 1. Crear la base de datos sitelog_db, las 9 tablas y los triggers de inmutabilidad
flask init-db

# 2. Poblar con los datos de demostración
flask seed-db
```

*(Si necesitas resetear completamente la base de datos en cualquier momento: `flask reset-db`)*

### 5. Ejecutar la API
```bash
flask run --host=0.0.0.0 --port=5000
# o directamente:
python app.py
```
Health Check disponible en: `GET http://localhost:5000/api/health`

---

## 👥 Credenciales de Prueba (Demostración Oficial)

| Rol | Correo | Contraseña | Obra a su cargo |
|---|---|---|---|
| Administrador | `admin@sitelog.pe` | `admin123` | Todas (registra obras y frentes, asigna responsables) |
| Residente | `residente@sitelog.pe` | `residente123` | OBRA-2026-CHIC-01 (y ve PIM-02 como obra anterior, solo lectura) |
| Supervisor | `supervisor@sitelog.pe` | `supervisor123` | OBRA-2026-CHIC-01 (y ve PIM-02 como obra anterior, solo lectura) |
| Residente | `residente2@sitelog.pe` | `residente123` | OBRA-2026-PIM-02 |
| Supervisor | `supervisor2@sitelog.pe` | `supervisor123` | OBRA-2026-PIM-02 |
| Residente | `residente3@sitelog.pe` | `residente123` | Libre: para asignarlo a una obra nueva |
| Supervisor | `supervisor3@sitelog.pe` | `supervisor123` | Libre: para asignarlo a una obra nueva |

Regla: un Residente o un Supervisor solo puede estar a cargo de **una obra no concluida a la vez**. Cuando el
Administrador lo cambia de obra, sigue viendo la obra anterior en **solo lectura** (no registra ni responde).

Si la base se creó con una versión anterior, ejecute `flask --app app.py migrar-db` (agrega
`obras.id_administrador` y la tabla `asignaciones_obra` con el historial de responsables).

---

## 🧪 Pruebas Automatizadas (Pytest)

Se incluye una batería completa de pruebas que valida el 100% de los flujos críticos (roles, geocerca, correlativos, idempotencia, transiciones prohibidas, generación de sello HMAC y detección de adulteraciones):

```bash
pytest -q
```
*(Resultado: **26 pruebas superadas**).*

---

## 🛡️ Demostración (Panel web y detección de asiento alterado)

El panel web está en la carpeta `panel-web/` de este repositorio, como proyecto independiente. Consume esta misma
API con JWT y no toca la base de datos. Ver su `README.md`.

```bash
cd ../panel-web
python servidor.py          # http://localhost:8080
```

El QR de cada ficha contiene `PANEL_BASE_URL/verificar/{token}`, así que al escanearlo se abre la página pública del
panel, que llama a `GET /verificar/{token}`.

1. Con el panel abierto, entra a una obra, filtra los asientos **Cerrados** y pulsa **Verificar sello** en uno: **VÁLIDO**.
2. Altera a propósito **otro** asiento cerrado, como haría un atacante con acceso root a MySQL:
   ```bash
   flask --app app.py demo-alterar <token>
   ```
3. Abre `http://localhost:8080/verificar/<token>`: **ALTERADO**, con el hash guardado y el recalculado distintos.
   La API responde `{"status": true, "message": "...", "data": {"resultado": "ALTERADO", "hash_coincide": false, ...}}`.

