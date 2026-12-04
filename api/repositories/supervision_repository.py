from datetime import datetime
from models.obra import Obra, filtro_estado_visible, ESTADO_INICIAL, ESTADO_CON_OBSERVACIONES
from models.asiento import AsientoCuaderno
from models.incidencia import IncidenciaObra
from utils.tiempo import utcnow


class SupervisionRepository:
    """Capa de acceso a datos para KPIs contractuales (ciclo de vida oficial v2)."""

    @staticmethod
    def get_kpis_contractuales(usuario=None):
        obras_q = Obra.query
        asientos_q = AsientoCuaderno.query
        inc_q = IncidenciaObra.query.join(AsientoCuaderno, IncidenciaObra.id_asiento == AsientoCuaderno.id)

        # El Supervisor solo ve las obras que tiene asignadas; el Administrador ve todo.
        if usuario is not None and usuario.rol == 'Supervisor':
            obras_q = obras_q.filter(Obra.id_supervisor == usuario.id)
            ids = [o.id for o in obras_q.all()]
            asientos_q = asientos_q.filter(AsientoCuaderno.id_obra.in_(ids or [0]))
            inc_q = inc_q.filter(AsientoCuaderno.id_obra.in_(ids or [0]))

        ahora = utcnow()
        pendientes = asientos_q.filter(
            AsientoCuaderno.tipo.in_(['Consulta', 'Solicitud de modificación']),
            AsientoCuaderno.estado.in_(['REGISTRADO', 'OBSERVADO'])
        )
        vencidos = pendientes.filter(
            AsientoCuaderno.fecha_limite_absolucion.isnot(None),
            AsientoCuaderno.fecha_limite_absolucion < ahora
        )
        proximos = pendientes.filter(
            AsientoCuaderno.fecha_limite_absolucion.isnot(None),
            AsientoCuaderno.fecha_limite_absolucion >= ahora
        ).all()
        por_vencer = [a for a in proximos if (a.fecha_limite_absolucion - ahora).total_seconds() <= 48 * 3600]

        return {
            'total_obras': obras_q.count(),
            'obras_en_ejecucion': obras_q.filter(filtro_estado_visible(ESTADO_INICIAL)).count(),
            'obras_con_observaciones': obras_q.filter(filtro_estado_visible(ESTADO_CON_OBSERVACIONES)).count(),
            'obras_paralizadas': obras_q.filter(Obra.estado == 'Paralizada').count(),
            'obras_concluidas': obras_q.filter(Obra.estado == 'Concluida').count(),
            'total_asientos': asientos_q.count(),
            'asientos_registrados': asientos_q.filter(AsientoCuaderno.estado == 'REGISTRADO').count(),
            'asientos_observados': asientos_q.filter(AsientoCuaderno.estado == 'OBSERVADO').count(),
            'asientos_cerrados': asientos_q.filter(AsientoCuaderno.estado == 'CERRADO').count(),
            'consultas_sin_absolver': pendientes.count(),
            'plazos_vencidos': vencidos.count(),
            'plazos_por_vencer_48h': len(por_vencer),
            'incidencias_abiertas': inc_q.filter(IncidenciaObra.estado != 'RESUELTA').count(),
            'total_incidencias': inc_q.count()
        }
