package pe.edu.usat.sitelog.data.mapper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.Collections;
import java.util.List;

import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.remote.dto.response.EvidenciaResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.IncidenciaResponse;
import pe.edu.usat.sitelog.util.FechaUtils;

/** Conversión entre la incidencia de la API y la de Room. */
public final class IncidenciaMapper {

    private static final Gson GSON = new Gson();
    private static final Type LISTA_EVIDENCIAS = new TypeToken<List<EvidenciaResponse>>() { }.getType();

    private IncidenciaMapper() {
    }

    @NonNull
    public static IncidenciaEntity aEntity(@NonNull IncidenciaResponse r, int idObra) {
        IncidenciaEntity e = new IncidenciaEntity();
        copiarDelServidor(r, e);
        e.setIdObra(idObra);
        return e;
    }

    /** Copia los datos oficiales sobre la fila local (conserva localId y la foto local). */
    public static void copiarDelServidor(@NonNull IncidenciaResponse r, @NonNull IncidenciaEntity e) {
        e.setIdServidor(r.id);
        e.setUuidOperacion(r.uuidOperacion);
        e.setIdAsientoServidor(r.idAsiento);
        e.setTipoIncidencia(r.tipoIncidencia != null ? r.tipoIncidencia : "");
        e.setDescripcion(r.descripcion != null ? r.descripcion : "");
        // Si el Supervisor ya lo evaluó, se muestra su evaluación (lo reportado queda en el servidor).
        String impacto = r.impactoEvaluado != null && !r.impactoEvaluado.trim().isEmpty()
                ? r.impactoEvaluado : r.impactoContractual;
        e.setImpactoContractual(impacto != null ? impacto : "");
        e.setEstado(r.estado);
        Long registro = FechaUtils.isoAEpoch(r.fechaRegistro);
        e.setFechaRegistro(registro);
        if (registro != null && e.getFechaCaptura() == 0) e.setFechaCaptura(registro);
        e.setIdUsuario(r.idUsuario);
        e.setUsuarioNombre(r.usuarioNombre);
        e.setEvidenciasJson(r.evidencias != null ? GSON.toJson(r.evidencias) : null);
    }

    @NonNull
    public static List<EvidenciaResponse> evidencias(@Nullable String json) {
        if (json == null || json.isEmpty()) return Collections.emptyList();
        try {
            List<EvidenciaResponse> lista = GSON.fromJson(json, LISTA_EVIDENCIAS);
            return lista != null ? lista : Collections.emptyList();
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
    }
}
