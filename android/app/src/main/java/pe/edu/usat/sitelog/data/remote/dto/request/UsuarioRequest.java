package pe.edu.usat.sitelog.data.remote.dto.request;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de POST /usuarios (cuenta nueva con contraseña inicial) y de PUT /usuarios/{id} (edición).
 * Al editar, password null no se envía (Gson omite los null) y la contraseña no cambia.
 */
public class UsuarioRequest {

    @SerializedName("nombre") public final String nombre;
    @SerializedName("correo") public final String correo;
    @SerializedName("rol") public final String rol;
    @SerializedName("colegiatura") @Nullable public final String colegiatura;
    @SerializedName("password") @Nullable public final String password;

    public UsuarioRequest(@NonNull String nombre, @NonNull String correo, @NonNull String rol,
                          @Nullable String colegiatura, @Nullable String password) {
        this.nombre = nombre;
        this.correo = correo;
        this.rol = rol;
        this.colegiatura = colegiatura;
        this.password = password;
    }
}
