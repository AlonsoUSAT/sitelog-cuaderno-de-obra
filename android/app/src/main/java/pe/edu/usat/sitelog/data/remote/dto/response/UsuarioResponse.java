package pe.edu.usat.sitelog.data.remote.dto.response;

import androidx.annotation.NonNull;

import com.google.gson.annotations.SerializedName;

/** Usuario devuelto por GET /usuarios/residentes y GET /usuarios/supervisores. */
public class UsuarioResponse {

    @SerializedName("id")
    public int id;

    @SerializedName("nombre")
    public String nombre;

    @SerializedName("correo")
    public String correo;

    @SerializedName("rol")
    public String rol;

    @SerializedName("colegiatura")
    public String colegiatura;

    /** null en respuestas antiguas: se interpreta como activo. */
    @SerializedName("activo")
    public Boolean activo;

    public boolean estaActivo() {
        return activo == null || activo;
    }

    /** Obra no concluida que tiene hoy a su cargo (null si está libre). */
    @SerializedName("id_obra_actual")
    public Integer idObraActual;

    @SerializedName("obra_actual")
    public String obraActual;

    /** Ya registró algo o tuvo obras: no se puede eliminar ni cambiar de rol (solo GET /usuarios). */
    @SerializedName("tiene_registros")
    public boolean tieneRegistros;

    /** Ya está a cargo de otra obra: no se le puede asignar esta (regla de una obra a la vez). */
    public boolean ocupadoEnOtraObra(int idObra) {
        return idObraActual != null && idObraActual != idObra;
    }

    /** Texto que se muestra en el menú desplegable. */
    @NonNull
    @Override
    public String toString() {
        String texto = colegiatura != null && !colegiatura.isEmpty() ? nombre + " · " + colegiatura : String.valueOf(nombre);
        return obraActual != null ? texto + " (en " + obraActual + ")" : texto;
    }
}
