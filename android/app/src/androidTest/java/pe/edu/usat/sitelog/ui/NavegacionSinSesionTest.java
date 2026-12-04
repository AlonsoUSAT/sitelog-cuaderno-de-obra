package pe.edu.usat.sitelog.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;

import static pe.edu.usat.sitelog.ui.AyudasUi.conError;
import static pe.edu.usat.sitelog.ui.AyudasUi.esperarVista;
import static pe.edu.usat.sitelog.ui.AyudasUi.sinError;
import static pe.edu.usat.sitelog.ui.AyudasUi.tituloBarra;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.rule.GrantPermissionRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import pe.edu.usat.sitelog.MainActivity;
import pe.edu.usat.sitelog.R;

/**
 * Diseño, navegación y adaptabilidad: la parte que NO necesita la API:
 * bienvenida, Login, validaciones con retroalimentación y conservación del estado al rotar.
 */
@RunWith(AndroidJUnit4.class)
public class NavegacionSinSesionTest {

    @Rule
    public GrantPermissionRule permisos = AyudasUi.permisos();

    @Test
    public void primeraApertura_muestraBienvenidaYLuegoElLogin() {
        AyudasUi.comoRecienInstalada();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            // El botón aparece después de la animación del logo.
            esperarVista(withId(R.id.btnComenzar), 10_000);
            onView(withId(R.id.tvNombre)).check(matches(isDisplayed()));
            // Pantalla completa: sin barra superior ni inferior.
            onView(withId(R.id.appBar)).check(matches(not(isDisplayed())));
            onView(withId(R.id.bottomNav)).check(matches(not(isDisplayed())));

            onView(withId(R.id.btnComenzar)).perform(click());

            esperarVista(withId(R.id.btnLogin), 5_000);
            onView(withId(R.id.etEmail)).check(matches(isDisplayed()));
            onView(withId(R.id.etPassword)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void segundaApertura_vaDirectoAlLogin() {
        AyudasUi.enElLogin();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            esperarVista(withId(R.id.btnLogin), 5_000);
            onView(withId(R.id.btnComenzar)).check(doesNotExist());
        }
    }

    @Test
    public void loginConCamposVacios_muestraLosDosErrores() {
        AyudasUi.enElLogin();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            esperarVista(withId(R.id.btnLogin), 5_000);
            onView(withId(R.id.btnLogin)).perform(click());

            onView(withId(R.id.tilEmail)).check(matches(conError(R.string.error_correo_vacio)));
            onView(withId(R.id.tilPassword)).check(matches(conError(R.string.error_password_vacio)));
            // No sale del Login.
            onView(withId(R.id.btnLogin)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void loginConCorreoMalEscrito_avisaElFormato() {
        AyudasUi.enElLogin();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            esperarVista(withId(R.id.btnLogin), 5_000);
            onView(withId(R.id.etEmail)).perform(replaceText("residente-sitelog.pe"));
            onView(withId(R.id.etPassword)).perform(replaceText("algo"), closeSoftKeyboard());
            onView(withId(R.id.btnLogin)).perform(click());

            onView(withId(R.id.tilEmail)).check(matches(conError(R.string.error_correo_invalido)));
            onView(withId(R.id.tilPassword)).check(matches(sinError()));
        }
    }

    @Test
    public void alCorregirElCampo_elErrorDesaparece() {
        AyudasUi.enElLogin();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            esperarVista(withId(R.id.btnLogin), 5_000);
            onView(withId(R.id.btnLogin)).perform(click());
            onView(withId(R.id.tilEmail)).check(matches(conError(R.string.error_correo_vacio)));

            // Correo válido pero contraseña vacía: el error del correo se quita, el de la contraseña sigue.
            onView(withId(R.id.etEmail)).perform(replaceText("residente@sitelog.pe"), closeSoftKeyboard());
            onView(withId(R.id.btnLogin)).perform(click());
            onView(withId(R.id.tilEmail)).check(matches(sinError()));
            onView(withId(R.id.tilPassword)).check(matches(conError(R.string.error_password_vacio)));
        }
    }

    @Test
    public void alRotarLaPantalla_seConservaLoEscrito() {
        AyudasUi.enElLogin();
        try (ActivityScenario<MainActivity> escenario = ActivityScenario.launch(MainActivity.class)) {
            esperarVista(withId(R.id.btnLogin), 5_000);
            onView(withId(R.id.etEmail)).perform(replaceText("supervisor@sitelog.pe"), closeSoftKeyboard());

            // recreate() destruye y vuelve a crear la Activity igual que un giro de pantalla.
            escenario.recreate();

            esperarVista(withId(R.id.btnLogin), 5_000);
            onView(withId(R.id.etEmail)).check(matches(withText("supervisor@sitelog.pe")));
        }
    }

    @Test
    public void verificarFichaSinIniciarSesion_abreYVuelveAlLogin() {
        AyudasUi.enElLogin();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            esperarVista(withId(R.id.btnVerificarQr), 5_000);
            onView(withId(R.id.btnVerificarQr)).perform(click());

            esperarVista(tituloBarra(R.string.verificar_titulo), 5_000);
            onView(withId(R.id.btnEscanear)).check(matches(isDisplayed()));
            onView(allOf(withId(R.id.etToken), isDisplayed())).check(matches(isDisplayed()));

            pressBack();
            esperarVista(withId(R.id.btnLogin), 5_000);
        }
    }
}
