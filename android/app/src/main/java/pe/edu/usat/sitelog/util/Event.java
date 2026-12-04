package pe.edu.usat.sitelog.util;

import androidx.annotation.Nullable;

/**
 * Valor de un solo consumo para LiveData (navegación, Snackbars).
 * Evita que el evento se repita al rotar la pantalla o volver a observar.
 */
public final class Event<T> {

    private final T contenido;
    private boolean consumido = false;

    public Event(T contenido) {
        this.contenido = contenido;
    }

    /** Devuelve el contenido solo la primera vez; luego {@code null}. */
    @Nullable
    public synchronized T consumir() {
        if (consumido) return null;
        consumido = true;
        return contenido;
    }

    public T verContenido() {
        return contenido;
    }
}
