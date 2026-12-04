package pe.edu.usat.sitelog.domain;

import androidx.annotation.Nullable;

import java.util.regex.Pattern;

/**
 * Extrae el token de verificación del contenido de un QR (sección 9.2). El QR solo contiene la
 * URL {@code https://<panel>/verificar/{token}}; también se acepta el token escrito a mano.
 */
public final class TokenQr {

    private static final String SEGMENTO = "/verificar/";
    /** secrets.token_urlsafe(16) produce ~22 caracteres de base64 URL-safe. */
    private static final Pattern TOKEN = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    private TokenQr() {
    }

    @Nullable
    public static String extraer(@Nullable String contenido) {
        if (contenido == null) return null;
        String texto = contenido.trim();
        int i = texto.indexOf(SEGMENTO);
        if (i >= 0) {
            texto = texto.substring(i + SEGMENTO.length());
            int corte = indiceCorte(texto);
            if (corte >= 0) texto = texto.substring(0, corte);
        }
        return TOKEN.matcher(texto).matches() ? texto : null;
    }

    private static int indiceCorte(String s) {
        int corte = -1;
        for (char c : new char[]{'/', '?', '#'}) {
            int p = s.indexOf(c);
            if (p >= 0 && (corte < 0 || p < corte)) corte = p;
        }
        return corte;
    }
}
