package pe.edu.usat.sitelog.data.remote.dto.response;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Formato único de respuesta de la API (CONTRATO_API.md, sección 2):
 * <pre>
 * Éxito: {"data": T,    "message": "...", "status": true}
 * Error: {"data": null, "message": "...", "status": false, "codigo": "CODIGO"}
 * </pre>
 * {@code T} es el recurso (objeto), la colección ({@code List}) o {@code Void} si no hay contenido.
 */
public class ApiResponse<T> {

    @SerializedName("status")
    private boolean status;

    @SerializedName("message")
    private String message;

    /** Solo en errores: código para que la app decida (p. ej. FUERA_DE_GEOCERCA). */
    @SerializedName("codigo")
    private String codigo;

    @SerializedName("data")
    private T data;

    public boolean isStatus() {
        return status;
    }

    @Nullable
    public String getMessage() {
        return message;
    }

    @Nullable
    public String getCodigo() {
        return codigo;
    }

    @Nullable
    public T getData() {
        return data;
    }
}
