# SiteLog — Cuaderno de Obra digital

App Android para llevar el **Cuaderno de Obra** desde el frente de trabajo, incluso sin señal.
Incluye una API REST (Flask + MySQL) y un panel web.

## Demo

<p align="center">
  <a href="https://youtu.be/heyp7uVKpAw">
    <img src="docs/demo/sitelog_demo.gif" width="300"
         alt="Registro con geocerca, envío sin conexión y verificación del sello con QR en SiteLog">
  </a>
</p>

<p align="center"><b><a href="https://youtu.be/heyp7uVKpAw">▶ Ver el video completo en YouTube (3:15)</a></b><br>
<sub>o descárgalo en <a href="docs/demo/SiteLog_demo.mp4">MP4</a></sub></p>

## Funcionalidades

- **Tres roles:** Administrador, Residente y Supervisor.
- **Geocercas:** solo se registra dentro del radio del frente de obra.
- **Modo sin conexión:** los asientos se guardan en el celular y se envían solos al volver la red.
- **Asientos sellados:** SHA-256 + HMAC, verificables con un código QR.
- **Incidencias con foto** y **notificaciones push**.
- **Panel web** de monitoreo con mapa de frentes.

## Tecnologías

- **Android:** Java · MVVM · Room · Retrofit · WorkManager · FCM · Google Maps
- **API:** Python · Flask · SQLAlchemy · JWT · MySQL
- **Panel web:** HTML · CSS · JavaScript · Leaflet

Diagramas: [arquitectura](docs/diagramas/1_arquitectura.png) · [modelo de datos](docs/diagramas/2_modelo_er.png) ·
[ciclo del asiento](docs/diagramas/3_estados_asiento.png) · [sincronización](docs/diagramas/4_flujo_sincronizacion.png)

## Estructura del repositorio

| Carpeta | Contenido | Documentación |
|---|---|---|
| [`android/`](android/) | App Android | [android/README.md](android/README.md) |
| [`api/`](api/) | API REST, script SQL, colección Postman y contrato de la API | [api/README.md](api/README.md) · [CONTRATO_API.md](api/CONTRATO_API.md) |
| [`panel-web/`](panel-web/) | Panel web de monitoreo y página pública `/verificar/{token}` | [panel-web/README.md](panel-web/README.md) |
| [`docs/`](docs/) | Diagramas y video de demostración | — |

## Requisitos previos

| Herramienta | Versión | Para qué |
|---|---|---|
| Windows 10/11 con PowerShell | — | Los comandos de esta guía son para PowerShell |
| Python | 3.10 o superior | API REST y panel web. Comprueba con `python --version` |
| MySQL | 8.0 o superior (o MariaDB 10.5+, por ejemplo con XAMPP) | Base de datos, encendida en el puerto 3306 con un usuario que pueda crear bases (por ejemplo `root`) |
| Android Studio | Una versión que admita el plugin **AGP 9.4.1** (incluye el JDK y el SDK de Android). Si al abrir el proyecto dice «Latest supported version is AGP X» con una X menor, actualiza Android Studio | Compilar e instalar la app |
| Celular Android o emulador | Android 7.0 o superior | Ejecutar la app. El celular necesita «Depuración USB» activa |

## Instalación paso a paso

Ejecuta los comandos en **PowerShell**, desde la carpeta principal del proyecto salvo que el paso diga otra cosa.

### 1. Obtener el código

```powershell
git clone https://github.com/AlonsoUSAT/sitelog-cuaderno-de-obra.git
cd sitelog-cuaderno-de-obra
```

Si lo descargas como ZIP, extráelo («Extraer todo») en una ruta corta y sin espacios ni tildes, por ejemplo
`C:\Proyectos\`. No trabajes dentro del ZIP.

### 2. Configurar la API: archivo `.env`

```powershell
cd api
Copy-Item .env.example .env
```

Genera **tres claves distintas** ejecutando este comando tres veces:

```powershell
python -c "import secrets; print(secrets.token_hex(32))"
```

Abre `api/.env` con un editor de texto y completa estas líneas:

| Variable | Qué poner |
|---|---|
| `SECRET_KEY` | La primera clave generada |
| `JWT_SECRET_KEY` | La segunda clave generada |
| `SITELOG_SELLO_KEY` | La tercera clave generada. **Es obligatoria**: sin ella `seed-db` falla y no se puede cerrar (sellar) ningún asiento |
| `DB_USER` / `DB_PASSWORD` | El usuario y la contraseña de tu MySQL (con XAMPP suele ser `root` sin contraseña) |

El resto puede quedar como está. **No cambies `SITELOG_SELLO_KEY` después de cargar datos**: los asientos ya
cerrados se verificarían como ALTERADOS.

### 3. Instalar dependencias y crear la base de datos

Dentro de `api/`:

```powershell
python -m venv venv
.\venv\Scripts\Activate.ps1
pip install -r requirements.txt -r requirements-fcm.txt -r requirements-dev.txt
```

Si PowerShell responde «la ejecución de scripts está deshabilitada en este sistema», ejecuta una vez el comando
de abajo y vuelve a activar el entorno con `.\venv\Scripts\Activate.ps1`:

```powershell
Set-ExecutionPolicy -Scope CurrentUser RemoteSigned
```

Con el entorno activo (el prompt empieza con `(venv)`):

```powershell
flask --app app.py init-db
flask --app app.py seed-db
```

Debe aparecer `[OK] ... 13 triggers de inmutabilidad instalados.` y luego `[OK] Datos de demostración cargados.`
Para volver a empezar desde cero: `flask --app app.py reset-db --yes`.

### 4. Encender la API

```powershell
python app.py
```

Déjala abierta y comprueba que `http://localhost:5000/api/health` responde «API operativa».

### 5. Encender el panel web (opcional)

En **otra** ventana de PowerShell, desde la carpeta principal (no necesita instalar nada):

```powershell
cd panel-web
python servidor.py
```

Abre `http://localhost:8080` e inicia sesión con una cuenta de demostración.

### 6. Compilar e instalar la app

1. Android Studio → **File → Open** → elige la carpeta `android/` (no la carpeta principal) → «Trust Project».
   La primera vez Gradle descarga las dependencias: necesita internet y tarda unos minutos.
2. Dentro de `android/`, copia `local_env.properties.example` como `local_env.properties` y ajusta `BASE_URL`:

   | Cómo ejecutas la app | `BASE_URL` |
   |---|---|
   | Celular conectado por USB | `http://127.0.0.1:5000/` (Android Studio configura `adb reverse` al compilar) |
   | Emulador de Android Studio | `http://10.0.2.2:5000/` |
   | Celular por Wi-Fi (misma red que la PC) | `http://IP_DE_TU_PC:5000/` (la IP sale con `ipconfig`) |

   `MAPS_API_KEY` es opcional: sin ella la app muestra los frentes como lista en vez de mapa.
3. Pulsa «Sync Now», elige el dispositivo y pulsa **▶ Run**.

## Cuentas de demostración

| Rol | Correo | Contraseña | Obra a su cargo |
|---|---|---|---|
| Administrador | `admin@sitelog.pe` | `admin123` | Todas |
| Residente | `residente@sitelog.pe` | `residente123` | OBRA-2026-CHIC-01 |
| Supervisor | `supervisor@sitelog.pe` | `supervisor123` | OBRA-2026-CHIC-01 |
| Residente | `residente2@sitelog.pe` | `residente123` | OBRA-2026-PIM-02 |
| Supervisor | `supervisor2@sitelog.pe` | `supervisor123` | OBRA-2026-PIM-02 |
| Residente | `residente3@sitelog.pe` | `residente123` | Libre: para asignarlo a una obra nueva |
| Supervisor | `supervisor3@sitelog.pe` | `supervisor123` | Libre: para asignarlo a una obra nueva |

Un Residente o Supervisor solo está a cargo de **una obra no concluida a la vez**; al cambiarlo de obra sigue
viendo la anterior en solo lectura. Todo se administra desde la app: el Administrador crea cuentas, obras,
frentes y asigna responsables.

## Archivos que no se versionan

| Archivo | Para qué | Cómo obtenerlo |
|---|---|---|
| `api/.env` | Base de datos, claves JWT y del sello HMAC | Paso 2 |
| `api/secrets/firebase-adminsdk.json` | Envío de notificaciones push (opcional) | Consola de Firebase → Cuentas de servicio |
| `android/local_env.properties` | URL de la API y clave de Google Maps | Paso 6 |
| `android/app/google-services.json` | Firebase en la app (opcional) | Consola de Firebase → Configuración del proyecto |

Sin las credenciales opcionales todo funciona: sin clave de Maps la app muestra los frentes como lista y sin
Firebase las notificaciones quedan registradas como no enviadas.

## Solución de problemas

| Síntoma | Causa y solución |
|---|---|
| `Error: No such command 'init-db'` | Flask no pudo importar `app.py`. Ejecuta `python -c "import app"` dentro de `api/` con el entorno activo para ver el error. Si dice «Una directiva de Control de aplicaciones bloqueó este archivo», Windows bloqueó una DLL: vuelve a ejecutar `pip install -r requirements.txt` (fija SQLAlchemy 2.1.8) |
| `seed-db` dice «Defina SITELOG_SELLO_KEY» | Falta la clave del sello en `api/.env` (paso 2) |
| `Access denied for user 'root'` o `Can't connect to MySQL` | MySQL está apagado o `DB_USER` / `DB_PASSWORD` no coinciden |
| La app muestra «Sin conexión con el servidor» | La API no está encendida o `BASE_URL` no corresponde a tu caso (paso 6). Por Wi-Fi: celular y PC en la misma red y la red de Windows marcada como «Privada» |
| «Fuera de la geocerca» al registrar | Los frentes de demostración están en Chiclayo. Como Administrador: obra → ⋮ → «Agregar frente» → «Usar mi ubicación» (radio 100 m). En el emulador, fija la ubicación en ⋮ → Extended controls → Location |

## Pruebas

```powershell
cd api; python -m pytest -q                          # 52 pruebas (con el entorno activo)
cd api; python tests/e2e_api.py                      # 74 comprobaciones contra la API encendida
cd android; .\gradlew :app:testDebugUnitTest         # 137 pruebas
cd android; .\gradlew :app:connectedDebugAndroidTest # 18 pruebas de interfaz (en el emulador)
```

La colección `api/postman/SiteLog_Pruebas_por_Rol.postman_collection.json` recorre todos los endpoints por rol.

## Autor

**Fernando A. Hernández León**
