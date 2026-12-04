package pe.edu.usat.sitelog.data.remote.dto.response;

import com.google.gson.annotations.SerializedName;

/** {@code data} de {@code POST /auth/login}: el token y el usuario, cada uno una sola vez. */
public class LoginResponse {

    @SerializedName("token")
    public String token;

    @SerializedName("usuario")
    public Usuario usuario;

    /** Usuario autenticado. */
    public static class Usuario {
        @SerializedName("id") public int id;
        @SerializedName("nombre") public String nombre;
        @SerializedName("correo") public String correo;
        @SerializedName("rol") public String rol;
        @SerializedName("colegiatura") public String colegiatura;
    }
}
