package pe.edu.usat.sitelog.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;

import static pe.edu.usat.sitelog.ui.AyudasUi.ESPERA_RED_MS;
import static pe.edu.usat.sitelog.ui.AyudasUi.esperarVista;
import static pe.edu.usat.sitelog.ui.AyudasUi.iniciarSesion;
import static pe.edu.usat.sitelog.ui.AyudasUi.tituloBarra;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.rule.GrantPermissionRule;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import pe.edu.usat.sitelog.MainActivity;
import pe.edu.usat.sitelog.R;

/**
 * Navegación y manejo de errores contra la API real con los datos de demostración (flask seed-db).
 *
 * <p>Requisitos: la API encendida en la PC ({@code python app.py}) y el puerto redirigido al
 * dispositivo ({@code adb reverse tcp:5000 tcp:5000}). Usa las cuentas del README; ninguna prueba
 * crea ni modifica datos en la base.
 */
@RunWith(AndroidJUnit4.class)
public class FlujoConApiTest {

    private static final String OBRA_VIGENTE = "OBRA-2026-CHIC-01";
    private static final String OBRA_ANTERIOR = "OBRA-2026-PIM-02";

    @Rule
    public GrantPermissionRule permisos = AyudasUi.permisos();

    private ActivityScenario<MainActivity> escenario;

    @Before
    public void abrirEnElLogin() {
        AyudasUi.enElLogin();
        escenario = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void cerrar() {
        if (escenario != null) escenario.close();
        AyudasUi.enElLogin(); // no deja la sesión abierta para la siguiente prueba
    }

    // ------------------------------------------------------------------ inicio de sesión

    @Test
    public void credencialesIncorrectas_muestranElMensajeDeLaApi() {
        iniciarSesion("residente@sitelog.pe", "clave-equivocada");
        // La API responde 401 «Credenciales inválidas» y la app lo muestra en un Snackbar.
        esperarVista(withText("Credenciales inválidas"), ESPERA_RED_MS);
        onView(withId(R.id.btnLogin)).check(matches(isDisplayed()));
    }

    // ------------------------------------------------------------------ navegación por rol

    @Test
    public void residente_veSusObras_sinPanelNiBotonNuevaObra() {
        iniciarSesion("residente@sitelog.pe", "residente123");
        esperarVista(withId(R.id.rvObras), ESPERA_RED_MS);

        onView(tituloBarra(R.string.obras_titulo)).check(matches(isDisplayed()));
        onView(withId(R.id.bottomNav)).check(matches(isDisplayed()));
        onView(allOf(withId(R.id.panelSupervisionFragment), isDisplayed())).check(doesNotExist());
        onView(withId(R.id.fabNuevaObra)).check(matches(not(isDisplayed())));
        esperarVista(withText(OBRA_VIGENTE), ESPERA_RED_MS);
    }

    @Test
    public void supervisor_veLaPestanaPanel() {
        iniciarSesion("supervisor@sitelog.pe", "supervisor123");
        esperarVista(withId(R.id.rvObras), ESPERA_RED_MS);

        onView(withId(R.id.panelSupervisionFragment)).check(matches(isDisplayed()));
        onView(withId(R.id.fabNuevaObra)).check(matches(not(isDisplayed())));
    }

    @Test
    public void administrador_vePanelYBotonNuevaObra() {
        iniciarSesion("admin@sitelog.pe", "admin123");
        esperarVista(withId(R.id.rvObras), ESPERA_RED_MS);

        onView(withId(R.id.panelSupervisionFragment)).check(matches(isDisplayed()));
        onView(withId(R.id.fabNuevaObra)).check(matches(isDisplayed()));
    }

    @Test
    public void barraInferior_cambiaDePestanaYVuelve() {
        iniciarSesion("supervisor@sitelog.pe", "supervisor123");
        esperarVista(withId(R.id.rvObras), ESPERA_RED_MS);

        onView(withId(R.id.pendientesFragment)).perform(click());
        esperarVista(tituloBarra(R.string.pendientes_titulo), 5_000);

        onView(withId(R.id.panelSupervisionFragment)).perform(click());
        esperarVista(tituloBarra(R.string.panel_titulo), 5_000);

        onView(withId(R.id.perfilFragment)).perform(click());
        esperarVista(tituloBarra(R.string.perfil_titulo), 5_000);

        onView(withId(R.id.obrasFragment)).perform(click());
        esperarVista(tituloBarra(R.string.obras_titulo), 5_000);
    }

    // ------------------------------------------------------------------ panel por rol

    @Test
    public void supervisor_panelMuestraLoDeSuObra() {
        iniciarSesion("supervisor@sitelog.pe", "supervisor123");
        esperarVista(withId(R.id.rvObras), ESPERA_RED_MS);
        onView(withId(R.id.panelSupervisionFragment)).perform(click());

        esperarVista(withText(R.string.panel_seccion_accion), ESPERA_RED_MS);
        onView(withText(R.string.panel_seccion_asientos_obra)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_seccion_avance)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_consultas_sin_absolver)).check(matches(isDisplayed()));
        onView(withText(R.string.estado_registrado)).check(matches(isDisplayed()));
        onView(withText(R.string.estado_observado)).check(matches(isDisplayed()));
        onView(withText(R.string.estado_cerrado)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_plazos_vencidos)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_plazos_por_vencer)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_cerrados_mes)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_actividad_semana)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_incidencias_abiertas)).check(matches(isDisplayed()));
        // No ve los indicadores de gestión del Administrador.
        onView(withText(R.string.panel_seccion_obras_equipo)).check(doesNotExist());
        onView(withText(R.string.panel_residentes_libres)).check(doesNotExist());
    }

    @Test
    public void administrador_panelMuestraLaGestionGeneral() {
        iniciarSesion("admin@sitelog.pe", "admin123");
        esperarVista(withId(R.id.rvObras), ESPERA_RED_MS);
        onView(withId(R.id.panelSupervisionFragment)).perform(click());

        esperarVista(withText(R.string.panel_seccion_obras_equipo), ESPERA_RED_MS);
        onView(withText(R.string.panel_seccion_cumplimiento)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_obras_activas)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_residentes_libres)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_supervisores_libres)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_consultas_sin_absolver)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_obras_con_observaciones)).check(matches(isDisplayed()));
        onView(withText(R.string.panel_incidencias_abiertas)).check(matches(isDisplayed()));
        // No ve los indicadores operativos del Supervisor.
        onView(withText(R.string.panel_seccion_accion)).check(doesNotExist());
        onView(withText(R.string.panel_seccion_asientos_obra)).check(doesNotExist());
        onView(withText(R.string.panel_seccion_avance)).check(doesNotExist());
    }

    // ------------------------------------------------------------------ detalle y regreso

    @Test
    public void residente_abreSuObraVigente_puedeRegistrarYVuelve() {
        iniciarSesion("residente@sitelog.pe", "residente123");
        esperarVista(withText(OBRA_VIGENTE), ESPERA_RED_MS);

        onView(allOf(withId(R.id.tvCodigoContrato), withText(OBRA_VIGENTE))).perform(click());

        // El título es el código de la obra; la barra inferior se oculta en los detalles.
        esperarVista(tituloBarra(OBRA_VIGENTE), 5_000);
        onView(withId(R.id.bottomNav)).check(matches(not(isDisplayed())));
        esperarVista(withId(R.id.fabNuevoAsiento), ESPERA_RED_MS);
        onView(withId(R.id.tvObraAnterior)).check(matches(not(isDisplayed())));

        pressBack();
        esperarVista(tituloBarra(R.string.obras_titulo), 5_000);
        onView(withId(R.id.bottomNav)).check(matches(isDisplayed()));
    }

    @Test
    public void residente_abreSuObraAnterior_soloLectura() {
        iniciarSesion("residente@sitelog.pe", "residente123");
        esperarVista(withText(OBRA_ANTERIOR), ESPERA_RED_MS);

        onView(allOf(withId(R.id.tvCodigoContrato), withText(OBRA_ANTERIOR))).perform(click());

        esperarVista(tituloBarra(OBRA_ANTERIOR), 5_000);
        // Obra anterior: aviso de solo lectura y sin «Nuevo asiento».
        esperarVista(withId(R.id.tvObraAnterior), ESPERA_RED_MS);
        onView(withId(R.id.fabNuevoAsiento)).check(matches(not(isDisplayed())));
    }

    // ------------------------------------------------------------------ estados de la pantalla

    @Test
    public void residenteSinObra_muestraElEstadoListaVacia() {
        // residente3@ está libre en los datos de demostración: la API responde 200 con [].
        iniciarSesion("residente3@sitelog.pe", "residente123");

        esperarVista(allOf(withId(R.id.tvTitulo), isDescendantOfA(withId(R.id.estadoVacio)),
                withText(R.string.obras_vacio_titulo)), ESPERA_RED_MS);
        onView(withId(R.id.rvObras)).check(matches(not(isDisplayed())));
        onView(withId(R.id.estadoError)).check(matches(not(isDisplayed())));
        onView(withId(R.id.pbCargando)).check(matches(not(isDisplayed())));
    }

    @Test
    public void verificarTokenInexistente_muestraNoEncontrado() {
        esperarVista(withId(R.id.btnVerificarQr), 5_000);
        onView(withId(R.id.btnVerificarQr)).perform(click());
        esperarVista(withId(R.id.etToken), 5_000);

        onView(withId(R.id.etToken)).perform(replaceText("tokenInexistente0001"), closeSoftKeyboard());
        onView(withId(R.id.btnVerificar)).perform(click());

        esperarVista(allOf(withId(R.id.tvResultado), withText(R.string.verificar_no_encontrado)), ESPERA_RED_MS);
    }
}
