package pe.edu.usat.sitelog.data.mapper;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.remote.dto.response.FrenteResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.ObraResponse;

/** Conversión DTO (API) → Entity (Room) para obras y frentes. */
public final class ObraMapper {

    private ObraMapper() {
    }

    @NonNull
    public static ObraEntity aEntity(@NonNull ObraResponse remota) {
        ObraEntity entity = new ObraEntity();
        entity.setId(remota.getId());
        entity.setCodigoContrato(remota.getCodigoContrato());
        entity.setNombre(remota.getNombre());
        entity.setLatReferencia(remota.getLatReferencia());
        entity.setLonReferencia(remota.getLonReferencia());
        entity.setUltimoCorrelativo(remota.getUltimoCorrelativo());
        entity.setPlazoAbsolucionDias(remota.getPlazoAbsolucionDias());
        entity.setEstado(remota.getEstado());
        entity.setIdResidente(remota.getIdResidente());
        entity.setResidenteNombre(remota.getResidenteNombre());
        entity.setIdSupervisor(remota.getIdSupervisor());
        entity.setSupervisorNombre(remota.getSupervisorNombre());
        entity.setIdAdministrador(remota.getIdAdministrador());
        entity.setAdministradorNombre(remota.getAdministradorNombre());
        entity.setAsignacionVigente(remota.isAsignacionVigente());
        entity.setAsignacionFin(remota.getAsignacionFin());
        entity.setFrentesActivos(remota.getFrentes() != null ? remota.getFrentes().size() : 0);

        ObraResponse.ResumenMetricas resumen = remota.getResumen();
        if (resumen != null) {
            entity.setTotalAsientos(resumen.getTotalAsientos());
            entity.setRegistrados(resumen.getRegistrados());
            entity.setObservados(resumen.getObservados());
            entity.setCerrados(resumen.getCerrados());
            entity.setConsultasSinAbsolver(resumen.getConsultasSinAbsolver());
            entity.setPlazosVencidos(resumen.getPlazosVencidos());
            entity.setIncidenciasAbiertas(resumen.getIncidenciasAbiertas());
        }
        return entity;
    }

    @NonNull
    public static FrenteEntity aEntity(@NonNull FrenteResponse remoto, int idObra) {
        FrenteEntity entity = new FrenteEntity();
        entity.setId(remoto.getId());
        entity.setIdObra(idObra);
        entity.setNombreSector(remoto.getNombreSector());
        entity.setLatitud(remoto.getLatitud());
        entity.setLongitud(remoto.getLongitud());
        entity.setRadioMetros(remoto.getRadioMetros());
        entity.setActivo(remoto.isActivo());
        return entity;
    }

    @NonNull
    public static List<FrenteEntity> frentesDe(@NonNull ObraResponse remota) {
        List<FrenteEntity> frentes = new ArrayList<>();
        if (remota.getFrentes() != null) {
            for (FrenteResponse frente : remota.getFrentes()) {
                frentes.add(aEntity(frente, remota.getId()));
            }
        }
        return frentes;
    }
}
