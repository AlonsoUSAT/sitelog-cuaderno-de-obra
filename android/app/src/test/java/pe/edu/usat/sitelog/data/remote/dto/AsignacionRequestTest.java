package pe.edu.usat.sitelog.data.remote.dto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import pe.edu.usat.sitelog.data.remote.dto.request.AsignacionRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;

/** Contrato JSON de la asignación de responsables y del formato único {data, message, status}. */
public class AsignacionRequestTest {

    private final Gson gson = new Gson();

    @Test
    public void asignacion_usaLosNombresDelContrato() {
        JsonObject json = gson.toJsonTree(new AsignacionRequest(2, 3)).getAsJsonObject();
        assertEquals(2, json.get("id_residente").getAsInt());
        assertEquals(3, json.get("id_supervisor").getAsInt());
    }

    @Test
    public void asignacionParcial_noEnviaElCampoVacio() {
        // Gson omite los null: el servidor solo cambia el responsable indicado.
        JsonObject json = gson.toJsonTree(new AsignacionRequest(2, null)).getAsJsonObject();
        assertTrue(json.has("id_residente"));
        assertFalse(json.has("id_supervisor"));
    }

    @Test
    public void respuestaDeError_seLeeConStatusYCodigo() {
        ApiResponse<?> r = gson.fromJson(
                "{\"data\":null,\"message\":\"Solo Administrador\",\"status\":false,\"codigo\":\"PROHIBIDO\"}",
                ApiResponse.class);
        assertFalse(r.isStatus());
        assertEquals("PROHIBIDO", r.getCodigo());
    }

    @Test
    public void usuario_seMuestraConSuColegiatura() {
        UsuarioResponse u = gson.fromJson("{\"id\":3,\"nombre\":\"Ing. Diana\",\"colegiatura\":\"CIP 123\"}",
                UsuarioResponse.class);
        assertEquals("Ing. Diana · CIP 123", u.toString());
    }
}
