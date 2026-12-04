from datetime import datetime
from database import db
from models.obra import Obra, filtro_estado_visible
from models.frente import FrenteObra
from models.asiento import AsientoCuaderno
from models.incidencia import IncidenciaObra
from utils.tiempo import utcnow


def _contar_asientos(**filtros):
    return AsientoCuaderno.query.filter_by(**filtros).count()


def _plazo_vencido_query():
    return AsientoCuaderno.query.filter(
        AsientoCuaderno.estado.in_(['REGISTRADO', 'OBSERVADO']),
        AsientoCuaderno.fecha_limite_absolucion.isnot(None),
        AsientoCuaderno.fecha_limite_absolucion < utcnow()
    )


class ObraRepository:
    """Capa de acceso a datos para obras, frentes y métricas por estado oficial."""

    @staticmethod
    def get_by_id(obra_id: int):
        return db.session.get(Obra, obra_id)

    @staticmethod
    def get_frentes(obra_id: int, solo_activos: bool = True):
        q = FrenteObra.query.filter_by(id_obra=obra_id)
        if solo_activos:
            q = q.filter_by(activo=True)
        return q.order_by(FrenteObra.id.asc()).all()

    @staticmethod
    def get_all(usuario, estado: str = None, id_residente: int = None):
        query = Obra.query

        # Residente y Supervisor ven su obra vigente y, en solo lectura, las obras en las que estuvieron.
        if usuario.rol in ('Residente', 'Supervisor'):
            from sqlalchemy import or_
            from repositories.asignacion_repository import AsignacionRepository
            columna = Obra.id_residente if usuario.rol == 'Residente' else Obra.id_supervisor
            anteriores = AsignacionRepository.ids_obras_anteriores(usuario.id)
            query = query.filter(or_(columna == usuario.id, Obra.id.in_(anteriores or [0])))

        if estado:
            query = query.filter(filtro_estado_visible(estado.strip()))

        if id_residente and usuario.rol in ('Administrador', 'Supervisor'):
            query = query.filter(Obra.id_residente == id_residente)

        return query.order_by(Obra.id.desc()).all()

    @staticmethod
    def get_by_codigo(codigo: str):
        return Obra.query.filter_by(codigo_contrato=codigo).first()

    @staticmethod
    def asignar(obra: Obra, id_residente: int = None, id_supervisor: int = None):
        """Cambia los responsables y deja constancia en el historial (misma transacción)."""
        from repositories.asignacion_repository import AsignacionRepository
        ahora = utcnow()
        if id_residente is not None:
            AsignacionRepository.registrar_cambio(obra.id, 'Residente', obra.id_residente, id_residente, ahora)
            obra.id_residente = id_residente
        if id_supervisor is not None:
            AsignacionRepository.registrar_cambio(obra.id, 'Supervisor', obra.id_supervisor, id_supervisor, ahora)
            obra.id_supervisor = id_supervisor
        db.session.commit()
        return obra

    @staticmethod
    def crear(datos: dict, id_administrador: int):
        """Inserta la obra y su historial inicial de responsables en una sola transacción."""
        from repositories.asignacion_repository import AsignacionRepository
        obra = Obra(**datos, id_administrador=id_administrador, ultimo_correlativo=0)
        db.session.add(obra)
        db.session.flush()
        ahora = utcnow()
        AsignacionRepository.registrar_cambio(obra.id, 'Administrador', None, id_administrador, ahora)
        if obra.id_residente:
            AsignacionRepository.registrar_cambio(obra.id, 'Residente', None, obra.id_residente, ahora)
        if obra.id_supervisor:
            AsignacionRepository.registrar_cambio(obra.id, 'Supervisor', None, obra.id_supervisor, ahora)
        db.session.commit()
        return obra

    @staticmethod
    def crear_frente(obra_id: int, nombre: str, latitud: float, longitud: float, radio: float):
        frente = FrenteObra(id_obra=obra_id, nombre_sector=nombre, latitud=latitud, longitud=longitud,
                            radio_metros=radio, activo=True)
        db.session.add(frente)
        db.session.commit()
        return frente

    @staticmethod
    def get_metricas_resumen(obra_id: int):
        """Resumen de asientos por estado oficial más los indicadores calculados."""
        consultas_sin_absolver = AsientoCuaderno.query.filter(
            AsientoCuaderno.id_obra == obra_id,
            AsientoCuaderno.tipo.in_(['Consulta', 'Solicitud de modificación']),
            AsientoCuaderno.estado.in_(['REGISTRADO', 'OBSERVADO'])
        ).count()

        incidencias_abiertas = (
            IncidenciaObra.query
            .join(AsientoCuaderno, IncidenciaObra.id_asiento == AsientoCuaderno.id)
            .filter(AsientoCuaderno.id_obra == obra_id, IncidenciaObra.estado != 'RESUELTA')
            .count()
        )

        return {
            'total_asientos': _contar_asientos(id_obra=obra_id),
            'registrados': _contar_asientos(id_obra=obra_id, estado='REGISTRADO'),
            'observados': _contar_asientos(id_obra=obra_id, estado='OBSERVADO'),
            'cerrados': _contar_asientos(id_obra=obra_id, estado='CERRADO'),
            'consultas_sin_absolver': consultas_sin_absolver,
            'plazo_vencido': _plazo_vencido_query().filter(AsientoCuaderno.id_obra == obra_id).count(),
            'incidencias_abiertas': incidencias_abiertas
        }
