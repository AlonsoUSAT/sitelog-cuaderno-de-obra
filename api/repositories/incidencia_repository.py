from database import db
from models.asiento import AsientoCuaderno
from models.incidencia import IncidenciaObra
from models.evidencia import Evidencia


class IncidenciaRepository:
    """Capa de acceso a datos para incidencias y evidencias."""

    @staticmethod
    def get_by_id(incidencia_id: int):
        return db.session.get(IncidenciaObra, incidencia_id)

    @staticmethod
    def get_by_uuid(uuid_operacion: str):
        if not uuid_operacion:
            return None
        return IncidenciaObra.query.filter_by(uuid_operacion=uuid_operacion.strip()).first()

    @staticmethod
    def get_evidencia(evidencia_id: int):
        return db.session.get(Evidencia, evidencia_id)

    @staticmethod
    def get_all(usuario, id_asiento: int = None, id_obra: int = None, estado: str = None):
        """Incidencias visibles para el usuario según su rol/obras asignadas."""
        from models.obra import Obra
        query = IncidenciaObra.query.join(AsientoCuaderno, IncidenciaObra.id_asiento == AsientoCuaderno.id) \
                                    .join(Obra, AsientoCuaderno.id_obra == Obra.id)
        # Residente y Supervisor: su obra vigente y las obras en las que estuvieron antes (lectura).
        if usuario.rol in ('Residente', 'Supervisor'):
            from sqlalchemy import or_
            from repositories.asignacion_repository import AsignacionRepository
            columna = Obra.id_residente if usuario.rol == 'Residente' else Obra.id_supervisor
            anteriores = AsignacionRepository.ids_obras_anteriores(usuario.id)
            query = query.filter(or_(columna == usuario.id, Obra.id.in_(anteriores or [0])))

        if id_asiento is not None:
            query = query.filter(IncidenciaObra.id_asiento == id_asiento)
        if id_obra is not None:
            query = query.filter(AsientoCuaderno.id_obra == id_obra)
        if estado:
            query = query.filter(IncidenciaObra.estado == estado.strip().upper())
        return query.order_by(IncidenciaObra.fecha_registro.desc()).all()
