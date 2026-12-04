package pe.edu.usat.sitelog.data.mapper;

import androidx.annotation.NonNull;

import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.remote.dto.request.AsientoRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.util.FechaUtils;

/** Conversión entre el asiento de la API y el de Room. */
public final class AsientoMapper {

    private AsientoMapper() {
    }

    @NonNull
    public static AsientoEntity aEntity(@NonNull AsientoResponse r) {
        AsientoEntity e = new AsientoEntity();
        copiarDelServidor(r, e);
        return e;
    }

    /** Copia los datos oficiales del servidor sobre una fila local (conserva su localId). */
    public static void copiarDelServidor(@NonNull AsientoResponse r, @NonNull AsientoEntity e) {
        e.setIdServidor(r.id);
        e.setUuidOperacion(r.uuidOperacion);
        e.setIdObra(r.idObra);
        e.setIdFrente(r.idFrente);
        e.setFrenteNombre(r.frenteNombre);
        e.setNumeroCorrelativo(r.numeroCorrelativo);
        e.setTipo(r.tipo != null ? r.tipo : "");
        e.setTitulo(r.titulo != null ? r.titulo : "");
        e.setDescripcion(r.descripcion != null ? r.descripcion : "");
        e.setIdAsientoReferencia(r.idAsientoReferencia);
        e.setLatRegistro(r.latRegistro);
        e.setLonRegistro(r.lonRegistro);
        e.setPrecisionM(r.precisionM);
        Long captura = FechaUtils.isoAEpoch(r.fechaCaptura);
        if (captura != null) e.setFechaCaptura(captura);
        e.setFechaRegistro(FechaUtils.isoAEpoch(r.fechaRegistro));
        e.setFechaLimiteAbsolucion(FechaUtils.isoAEpoch(r.fechaLimiteAbsolucion));
        e.setEstado(r.estado != null ? r.estado : e.getEstado());
        e.setTipoCierre(r.tipoCierre);
        e.setFechaFormalizacion(FechaUtils.isoAEpoch(r.fechaFormalizacion));
        e.setTokenVerificacion(r.tokenVerificacion);
        e.setHashContenido(r.hashContenido);
        e.setIdUsuario(r.idUsuario);
        e.setUsuarioNombre(r.usuarioNombre);
    }

    @NonNull
    public static AsientoRequest aRequest(@NonNull AsientoEntity e) {
        return new AsientoRequest(
                e.getUuidOperacion(),
                e.getIdObra(),
                e.getIdFrente(),
                e.getTipo(),
                e.getTitulo(),
                e.getDescripcion(),
                e.getIdAsientoReferencia(),
                e.getLatRegistro(),
                e.getLonRegistro(),
                e.getPrecisionM(),
                FechaUtils.epochAIso(e.getFechaCaptura()),
                e.getTimestampUbicacion() != null ? FechaUtils.epochAIso(e.getTimestampUbicacion()) : null,
                e.isEsMock());
    }
}
