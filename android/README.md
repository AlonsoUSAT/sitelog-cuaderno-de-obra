# 📱 SiteLog - Aplicación Móvil Android (Cuaderno de Obra Digital)

> **Sistema móvil para la gestión y trazabilidad del Cuaderno de Obra digital con soporte Offline-First, geocercas circulares y sellado criptográfico.**  

---

## 📑 Tabla de Contenidos

1. [Visión General del Proyecto](#-visión-general-del-proyecto)
2. [Arquitectura del Software (MVVM + Offline-First)](#-arquitectura-del-software-mvvm--offline-first)
3. [Stack Tecnológico y Dependencias](#-stack-tecnológico-y-dependencias)
4. [Estructura de Carpetas del Proyecto](#-estructura-de-carpetas-del-proyecto)
5. [Reglas de Negocio Oficiales (Versión 2)](#-reglas-de-negocio-oficiales-versión-2)
6. [Guía de Puesta en Marcha para el Nuevo Desarrollador](#-guía-de-puesta-en-marcha-para-el-nuevo-desarrollador)
   - [Paso 1: Levantar el Backend y la Base de Datos](#paso-1-levantar-el-backend-y-la-base-de-datos)
   - [Paso 2: Conectar la App con la API (USB, Emulador o WiFi)](#paso-2-conectar-la-app-con-la-api-usb-emulador-o-wifi)
   - [Paso 3: Abrir y Compilar en Android Studio](#paso-3-abrir-y-compilar-en-android-studio)
7. [Credenciales y Usuarios de Prueba](#-credenciales-y-usuarios-de-prueba)
8. [Paleta y Modo Oscuro](#-paleta-y-modo-oscuro)
9. [Estado de Avance y Roadmap de Tareas](#-estado-de-avance-y-roadmap-de-tareas)
10. [Convenciones de Código y Flujo de Colaboración](#-convenciones-de-código-y-flujo-de-colaboración)

---

## 🎯 Visión General del Proyecto

**SiteLog** es una solución móvil diseñada para ingenieros residentes y supervisores de construcción que reemplaza los libros de obra físicos en papel por un cuaderno de obra digital legalmente respaldado, inmutable y operable en zonas remotas sin conectividad celular continua.

### Capacidades Principales
- **Operación Offline-First:** Los asientos se registran en SQLite local (Room) y se encolan para sincronización en segundo plano con **WorkManager** cuando se detecta conexión.
- **Geocercas Circulares Rigurosas:** Validación matemática en campo ($d + a \le r$) para impedir el registro de asientos fuera del perímetro de la obra o con coordenadas falsas (*mock locations*).
- **Inmutabilidad y Sellado Criptográfico:** Cada asiento formalizado es firmado con HMAC-SHA256 y vinculado a un token aleatorio seguro de 128 bits con código QR para validación pública inmediata.
- **Trazabilidad de Plazos y Consultas:** Alertas automáticas para supervisión de consultas con límite perentorio de absolución según normativa.

---

## 🏛️ Arquitectura del Software (MVVM + Offline-First)

El proyecto sigue esta arquitectura: **Single-Activity + Fragments + MVVM**, con Navigation Component.

```text
┌──────────────────────────────────────────────────────────────┐
│ UI          MainActivity (Toolbar + NavHostFragment)          │
│             LoginFragment · ObrasFragment · Adapters          │
└──────────────────────────────┬───────────────────────────────┘
                               │ observa LiveData / envía eventos
┌──────────────────────────────▼───────────────────────────────┐
│ ViewModel   LoginViewModel · ObrasViewModel (+ ObrasUiState)  │
│             MainViewModel (sesión global)                     │
└──────────────────────────────┬───────────────────────────────┘
                               │ Resource<T> (Loading/Success/Error)
┌──────────────────────────────▼───────────────────────────────┐
│ Repository  data/repository: Auth · Obra · Asiento · …        │
│             (única puerta de acceso a datos)                  │
└───────────────┬──────────────────────────────┬───────────────┘
┌───────────────▼──────────────┐ ┌─────────────▼────────────────┐
│ Room (SQLite)                │ │ Retrofit + OkHttp + Gson      │
│ Entities · DAOs · Database   │ │ ApiService · DTOs · AppError  │
└──────────────────────────────┘ └──────────────────────────────┘
```

### Principios
1. **Un Fragment no llama a la API ni a Room**: todo pasa por ViewModel → Repository.
2. **Offline-First**: la UI observa Room; la respuesta remota solo actualiza Room (`ObraDao.reemplazarCache` en una transacción, con *upsert* para no disparar borrados en cascada).
3. **Estados de UI explícitos**: Loading, Content, Empty, Error con «Reintentar» y Offline con caché (`ObrasUiState`).
4. **Errores HTTP tipados**: `ApiErrorMapper` convierte 400/401/403/404/409/422/5xx/timeout/sin red en `AppError`; los textos están en `strings.xml`.
5. **JWT centralizado**: `RetrofitClient.AuthInterceptor` agrega `Authorization: Bearer` y, ante un 401 con token, cierra la sesión y la app vuelve al Login.
6. **Mismos valores en todas las capas** (sección 5.4): enums `EstadoAsiento`, `TipoAsiento`, `Rol` y `EstadoObra`.

---

## 🛠️ Stack Tecnológico y Dependencias

- **Lenguaje:** Java 11 · **AGP** 9.4.1 · **Gradle** 9.6.0
- **Compile/Target SDK:** 37 · **Min SDK:** 24 (Android 7.0)
- **UI:** Material Components 1.14.0 (Views/XML + ViewBinding), AppCompat 1.8.0, SwipeRefreshLayout 1.2.0; recursos `values-w600dp` para tablet y horizontal
- **Jetpack:** Lifecycle (ViewModel/LiveData) 2.9.0 · Room 2.8.5 · WorkManager 2.10.0 · Navigation 2.10.0
- **Red:** Retrofit 3.0.0 + Gson · OkHttp Logging Interceptor 4.12.0 (solo en *debug*, cabecera `Authorization` oculta)
- **Servicios del dispositivo:** Play Services Maps 20.1.0 y Location 21.3.0 · Firebase Messaging (BoM 35.1.0) · ZXing 3.5.3 / Journeyapps 4.3.0 · Glide 4.16.0
- **Tipografía:** Inter 4.1 (Regular, Medium y SemiBold en `res/font/`; licencia SIL OFL 1.1 en `licencias/Inter-OFL-1.1.txt`). Escala de 6 tamaños (12 · 14 · 16 · 20 · 24 · 32 sp) en `values/themes.xml`; cifras tabulares (`tnum`) en indicadores, N.º y fechas, y abreviatura de cifras con `util/FormatoNumero`.
- **Pruebas:** JUnit 4.13.2 (`app/src/test`)

> Las versiones exactas están en `gradle/libs.versions.toml`.

---

## 📁 Estructura de Carpetas del Proyecto

```text
android/
├── app/
│   ├── build.gradle.kts                 # BASE_URL, export de esquemas Room y tarea adbReverse
│   ├── schemas/                         # Esquema exportado de cada versión de Room (migraciones)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Permisos y única Activity (cleartext solo en debug)
│       │   ├── java/pe/edu/usat/sitelog/
│       │   │   ├── MainActivity.java    # Única Activity: Toolbar + NavHostFragment
│       │   │   ├── adapter/             # ObraAdapter, AsientoAdapter, FrenteAdapter (RecyclerView)
│       │   │   ├── data/
│       │   │   │   ├── local/
│       │   │   │   │   ├── dao/         # ObraDao, FrenteDao, AsientoDao, IncidenciaDao, OperacionPendienteDao
│       │   │   │   │   ├── database/    # SiteLogDatabase (v4) + migraciones (2→3, 3→4)
│       │   │   │   │   └── relation/    # AsientoConEnvio, IncidenciaConEnvio (registro + estado de su operación)
│       │   │   │   ├── model/           # Entidades Room (Obra, Frente, Asiento, Incidencia, OperacionPendiente) y enums
│       │   │   │   ├── remote/
│       │   │   │   │   ├── RetrofitClient.java  # OkHttp + AuthInterceptor (JWT)
│       │   │   │   │   ├── api/         # ApiService, RecursosProtegidos (foto/ficha con JWT)
│       │   │   │   │   ├── dto/         # request/ y response/ (ApiResponse<T> = {data, message, status})
│       │   │   │   │   └── error/       # AppError, ApiErrorMapper
│       │   │   │   ├── repository/      # Auth, Obra, Asiento, Incidencia, Verificacion y SupervisionRepository
│       │   │   │   ├── location/        # UbicacionLiveData (FusedLocationProviderClient)
│       │   │   │   └── mapper/          # ObraMapper, AsientoMapper, IncidenciaMapper (DTO ⇄ entidad)
│       │   │   ├── fcm/                 # SiteLogMessagingService, NotificacionesHelper, DeepLinkAsiento
│       │   │   ├── sharedpreferences/   # SessionManager (JWT), FcmTokenManager, SyncPreferences, KpiCache, AparienciaPreferences
│       │   │   ├── ui/                  # Una carpeta por pantalla: Fragment + ViewModel (+ UiState)
│       │   │   │   ├── main/            # MainViewModel (sesión global)
│       │   │   │   ├── bienvenida/      # BienvenidaFragment: logo animado y «Comenzar» (solo la primera apertura)
│       │   │   │   ├── auth/            # LoginFragment, LoginViewModel
│       │   │   │   ├── obras/           # ObrasFragment, ObrasViewModel, ObrasUiState
│       │   │   │   ├── obradetalle/     # ObraDetalleFragment/ViewModel (lista + filtros)
│       │   │   │   ├── asignacion/      # AsignacionDialogFragment/ViewModel: el Administrador asigna Residente y Supervisor
│       │   │   │   ├── obranueva/       # NuevaObraFragment/ViewModel: el Administrador registra una obra con sus responsables
│       │   │   │   ├── frente/          # FrenteDialogFragment/ViewModel: agregar un frente con su geocerca
│       │   │   │   ├── usuarios/        # UsuariosFragment, NuevoUsuarioFragment: cuentas (Administrador)
│       │   │   │   ├── pendientes/      # PendientesFragment/ViewModel: asientos que esperan una acción del usuario (pestaña)
│       │   │   │   ├── perfil/          # PerfilFragment/ViewModel: sesión, sincronización, tema y cierre de sesión (pestaña)
│       │   │   │   ├── asiento/registro/# RegistroAsientoFragment/ViewModel (formulario + geocerca)
│       │   │   │   ├── asiento/detalle/ # AsientoDetalleFragment/ViewModel (respuestas, incidencias, historial, acciones)
│       │   │   │   ├── incidencia/      # RegistroIncidenciaFragment/ViewModel (cámara/galería + compresión)
│       │   │   │   ├── ficha/           # FichaFragment (ficha HTML con QR, imprimir / PDF)
│       │   │   │   ├── verificacion/    # VerificacionFragment/ViewModel (lector QR ZXing + resultado)
│       │   │   │   ├── mapa/            # MapaObraFragment/ViewModel, CapasMapa (Módulo 7)
│       │   │   │   ├── supervision/     # PanelSupervisionFragment/ViewModel (KPIs contractuales)
│       │   │   │   └── common/          # AsientoUi, BannerSync, GeocercaUi, MensajesNavegacion, ViewModelFactories
│       │   │   ├── sync/                # Sincronización: ProcesadorCola, SyncAsientosWorker, SyncScheduler, ResultadoCola
│       │   │   ├── domain/              # Reglas puras: GeocercaValidator, ReglasAsiento, TokenQr, ComoLlegar
│       │   │   └── util/                # Resource, ResultCallback, Event, AppExecutors,
│       │   │                            # NetworkMonitor, FechaUtils, ImagenUtils, Constants
│       │   └── res/
│       │       ├── navigation/nav_graph.xml   # login → obras → obraDetalle → registro / detalle de asiento
│       │       ├── menu/menu_main.xml         # Cerrar sesión
│       │       ├── layout/                    # Pantallas (fragment_*), tarjetas (item_*), estados (view_*)
│       │       ├── drawable/                  # Íconos vectoriales (Material Icons)
│       │       ├── values/                    # colors, dimens, strings (con plurals), themes
│       │       └── values-night/colors.xml    # Paleta para modo oscuro
│       └── test/java/pe/edu/usat/sitelog/     # Tests unitarios (geocerca, reglas, fechas, errores, UI state)
├── gradle/libs.versions.toml            # Catálogo de versiones
├── local_env.properties                 # BASE_URL y MAPS_API_KEY (por desarrollador, NO se versiona)
└── local_env.properties.example         # Plantilla sin secretos para nuevos desarrolladores
```

### Flujo del asiento en la app (Paso 3)

```text
[Nuevo asiento] ──Guardar borrador──▶ BORRADOR (Room, editable, uuid_operacion generado)
       │                                     │
       └──────────Confirmar envío────────────┤  requiere geocerca válida: d + a ≤ r,
                                             │  sin mock y lectura de ≤ 60 s
                                             ▼
                          OperacionPendiente = PENDIENTE  («S/N — pendiente de envío»)
                                             │  POST /asientos (mismo uuid en cada reintento)
             ┌───────────────────────────────┼───────────────────────────────┐
         201/200                       5xx / timeout / sin red            4xx (422 geocerca…)
             ▼                               ▼                               ▼
  REGISTRADO + N.º correlativo       sigue PENDIENTE: WorkManager       RECHAZADO: el borrador
  (SINCRONIZADO)                     reintenta con backoff exponencial  vuelve a ser editable
```

- La lista de asientos se descarga completa (`GET /obras/{id}/asientos`) y **se filtra en Room** por estado, tipo, plazo vencido y rango de fechas, así los filtros funcionan sin conexión.
- «Plazo vencido» y «Pendiente de envío» son **indicadores**, nunca estados del asiento.
- El detalle muestra solo las transiciones permitidas para el rol y el estado (`ReglasAsiento`): el Supervisor observa, absuelve o da conformidad a Notificaciones; el Residente da conformidad a Instrucciones y registra subsanaciones de sus asientos observados. El servidor vuelve a validar todo (409/422).
- Al refrescar una obra primero se envía la cola pendiente y luego se descargan obra, frentes y asientos.

### Sincronización en segundo plano

| Pieza | Responsabilidad |
| :--- | :--- |
| `sync/ProcesadorCola` | Envía la cola **en orden de confirmación**, bajo un *lock* (nunca dos envíos a la vez). Éxito → `SINCRONIZADO`; sin red/timeout/5xx/408/429 → sigue `PENDIENTE` y se detiene la cola; 4xx → `RECHAZADO` con su causa; 401 → se pausa hasta el próximo login. |
| `sync/SyncAsientosWorker` | Worker de WorkManager: `success` si la cola quedó procesada, `retry` ante errores temporales, `failure` si el JWT expiró. |
| `sync/SyncScheduler` | Trabajo único `sync_operaciones_pendientes` con `NetworkType.CONNECTED` y `BackoffPolicy.EXPONENTIAL` (30 s, 60 s, 120 s…). Persiste aunque se cierre la app o se reinicie el teléfono. |
| `data/local/prefs/SyncPreferences` | Resultado de la última sincronización (fecha, enviados, rechazados, origen). |
| `ui/common/BannerSync` | Banner en «Mis obras» y en el detalle: sin conexión, «Sincronizando…», N pendientes y última sincronización. |

**Cuándo se programa el envío:** al confirmar un asiento sin red, al abrir la app, al iniciar sesión y siempre que un envío directo falle por un error temporal.

**Sesión y datos locales:** un JWT expirado **solo borra las credenciales**; los borradores y la cola se conservan y se reanudan al volver a iniciar sesión. Los datos locales se borran únicamente al **cerrar sesión** (con aviso si hay asientos sin enviar) o si inicia sesión **otro usuario**.

#### Guion de demostración de la sincronización
1. Con la app abierta en una obra, **detén Flask** (o activa el modo avión).
2. Redacta y confirma **dos asientos** en un frente válido: ambos quedan «S/N — pendiente de envío» y el banner muestra «2 asientos pendientes».
3. *(Opcional)* Abre uno y pulsa **Reintentar envío**: falla sin red y sigue pendiente, sin duplicarse.
4. **Vuelve a levantar Flask** (o quita el modo avión): WorkManager los envía solo; reciben **correlativos consecutivos** y aparece «2 asientos pendientes se sincronizaron en segundo plano».
5. En el detalle de uno de ellos pulsa **Probar idempotencia** (solo en *debug*): el servidor responde **HTTP 200 con el mismo N.º**, sin crear un duplicado.

Para ver los intentos en Logcat: filtro `SyncAsientosWorker`.

### Notificaciones y supervisión

**Panel del Supervisor.** En «Mis obras», el ícono de panel (solo Supervisor y Administrador) abre los KPIs de `GET /supervision/kpis-contractuales`: consultas sin absolver, plazos vencidos y por vencer en 48 h, incidencias abiertas, asientos por estado y obras por estado. La última consulta se guarda (`KpiCache`) para verse sin conexión, con la fecha de los datos.

**Notificaciones FCM con deep link.**

| Pieza | Implementación |
| :--- | :--- |
| Token | `FcmTokenManager` obtiene el token y lo registra con `POST /auth/fcm-token` al iniciar sesión, al abrir la app y cuando Firebase lo rota (`onNewToken`). Al cerrar sesión se desasocia con `DELETE /auth/fcm-token`. |
| Recepción | `SiteLogMessagingService`: en primer plano construye la notificación; en segundo plano la muestra el sistema con el canal «Asientos y plazos» e ícono propio (meta-data del manifest). |
| Eventos | Nueva consulta, nueva instrucción, asiento observado, asiento cerrado, plazo por vencer / vencido e incidencia crítica (título según `tipo`). |
| Deep link | El payload `{tipo, id_asiento}` abre **detalle de obra → detalle del asiento**; si el asiento no está en Room se descarga. Si no hay sesión, se abre tras el login. |
| Permiso | `POST_NOTIFICATIONS` se pide en Android 13+ al llegar a «Mis obras». |

**Configurar Firebase (una vez por equipo):**
1. En [Firebase Console](https://console.firebase.google.com) crea un proyecto y agrega una app Android con el paquete `pe.edu.usat.sitelog`.
2. Descarga `google-services.json` y colócalo en `app/google-services.json` (está en `.gitignore`). Gradle aplica el plugin `com.google.gms.google-services` solo si el archivo existe; sin él, la app compila y funciona igual, sin push.
3. En el backend: *Configuración del proyecto → Cuentas de servicio → Generar nueva clave privada*, guarda el JSON fuera del repositorio, instala `pip install -r requirements-fcm.txt` y define `FIREBASE_CREDENTIALS=<ruta al JSON>` en `.env`.
4. Sin credenciales el backend registra cada evento en `notificaciones_log` como `SKIPPED_SIN_CREDENCIALES`.

**Probar el deep link sin Firebase** (simula tocar una notificación con la app en segundo plano):

```bash
adb shell am start -n pe.edu.usat.sitelog/.ui.main.MainActivity --es id_asiento 7 --es tipo ASIENTO_OBSERVADO
```

### Mapa de obra y geocercas (Paso 6 · Módulo 7)

Desde el detalle de una obra → ícono de mapa.

| Función | Implementación |
| :--- | :--- |
| Mapa de obra | Google Maps SDK: cada frente con su **círculo real de geocerca** (centro + radio) y marcador; la cámara encuadra todos los frentes. |
| Asientos por estado | Marcadores azul (Registrado), ámbar (Observado), verde (Cerrado) y rojo (plazo vencido); el título indica N.º y tipo; al tocarlo se abre el detalle. |
| Capas (supervisión) | Chips para mostrar u ocultar frentes, Registrados, Observados, Cerrados o **solo plazo vencido** (`CapasMapa`). |
| Ubicación actual | Capa «Mi ubicación» (punto azul con círculo de precisión) con permiso en tiempo de ejecución. |
| Proximidad | Al tocar un frente: distancia al centro y la regla **d + a ≤ r** en vivo, con el mismo `GeocercaValidator` del formulario. |
| Cómo llegar | Abre Google Maps con indicaciones desde la posición actual (`ComoLlegar`), también desde el formulario de asiento. |

**API key de Google Maps.** Se configura en `local_env.properties` (no se versiona; ver `local_env.properties.example`):

```properties
MAPS_API_KEY=tu_api_key
```

Créala en Google Cloud Console → *APIs y servicios* → *Credenciales*, habilita **Maps SDK for Android** y restríngela al paquete `pe.edu.usat.sitelog` con la huella SHA-1 de tu keystore de debug (`./gradlew signingReport`). Sin key la app funciona igual: el mapa se reemplaza por la lista de frentes ordenados por distancia, con la misma tarjeta de proximidad y «Cómo llegar».

### Incidencias, evidencias y verificación QR

**Incidencias técnicas (Residente).** Desde el detalle de un asiento REGISTRADO u OBSERVADO → «Reportar incidencia»: tipo del catálogo (Retraso de proveedor, Vicio oculto, Clima adverso, Interferencia de terceros, Otro), descripción, impacto contractual y una foto.

| Paso | Implementación |
| :--- | :--- |
| Captura | Cámara (`TakePicture` + `FileProvider`, pide permiso `CAMERA`) o galería (`PickVisualMedia`, Photo Picker). |
| Compresión | `ImagenUtils`: submuestreo, lado máximo 1600 px, corrección de orientación EXIF y JPEG al 80 %, en segundo plano. Muestra miniatura, dimensiones y tamaño. |
| Envío | `ProcesadorCola` la sube en `multipart/form-data` (campo `fotos`) con su `uuid_operacion`. Sin red queda en Room con la foto local y WorkManager la envía después. |
| Integridad | El servidor calcula el **SHA-256** de cada foto; la app lo muestra en la tarjeta de la incidencia. |
| Seguimiento | El Supervisor la avanza **ABIERTA → EN_ATENCION → RESUELTA** (`PUT /incidencias/{id}/estado`). |

**Ficha imprimible (sección 9.2).** En un asiento CERRADO → «Ver ficha imprimible con QR»: la app carga `GET /asientos/{id}/ficha` (con JWT) y permite **Imprimir / Guardar PDF** con el servicio de impresión de Android.

**Verificación del QR (sección 9.3 / Flujo 4).** Ícono QR de la barra superior o «Verificar ficha impresa (QR)» en el login (no requiere sesión). Se escanea el QR con ZXing o se escribe el token; `TokenQr` extrae el token de la URL `…/verificar/{token}` y la app consulta `GET /verificar/{token}`. Resultado: **VÁLIDO**, **ALTERADO** o **NO ENCONTRADO**, con hash sellado vs. recalculado, coincidencia del sello HMAC y la **versión sellada** (título, descripción y respuestas) para compararla con el papel.

**Room v4.** La cola `operaciones_pendientes` ahora apunta a un asiento **o** a una incidencia; la migración 3→4 recrea la tabla copiando las operaciones existentes, así que no se pierde nada pendiente.

> ✅ **Corrección aplicada en el backend:** los modelos SQLAlchemy declaraban las coordenadas, la precisión y el radio como `db.Float`, y `create_all()` las creaba como `FLOAT` (precisión simple) aunque `sql/sitelog.sql` ya decía `DOUBLE`. MySQL devolvía 6 cifras significativas (`-79.84047` → `-79.8405`), el documento reconstruido no coincidía con el sellado y **todo asiento cerrado se verificaba como ALTERADO**; además la geocerca perdía ~11 m de precisión en longitud. Ahora son `db.Double` en `obra.py`, `frente.py` y `asiento.py`, con la prueba de regresión `test_coordenadas_son_double_en_mysql`. **Si tu base se creó antes de esta corrección, recréala** con `flask --app app.py reset-db` (borra los datos y vuelve a sembrar la demostración).

---

## ⚖️ Reglas de Negocio Oficiales (Versión 2)

Es crítico respetar las siguientes reglas para mantener coherencia con el backend:

1. **Ciclo de Vida Único de Asientos:**
   - `BORRADOR`: Existe **única y exclusivamente en Room** dentro del teléfono. Permite editar el contenido antes de enviarlo.
   - `REGISTRADO`: Asiento recibido y guardado formalmente por el servidor. **Su contenido es 100% inmutable** (protegido por triggers en MySQL).
   - `OBSERVADO`: El supervisor ha formulado una observación o solicitado aclaraciones formales.
   - `CERRADO`: Asiento formalizado, sellado criptográficamente y concluido.
   - *Nota:* "Consulta sin absolver" y "Plazo vencido" **no son estados**, son indicadores temporales calculados. Términos antiguos como *EMITIDO*, *ABSUELTO* o *CONCLUIDO* están **prohibidos**.

2. **Geocerca Circular Rigurosa:**
   - La app obtiene la coordenada $(lat, lon)$ y la precisión reportada $a$ (en metros) mediante el GPS del dispositivo.
   - Se calcula la distancia geodésica Haversine $d$ respecto al centro del frente de obra $(lat_{frente}, lon_{frente})$.
   - **Condición obligatoria:**
     $$\mathbf{d + a \le r}$$
     *(Donde $r$ es el radio en metros asignado al frente de obra).*
   - Si el GPS tiene baja precisión (ej. $a = 80$ m) o el usuario está en el borde exterior, la app debe bloquear el registro formal para evitar registros inválidos.
   - Se rechazan lecturas con `isFromMockProvider() == true` o con timestamp de más de 60 segundos de antigüedad.

3. **Separación de Identificadores (Idempotencia Offline):**
   - La app Android genera un `uuid_operacion` (`UUID.randomUUID().toString()`) al crear el asiento en Room.
   - Si la petición falla o se pierde la red a mitad de camino, WorkManager reintentará con **el mismo UUID**.
   - El servidor recibe el UUID y garantiza que no se dupliquen registros; si ya existía, responde con el asiento existente.
   - El `numero_correlativo` oficial (1, 2, 3...) **solo lo asigna el servidor** de forma transaccional y consecutiva bajo bloqueo (`SELECT ... FOR UPDATE`).

---

## 🚀 Guía de Puesta en Marcha para el Nuevo Desarrollador

Sigue estos 3 pasos para tener el ecosistema completo funcionando en tu máquina en menos de 10 minutos.

### Paso 1: Levantar el Backend y la Base de Datos

El backend en Flask se encuentra en la carpeta `api/` de este mismo repositorio.

1. **Asegúrate de tener MySQL corriendo** (vía XAMPP, WampServer o servicio nativo de Windows en el puerto `3306`).
2. Abre una terminal (PowerShell o CMD) y entra a la carpeta del backend:
   ```powershell
   cd SiteLogCompleto\api
   ```
3. Activa el entorno virtual:
   ```powershell
   .\venv\Scripts\Activate.ps1
   # Si PowerShell te bloquea la ejecución de scripts:
   # Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   ```
4. Si es la primera vez que configuras la base de datos o deseas regenerarla desde cero:
   ```powershell
   flask --app app.py init-db    # Crea las 9 tablas y los 13 triggers de inmutabilidad
   flask --app app.py seed-db    # Siembra usuarios, obras, frentes y asientos de demostración
   ```
5. Inicia el servidor:
   ```powershell
   python app.py
   ```
   *El servidor quedará escuchando en `http://127.0.0.1:5000`.*

---

### Paso 2: Conectar la App con la API (USB, Emulador o WiFi)

Configura cómo se comunicará tu dispositivo de prueba con el backend según tu caso:

La URL del backend **no está en el código Java**: se configura en `local_env.properties` (raíz del proyecto) y Gradle la expone como `BuildConfig.BASE_URL`. Después de cambiarla, sincroniza Gradle (*Sync Now*).

| Caso | `BASE_URL` en `local_env.properties` |
| :--- | :--- |
| **A. Teléfono por USB (recomendado)** — el `adb reverse` es automático (ver abajo) | `http://127.0.0.1:5000/` *(valor por defecto)* |
| **B. Emulador de Android Studio** | `http://10.0.2.2:5000/` |
| **C. Teléfono por WiFi** — misma red que la PC; IP con `ipconfig` | `http://192.168.1.X:5000/` |

> **`adb reverse` automático:** cuando `BASE_URL` apunta a `127.0.0.1`/`localhost`, la tarea Gradle `adbReverse` (definida en `app/build.gradle.kts`) se ejecuta antes de cada compilación debug (`Run 'app'`) y redirige el puerto en todos los teléfonos USB autorizados. Si no hay teléfono conectado, solo muestra un aviso y la compilación continúa. Para ejecutarla a mano: `./gradlew :app:adbReverse`. Requisito: aceptar en el teléfono el aviso «¿Permitir depuración USB?».

> **El puente se pierde** al desenchufar el cable, cuando Android Studio reinicia adb o al reiniciar la PC o el celular. Mientras falta, la app muestra «Sin conexión con el servidor» aunque la API esté encendida. Para no tener que rehacerlo a mano, deja abierto el vigilante, que lo vuelve a crear en ≤ 2 s cada vez que falta; la app se recupera sola en ≤ 3 s, o al instante si deslizas para actualizar o tocas el aviso:
>
> ```powershell
> powershell -ExecutionPolicy Bypass -File herramientas\puente_usb.ps1
> ```
>
> Se detiene con Ctrl+C. No hace falta con WiFi (caso C) ni en el emulador (caso B).

> El tráfico HTTP sin cifrar (*cleartext*) solo está permitido en la variante **debug**; en **release** se requiere HTTPS.

---

### Paso 3: Abrir y Compilar en Android Studio

1. Abre **Android Studio** (Koala / Ladybug o superior).
2. Selecciona **Open** y elige la carpeta `android/` del repositorio.
3. Espera a que Gradle descargue las dependencias y sincronice el proyecto (*Gradle Sync*).
4. Verifica que `local.properties` apunte correctamente a tu SDK de Android:
   ```properties
   sdk.dir=C\:\\Users\\TU_USUARIO\\AppData\\Local\\Android\\Sdk
   ```
5. Conecta tu teléfono o inicia tu emulador y presiona **Run 'app' (Shift + F10)**.

---

## 🔑 Credenciales y Usuarios de Prueba

La base de datos viene sembrada con las siguientes cuentas de prueba:

| Rol | Correo Electrónico | Contraseña | Datos Profesionales | Funcionalidad |
| :--- | :--- | :--- | :--- | :--- |
| **Residente de Obra** | `residente@sitelog.pe` | `residente123` | CIP: `142536` | Registro de asientos, consultas y solicitud de modificaciones. |
| **Supervisor de Obra** | `supervisor@sitelog.pe` | `supervisor123` | CIP: `098765` | Revisión, absolución de consultas, observaciones y cierre con sello QR. |
| **Administrador** | `admin@sitelog.pe` | `admin123` | Rol de Gestión | Creación de obras, asignación de ingenieros y auditoría global. |

---

## 🎨 Paleta y Modo Oscuro

La app usa una paleta propia en tonos naranja tostado, definida en `res/values/colors.xml`:

| Recurso (`@color/…`) | Modo claro | Modo oscuro | Uso |
| :--- | :---: | :---: | :--- |
| `primary` | `#A8461A` | `#FFAE85` | Texto destacado, íconos y botones |
| `secondary` | `#F28C5B` | `#FFAE85` | Rellenos y botón flotante |
| `accent_amber` | `#F7C948` | `#F7C948` | Acentos de advertencia |
| `crema_soft` | `#FDEBDD` | `#3A2A20` | Avisos y selección |
| `estado_borrador` | `#616161` | `#BDBDBD` | Borrador (gris) |
| `estado_registrado` | `#1D63B8` | `#8FC3FF` | Registrado (azul) |
| `estado_observado` | `#B45309` | `#FFB74D` | Observado (ámbar) |
| `estado_cerrado` | `#2E7D32` | `#81C784` | Cerrado (verde) |
| `plazo_vencido` | `#C62828` | `#EF9A9A` | Indicador «Plazo vencido» y errores |
| `background_light` / `surface_white` | `#F4F2EF` / `#FFFFFF` | `#171513` / `#24201D` | Fondo / tarjetas |
| `text_primary` / `text_secondary` | `#1C1B1A` / `#6B6560` | `#F5F2EE` / `#BDB6AF` | Textos |

Hay un único tema (`res/values/themes.xml`, `Theme.SiteLogApp` sobre `Theme.MaterialComponents.DayNight`); el modo oscuro solo redefine colores en `res/values-night/colors.xml`. Incluye estilos reutilizables (`Widget.SiteLog.Boton`, `Widget.SiteLog.Tarjeta`, `TextAppearance.SiteLog.*`).

---

## 📊 Estado de Avance y Roadmap de Tareas

```text
[X] Paso 1: Entorno, tema, Login JWT con validación local y SessionManager.
[X] Paso 2: Listado de obras con caché offline (Room + SwipeRefresh + banner offline).
[X] Refactor de calidad:
    ├── Single-Activity + Fragments + Navigation Component (login ⇄ obras).
    ├── Estados de UI Loading / Content / Empty / Error (Reintentar) / Offline.
    ├── Errores HTTP tipados y JWT expirado (401) → vuelta automática al Login.
    ├── Cierre de sesión: DELETE /auth/fcm-token + limpieza de sesión y caché Room.
    ├── Enums EstadoAsiento / TipoAsiento / Rol / EstadoObra (sección 5.4).
    ├── Textos en strings.xml (plurals), dimens y estilos; BASE_URL por entorno.
    └── Tests unitarios de errores, estados de UI y enums.
[X] Paso 3: Detalle de obra y asientos del Cuaderno de Obra:
    ├── Lista cronológica con filtros (estado, tipo, plazo vencido, fechas) en Room.
    ├── Chips de estado oficial: Borrador (gris), Registrado (azul), Observado (ámbar), Cerrado (verde).
    ├── Formulario con GPS (FusedLocation) y geocerca d + a ≤ r, mock y antigüedad ≤ 60 s.
    ├── BORRADOR local + cola OperacionPendiente (uuid_operacion, idempotencia, RECHAZADO editable).
    ├── Detalle con respuestas, vínculos, historial y sello (hash/token) de asientos cerrados.
    ├── Transiciones según rol: observar, absolver, conformidad y subsanación.
    └── Room v3 con migración real 2→3 y esquemas exportados en app/schemas.
[X] Paso 4: Sincronización en segundo plano con WorkManager:
    ├── SyncAsientosWorker con NetworkType.CONNECTED y backoff exponencial (30 s).
    ├── ProcesadorCola único (lock) para envío inmediato y en segundo plano, en orden.
    ├── Idempotencia por uuid_operacion (201 nuevo / 200 reintento) y demostración de reintento en debug.
    ├── Banner con pendientes, «Sincronizando…» y resultado de la última sincronización.
    └── JWT expirado conserva la cola; datos locales ligados al usuario dueño.
[X] Paso 5: Evidencias fotográficas y verificación de sellos QR:
    ├── Incidencias con foto (cámara/galería), compresión 1600 px + EXIF y envío multipart.
    ├── Incidencias offline en la misma cola de WorkManager (Room v4, migración 3→4).
    ├── Ciclo ABIERTA → EN_ATENCION → RESUELTA para el Supervisor; SHA-256 visible.
    ├── Ficha imprimible con QR (WebView autenticado + Imprimir / Guardar PDF).
    └── Lector QR (ZXing) y pantalla VÁLIDO / ALTERADO / NO ENCONTRADO con versión sellada.
[X] Paso 6: Google Maps y ubicación de obra (Módulo 7):
    ├── Geocerca circular de cada frente dibujada sobre el mapa.
    ├── Asientos por estado / plazo vencido con capas de supervisión.
    ├── Mi ubicación, proximidad d + a ≤ r en vivo y «Cómo llegar».
    └── API key fuera del código (local_env.properties) y modo sin mapa.
[X] Paso 7: Notificaciones y supervisión:
    ├── Panel del Supervisor con KPIs contractuales y copia offline.
    ├── FCM: registro/rotación del token, canal propio y permiso de Android 13+.
    ├── Deep link de la notificación → detalle de obra → detalle del asiento.
    └── Firebase opcional en compilación (google-services.json fuera del repositorio).
[X] Paso 8: Panel web de monitoreo y verificación — carpeta panel-web/:
    ├── Consume la misma API con JWT (sin acceso a la BD); formato único {data, message, status}.
    ├── KPIs contractuales, obras, asientos con filtros, incidencias con fotos y SHA-256.
    ├── Mapa Leaflet/OpenStreetMap con geocercas de frentes y asientos por estado.
    ├── Actualización periódica cada 30 s sin recargar la página.
    └── Página pública /verificar/{token} (destino del QR): VÁLIDO / ALTERADO / NO ENCONTRADO.
```

---

## 🤝 Convenciones de Código y Flujo de Colaboración

Si vas a contribuir código al repositorio, por favor sigue estos lineamientos:

1. **Nomenclatura Java:**
   - Clases y Entidades: `PascalCase` (ej. `AsientoRepository`, `RegistroAsientoActivity`).
   - Métodos y Variables: `camelCase` (ej. `obtenerObras()`, `esUbicacionValida`).
   - Constantes: `UPPER_SNAKE_CASE` (ej. `ESTADO_REGISTRADO`, `MAX_ACCURACY_METERS`).
2. **Nomenclatura de Recursos XML:**
   - Layouts de Activity: `activity_*.xml` (ej. `activity_registro_asiento.xml`).
   - Layouts de Item de lista: `item_*.xml` (ej. `item_asiento.xml`).
   - Drawables / Fondos: `bg_*.xml` o `ic_*.xml`.
   - Strings: Utilizar siempre `res/values/strings.xml`, no hardcodear textos en Java ni en XML.
3. **Manejo de Base de Datos (Room):**
   - **Nunca** ejecutar consultas de Room en el hilo principal (`Main Thread`). Utilizar siempre `Executors.newSingleThreadExecutor()` o los repositorios correspondientes.
4. **Pruebas:** ejecutar `./gradlew :app:testDebugUnitTest` antes de cada commit.
5. **Flujo de Git:**
   - Rama principal: `main`.
   - Crear ramas descriptivas para nuevas funcionalidades:
     - `feature/asientos-ui`
     - `feature/geofence-service`
     - `feature/workmanager-sync`
     - `feature/qr-scanner`
   - Realizar commits atómicos y claros (ej. `feat: agregar formulario de registro de asiento con geocerca`).

---

### 📞 Autor
- **Fernando A. Hernández León**
- **Backend:** carpeta `api/` de este repositorio (Flask / MySQL)
