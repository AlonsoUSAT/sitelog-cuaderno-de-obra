package pe.edu.usat.sitelog.data.remote.api;

import android.content.Context;

import androidx.annotation.NonNull;

import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;

import java.util.Collections;
import java.util.Map;

import pe.edu.usat.sitelog.BuildConfig;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;

/**
 * URLs de recursos que no pasan por Retrofit pero requieren JWT: la foto de una evidencia
 * (Glide) y la ficha HTML imprimible (WebView). El token se lee de la sesión en el momento.
 */
public final class RecursosProtegidos {

    private RecursosProtegidos() {
    }

    /** GET /incidencias/evidencias/{id}/archivo con cabecera Authorization para Glide. */
    @NonNull
    public static GlideUrl fotoEvidencia(@NonNull Context context, int idEvidencia) {
        String url = BuildConfig.BASE_URL + "incidencias/evidencias/" + idEvidencia + "/archivo";
        String token = SessionManager.getInstance(context).getToken();
        LazyHeaders.Builder headers = new LazyHeaders.Builder();
        if (token != null) headers.addHeader("Authorization", "Bearer " + token);
        return new GlideUrl(url, headers.build());
    }

    /** URL de GET /asientos/{id}/ficha (ficha imprimible con QR, solo asientos CERRADO). */
    @NonNull
    public static String urlFicha(int idAsientoServidor) {
        return BuildConfig.BASE_URL + "asientos/" + idAsientoServidor + "/ficha";
    }

    /** URL de GET /obras/{id}/reporte (reporte imprimible de la obra; Supervisor y Administrador). */
    @NonNull
    public static String urlReporteObra(int idObra) {
        return BuildConfig.BASE_URL + "obras/" + idObra + "/reporte";
    }

    /** Cabeceras con el JWT para cargar la ficha en un WebView. */
    @NonNull
    public static Map<String, String> cabecerasAutenticadas(@NonNull Context context) {
        String token = SessionManager.getInstance(context).getToken();
        return token != null
                ? Collections.singletonMap("Authorization", "Bearer " + token)
                : Collections.emptyMap();
    }
}
