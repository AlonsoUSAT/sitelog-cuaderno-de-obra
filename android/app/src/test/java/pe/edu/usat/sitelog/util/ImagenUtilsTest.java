package pe.edu.usat.sitelog.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Reto R3: la foto se reduce a un lado máximo de 1600 px sin deformarse. */
public class ImagenUtilsTest {

    @Test
    public void muestreo_fotoDe12MP() {
        // 4000 px → muestreo 2 (2000 px ≥ 1600); con 4 quedaría en 1000 px, por debajo del máximo.
        assertEquals(2, ImagenUtils.calcularMuestreo(4000, 3000, 1600));
    }

    @Test
    public void muestreo_fotoPequena_noSeSubmuestrea() {
        assertEquals(1, ImagenUtils.calcularMuestreo(1200, 900, 1600));
    }

    @Test
    public void muestreo_fotoMuyGrande() {
        assertEquals(4, ImagenUtils.calcularMuestreo(8000, 6000, 1600));
    }

    @Test
    public void dimensiones_respetanProporcion() {
        assertArrayEquals(new int[]{1600, 1200}, ImagenUtils.dimensionesFinales(2000, 1500, 1600));
        assertArrayEquals(new int[]{900, 1600}, ImagenUtils.dimensionesFinales(1800, 3200, 1600));
    }

    @Test
    public void dimensiones_fotoPequena_seConserva() {
        assertArrayEquals(new int[]{800, 600}, ImagenUtils.dimensionesFinales(800, 600, 1600));
    }
}
