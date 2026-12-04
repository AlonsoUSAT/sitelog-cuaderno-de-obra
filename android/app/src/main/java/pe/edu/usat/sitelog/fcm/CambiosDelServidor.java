package pe.edu.usat.sitelog.fcm;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * «Algo cambió en el servidor» (llegó una notificación push: asiento observado, cerrado, nueva
 * instrucción…). Las pantallas abiertas lo observan y se recargan solas, sin que el usuario tenga que
 * deslizar para actualizar.
 *
 * Emite la hora del último aviso; cada pantalla guarda la que ya vio al abrirse para no recargar de
 * más con un aviso antiguo.
 */
public final class CambiosDelServidor {

    private static final MutableLiveData<Long> ULTIMO = new MutableLiveData<>(0L);

    private CambiosDelServidor() {
    }

    /** Lo llama el servicio de FCM (hilo de fondo). */
    public static void avisar() {
        ULTIMO.postValue(System.currentTimeMillis());
    }

    @NonNull
    public static LiveData<Long> observar() {
        return ULTIMO;
    }

    /** Hora del último aviso (0 si no hubo ninguno). */
    public static long ultimo() {
        Long v = ULTIMO.getValue();
        return v != null ? v : 0L;
    }
}
