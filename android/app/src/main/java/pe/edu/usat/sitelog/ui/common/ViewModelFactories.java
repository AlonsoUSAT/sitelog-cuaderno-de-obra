package pe.edu.usat.sitelog.ui.common;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

/**
 * Fábrica genérica para ViewModels que necesitan argumentos de navegación
 * (por ejemplo, el id de la obra) además del {@link Application}.
 */
public final class ViewModelFactories {

    public interface Creador<T extends ViewModel> {
        T crear(Application application);
    }

    private ViewModelFactories() {
    }

    @NonNull
    public static <T extends ViewModel> ViewModelProvider.Factory de(
            @NonNull Application application, @NonNull Class<T> clase, @NonNull Creador<T> creador) {
        return new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <V extends ViewModel> V create(@NonNull Class<V> modelClass) {
                if (modelClass.isAssignableFrom(clase)) {
                    return (V) creador.crear(application);
                }
                throw new IllegalArgumentException("ViewModel no soportado: " + modelClass.getName());
            }
        };
    }
}
