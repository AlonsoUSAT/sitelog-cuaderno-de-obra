package pe.edu.usat.sitelog.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import pe.edu.usat.sitelog.data.remote.error.AppError;

/**
 * Envoltorio genérico del resultado de una operación de datos (Loading / Success / Error).
 * Lo producen los repositorios y lo consumen los ViewModels.
 */
public final class Resource<T> {

    public enum Status { LOADING, SUCCESS, ERROR }

    @NonNull
    public final Status status;
    @Nullable
    public final T data;
    @Nullable
    public final AppError error;

    private Resource(@NonNull Status status, @Nullable T data, @Nullable AppError error) {
        this.status = status;
        this.data = data;
        this.error = error;
    }

    public static <T> Resource<T> loading() {
        return new Resource<>(Status.LOADING, null, null);
    }

    public static <T> Resource<T> success(@Nullable T data) {
        return new Resource<>(Status.SUCCESS, data, null);
    }

    public static <T> Resource<T> error(@NonNull AppError error) {
        return new Resource<>(Status.ERROR, null, error);
    }

    public boolean isLoading() {
        return status == Status.LOADING;
    }
}
