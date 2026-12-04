from database import db
from models.asignacion import AsignacionObra
from models.obra import Obra
from utils.tiempo import utcnow

# Una obra Concluida ya no ocupa a su Residente ni a su Supervisor.
ESTADO_LIBERA = 'Concluida'


class AsignacionRepository:
    """Historial de responsables por obra y la regla «una sola obra activa por persona»."""

    @staticmethod
    def ids_obras_anteriores(usuario_id: int) -> set:
        """Obras en las que el usuario estuvo asignado alguna vez (vigente o ya cerrada)."""
        filas = db.session.query(AsignacionObra.id_obra).filter(AsignacionObra.id_usuario == usuario_id).all()
        return {f[0] for f in filas}

    @staticmethod
    def ultima_asignacion(usuario_id: int, obra_id: int):
        return (AsignacionObra.query
                .filter_by(id_usuario=usuario_id, id_obra=obra_id)
                .order_by(AsignacionObra.fecha_inicio.desc(), AsignacionObra.id.desc())
                .first())

    @staticmethod
    def obra_activa_de(usuario_id: int, rol: str, excluir_obra_id: int = None):
        """Obra no concluida en la que el usuario es hoy el Residente (o el Supervisor)."""
        columna = Obra.id_residente if rol == 'Residente' else Obra.id_supervisor
        q = Obra.query.filter(columna == usuario_id, Obra.estado != ESTADO_LIBERA)
        if excluir_obra_id is not None:
            q = q.filter(Obra.id != excluir_obra_id)
        return q.order_by(Obra.id.asc()).first()

    @staticmethod
    def registrar_cambio(obra_id: int, rol: str, id_anterior, id_nuevo, ahora=None):
        """Cierra la asignación vigente de ese rol en la obra y abre la del nuevo responsable."""
        if id_anterior == id_nuevo:
            return
        ahora = ahora or utcnow()
        abiertas = AsignacionObra.query.filter_by(id_obra=obra_id, rol=rol, fecha_fin=None).all()
        for fila in abiertas:
            fila.fecha_fin = ahora
        # Obra sin historial previo: se deja constancia del responsable saliente para que siga viéndola.
        if id_anterior is not None and not any(f.id_usuario == id_anterior for f in abiertas):
            db.session.add(AsignacionObra(id_obra=obra_id, id_usuario=id_anterior, rol=rol,
                                          fecha_inicio=ahora, fecha_fin=ahora))
        if id_nuevo is not None:
            db.session.add(AsignacionObra(id_obra=obra_id, id_usuario=id_nuevo, rol=rol, fecha_inicio=ahora))

    @staticmethod
    def historial_de_obra(obra_id: int):
        return (AsignacionObra.query.filter_by(id_obra=obra_id)
                .order_by(AsignacionObra.fecha_inicio.asc(), AsignacionObra.id.asc()).all())
