package pe.edu.usat.sitelog.fcm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import pe.edu.usat.sitelog.R;

/** Reto R4: el payload FCM trae {tipo, id_asiento} como texto. */
public class DeepLinkAsientoTest {

    @Test
    public void idAsiento_valido() {
        assertEquals(Integer.valueOf(4), DeepLinkAsiento.idAsiento("4"));
        assertEquals(Integer.valueOf(12), DeepLinkAsiento.idAsiento(" 12 "));
    }

    @Test
    public void idAsiento_invalidoOAusente() {
        assertNull(DeepLinkAsiento.idAsiento(null));
        assertNull(DeepLinkAsiento.idAsiento(""));      // el backend envía '' si no hay asiento
        assertNull(DeepLinkAsiento.idAsiento("0"));
        assertNull(DeepLinkAsiento.idAsiento("-3"));
        assertNull(DeepLinkAsiento.idAsiento("abc"));
    }

    @Test
    public void tituloSegunEventoDelBackend() {
        assertEquals(R.string.notif_nueva_consulta, DeepLinkAsiento.titulo("NUEVA_CONSULTA"));
        assertEquals(R.string.notif_plazo_vencido, DeepLinkAsiento.titulo("PLAZO_VENCIDO"));
        assertEquals(R.string.notif_incidencia_critica, DeepLinkAsiento.titulo("INCIDENCIA_CRITICA"));
        assertEquals(R.string.notif_titulo_generico, DeepLinkAsiento.titulo("DESCONOCIDO"));
        assertEquals(R.string.notif_titulo_generico, DeepLinkAsiento.titulo(null));
    }
}
