package pe.edu.usat.sitelog.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;

import android.Manifest;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.espresso.matcher.BoundedMatcher;
import androidx.test.rule.GrantPermissionRule;

import com.google.android.material.textfield.TextInputLayout;

import org.hamcrest.Description;
import org.hamcrest.Matcher;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.sharedpreferences.BienvenidaPreferences;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;

/** Utilidades compartidas por las pruebas de interfaz (Espresso). */
public final class AyudasUi {

    /** Tiempo máximo para esperar una respuesta de la API (red local con adb reverse). */
    public static final long ESPERA_RED_MS = 15_000;

    private AyudasUi() {
    }

    /**
     * Concede de antemano los permisos que la app pide en tiempo de ejecución, para que el diálogo del
     * sistema no tape la pantalla durante la prueba.
     */
    @NonNull
    public static GrantPermissionRule permisos() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS,
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        return GrantPermissionRule.grant(Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    /** Deja la app como recién instalada: sin sesión y sin haber visto la bienvenida. */
    public static void comoRecienInstalada() {
        Context ctx = ApplicationProvider.getApplicationContext();
        SessionManager.getInstance(ctx).cerrarSesion();
        ctx.getSharedPreferences("sitelog_bienvenida", Context.MODE_PRIVATE).edit().clear().commit();
    }

    /** Sin sesión, pero la bienvenida ya se vio: la app abre directamente en el Login. */
    public static void enElLogin() {
        comoRecienInstalada();
        BienvenidaPreferences.marcarMostrada(ApplicationProvider.getApplicationContext());
    }

    /** Escribe las credenciales en el Login y pulsa «Ingresar». */
    public static void iniciarSesion(@NonNull String correo, @NonNull String clave) {
        esperarVista(withId(R.id.btnLogin), ESPERA_RED_MS);
        onView(withId(R.id.etEmail)).perform(replaceText(correo));
        onView(withId(R.id.etPassword)).perform(replaceText(clave), closeSoftKeyboard());
        onView(withId(R.id.btnLogin)).perform(click());
    }

    /**
     * Espera a que una vista aparezca en pantalla. Espresso no espera las llamadas de Retrofit (corren en
     * los hilos de OkHttp), así que tras una petición a la API se revisa la pantalla cada 250 ms.
     */
    public static void esperarVista(@NonNull Matcher<View> vista, long maximoMs) {
        long limite = SystemClock.uptimeMillis() + maximoMs;
        Throwable ultimo = null;
        while (SystemClock.uptimeMillis() < limite) {
            try {
                onView(vista).check(matches(isDisplayed()));
                return;
            } catch (NoMatchingViewException | AssertionError e) {
                ultimo = e;
                SystemClock.sleep(250);
            }
        }
        throw new AssertionError("No apareció en " + maximoMs + " ms: " + vista, ultimo);
    }

    /** Título que Navigation pone en la barra superior. */
    @NonNull
    public static Matcher<View> tituloBarra(@NonNull String titulo) {
        return allOf(isDescendantOfA(withId(R.id.toolbar)), withText(titulo));
    }

    @NonNull
    public static Matcher<View> tituloBarra(@StringRes int titulo) {
        return allOf(isDescendantOfA(withId(R.id.toolbar)), withText(titulo));
    }

    /** Un campo de texto de Material que muestra exactamente este mensaje de error. */
    @NonNull
    public static Matcher<View> conError(@StringRes int mensaje) {
        return new BoundedMatcher<View, TextInputLayout>(TextInputLayout.class) {
            @Override
            public void describeTo(Description description) {
                description.appendText("TextInputLayout con el error de R.string #" + mensaje);
            }

            @Override
            protected boolean matchesSafely(TextInputLayout campo) {
                CharSequence error = campo.getError();
                return error != null && error.toString().equals(campo.getContext().getString(mensaje));
            }
        };
    }

    /** Un campo de texto de Material sin mensaje de error. */
    @NonNull
    public static Matcher<View> sinError() {
        return new BoundedMatcher<View, TextInputLayout>(TextInputLayout.class) {
            @Override
            public void describeTo(Description description) {
                description.appendText("TextInputLayout sin error");
            }

            @Override
            protected boolean matchesSafely(TextInputLayout campo) {
                return campo.getError() == null;
            }
        };
    }
}
