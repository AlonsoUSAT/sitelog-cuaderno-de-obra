import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
}

// Firebase Cloud Messaging (Módulo 8): google-services.json viene del proyecto de Firebase del
// equipo y no se versiona. Sin él, la app compila y funciona igual, solo sin notificaciones push.
val fcmConfigurado = file("google-services.json").exists()
if (fcmConfigurado) {
    apply(plugin = "com.google.gms.google-services")
}

// URL del backend por desarrollador: se lee de local_env.properties (no hardcodeada en Java).
val localEnv = Properties().apply {
    val archivo = rootProject.file("local_env.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}
val baseUrl: String = localEnv.getProperty("BASE_URL", "http://127.0.0.1:5000/")
// API key de Google Maps SDK (Módulo 7). Nunca se versiona: vive en local_env.properties.
val mapsApiKey: String = localEnv.getProperty("MAPS_API_KEY", "").trim()

/**
 * Ejecuta "adb reverse tcp:PUERTO tcp:PUERTO" en cada dispositivo conectado por USB, para que
 * http://127.0.0.1:PUERTO dentro del teléfono llegue al Flask de la PC.
 * Nunca hace fallar la compilación: si no hay adb o dispositivos, solo muestra un aviso.
 */
abstract class AdbReverseTask : DefaultTask() {

    @get:Inject
    abstract val execOps: ExecOperations

    @get:Internal
    abstract val adb: RegularFileProperty

    @get:Input
    abstract val puerto: Property<Int>

    @TaskAction
    fun configurar() {
        val adbPath = adb.get().asFile
        if (!adbPath.exists()) {
            logger.warn("adbReverse: no se encontró adb en $adbPath")
            return
        }
        val salida = ByteArrayOutputStream()
        val listado = execOps.exec {
            commandLine(adbPath.absolutePath, "devices")
            standardOutput = salida
            isIgnoreExitValue = true
        }
        if (listado.exitValue != 0) {
            logger.warn("adbReverse: no se pudo ejecutar 'adb devices'")
            return
        }
        val dispositivos = salida.toString().lines()
            .drop(1)
            .map { it.trim().split(Regex("\\s+")) }
            .filter { it.size >= 2 && it[1] == "device" && !it[0].startsWith("emulator-") }
            .map { it[0] }
        if (dispositivos.isEmpty()) {
            logger.lifecycle("adbReverse: no hay teléfonos USB autorizados conectados; se omite.")
            return
        }
        val regla = "tcp:${puerto.get()}"
        dispositivos.forEach { serial ->
            val resultado = execOps.exec {
                commandLine(adbPath.absolutePath, "-s", serial, "reverse", regla, regla)
                isIgnoreExitValue = true
            }
            if (resultado.exitValue == 0) {
                logger.lifecycle("adbReverse: $serial -> $regla redirigido a la PC")
            } else {
                logger.warn("adbReverse: falló en $serial")
            }
        }
    }
}

// Solo aplica cuando la app apunta a la propia PC por USB (127.0.0.1 / localhost).
val urlBackend = URI(baseUrl)
val usaAdbReverse = urlBackend.host == "127.0.0.1" || urlBackend.host == "localhost"

android {
    namespace = "pe.edu.usat.sitelog"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "pe.edu.usat.sitelog"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "BASE_URL", "\"$baseUrl\"")
        // Sin API key la app funciona igual: el mapa se reemplaza por la lista de frentes y distancias.
        buildConfigField("boolean", "MAPS_CONFIGURADO", mapsApiKey.isNotEmpty().toString())
        buildConfigField("boolean", "FCM_CONFIGURADO", fcmConfigurado.toString())
        manifestPlaceholders["mapsApiKey"] = mapsApiKey.ifEmpty { "SIN_CONFIGURAR" }

        // Room exporta el esquema de cada versión (app/schemas) para escribir y versionar migraciones.
        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        debug {
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            manifestPlaceholders["usesCleartextTraffic"] = "false"
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // Base Android & Material UI
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)

    // Navigation Component
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)

    // Lifecycle (ViewModel & LiveData)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)

    // Remote (Retrofit + OkHttp + Gson)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging)

    // Local Persistence (Room DB)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)

    // Background & Offline Sync (WorkManager)
    implementation(libs.work.runtime)

    // Google Maps & FusedLocation
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)

    // QR Verification (ZXing)
    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)

    // Image Loading (Glide)
    implementation(libs.glide)
    implementation(libs.swiperefreshlayout)

    // Orientación EXIF de las fotos de evidencia
    implementation(libs.exifinterface)

    // Notificaciones push (Firebase Cloud Messaging)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    annotationProcessor(libs.glide.compiler)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.test.rules) // GrantPermissionRule en las pruebas de interfaz
}

// "Run 'app'" en Android Studio compila la variante debug: antes de compilarla se
// configura el adb reverse automáticamente, así no hay que ejecutarlo a mano.
val adbReverse = tasks.register<AdbReverseTask>("adbReverse") {
    group = "sitelog"
    description = "Redirige el puerto del backend del teléfono USB hacia la PC (adb reverse)."
    adb.set(androidComponents.sdkComponents.adb)
    puerto.set(if (urlBackend.port > 0) urlBackend.port else 5000)
}

if (usaAdbReverse) {
    tasks.matching { it.name == "preDebugBuild" }.configureEach {
        dependsOn(adbReverse)
    }
}
