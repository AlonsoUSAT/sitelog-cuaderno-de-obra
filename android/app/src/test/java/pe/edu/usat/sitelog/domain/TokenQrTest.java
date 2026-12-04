package pe.edu.usat.sitelog.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** El QR solo contiene la URL de verificación (sección 9.2). */
public class TokenQrTest {

    private static final String TOKEN = "RoZ28qv1i10XFFl1lh0sUw";

    @Test
    public void urlDelPanel_extraeElToken() {
        assertEquals(TOKEN, TokenQr.extraer("http://localhost:5000/verificar/" + TOKEN));
        assertEquals(TOKEN, TokenQr.extraer("https://panel.sitelog.pe/verificar/" + TOKEN));
    }

    @Test
    public void urlConBarraFinalQueryOFragmento() {
        assertEquals(TOKEN, TokenQr.extraer("https://panel.sitelog.pe/verificar/" + TOKEN + "/"));
        assertEquals(TOKEN, TokenQr.extraer("https://panel.sitelog.pe/verificar/" + TOKEN + "?utm=x"));
        assertEquals(TOKEN, TokenQr.extraer("https://panel.sitelog.pe/verificar/" + TOKEN + "#ficha"));
    }

    @Test
    public void tokenEscritoAMano_conEspacios() {
        assertEquals(TOKEN, TokenQr.extraer("  " + TOKEN + "  "));
    }

    @Test
    public void contenidoAjeno_seRechaza() {
        assertNull(TokenQr.extraer(null));
        assertNull(TokenQr.extraer(""));
        assertNull(TokenQr.extraer("https://otro-sitio.com/pagina"));
        assertNull(TokenQr.extraer("hola mundo"));
        assertNull(TokenQr.extraer("https://panel.sitelog.pe/verificar/"));
        assertNull(TokenQr.extraer("abc")); // demasiado corto
    }
}
