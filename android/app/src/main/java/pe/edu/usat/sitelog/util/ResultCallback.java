package pe.edu.usat.sitelog.util;

/**
 * Callback que usan los repositorios para devolver el resultado de una operación asíncrona.
 * Se invoca en el hilo principal (Retrofit) o en un hilo de fondo (Room): el ViewModel
 * debe publicar con {@code postValue}.
 */
public interface ResultCallback<T> {
    void onResult(Resource<T> resultado);
}
