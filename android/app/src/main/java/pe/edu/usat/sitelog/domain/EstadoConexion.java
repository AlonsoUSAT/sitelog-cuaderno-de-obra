package pe.edu.usat.sitelog.domain;

/**
 * ¿La app llega al servidor? Combina dos señales: que el celular tenga red (Android lo avisa al
 * instante) y que el servidor responda (lo sabemos por el latido a /api/health y por cada petición).
 *
 * Tener red no basta: si la API o la PC se apagan, el celular sigue «conectado». Por eso, cuando la red
 * vuelve, el servidor no se da por disponible hasta que responda de nuevo.
 */
public final class EstadoConexion {

    private boolean hayRed = true;
    private boolean servidorResponde = true;

    /** Android avisó que el celular ganó o perdió la red. */
    public synchronized boolean cambioDeRed(boolean hay) {
        if (hay && !hayRed) servidorResponde = false; // recién volvió: hay que confirmar que el servidor responde
        hayRed = hay;
        return disponible();
    }

    /** El servidor contestó (cualquier código HTTP, incluso un error 4xx o 5xx: está encendido). */
    public synchronized boolean respondio() {
        servidorResponde = true;
        return disponible();
    }

    /** Una petición no llegó al servidor (sin conexión, rechazada o sin respuesta a tiempo). */
    public synchronized boolean noRespondio() {
        servidorResponde = false;
        return disponible();
    }

    public synchronized boolean disponible() {
        return hayRed && servidorResponde;
    }

    /** Segundos de espera entre comprobaciones con el servidor conectado (no gasta batería ni red). */
    public static final int LATIDO_CONECTADO = 10;
    /** Sin conexión se comprueba más seguido, para quitar el aviso apenas vuelva el servidor. */
    public static final int LATIDO_SIN_CONEXION = 3;

    /** Cuánto esperar hasta la próxima comprobación con /api/health. */
    public synchronized int segundosHastaSiguienteLatido() {
        return disponible() ? LATIDO_CONECTADO : LATIDO_SIN_CONEXION;
    }
}
