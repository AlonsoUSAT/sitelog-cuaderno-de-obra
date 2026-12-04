from datetime import datetime
from database import db
from models.asiento import AsientoCuaderno
from models.frente import FrenteObra
from models.historial import HistorialCambio
from models.obra import Obra
from models.respuesta import RespuestaAsiento
from utils.tiempo import utcnow


class AsientoRepository:
    """Capa de acceso a datos de asientos, respuestas e historial."""

    @staticmethod
    def get_by_id(asiento_id: int):
        return db.session.get(AsientoCuaderno, asiento_id)

    @staticmethod
    def get_by_id_with_lock(asiento_id: int):
        return AsientoCuaderno.query.filter_by(id=asiento_id).with_for_update().first()

    @staticmethod
    def get_by_token(token: str):
        if not token:
            return None
        return AsientoCuaderno.query.filter_by(token_verificacion=token.strip()).first()

    @staticmethod
    def get_by_uuid(uuid_operacion: str):
        if not uuid_operacion:
            return None
        return AsientoCuaderno.query.filter_by(uuid_operacion=uuid_operacion.strip()).first()

    @staticmethod
    def get_obra_con_bloqueo(id_obra: int):
        """SELECT ... FOR UPDATE sobre la fila de la obra: serializa la asignación del correlativo."""
        return Obra.query.filter_by(id=id_obra).populate_existing().with_for_update().first()

    @staticmethod
    def get_frente(id_frente: int):
        return db.session.get(FrenteObra, id_frente)

    @staticmethod
    def get_subsanaciones(id_asiento: int):
        return AsientoCuaderno.query.filter_by(id_asiento_referencia=id_asiento).all()

    @staticmethod
    def get_asientos_by_obra(id_obra: int, tipo: str = None, estado: str = None, id_frente: int = None,
                             plazo_vencido: bool = None, fecha_inicio=None, fecha_fin=None):
        query = AsientoCuaderno.query.filter_by(id_obra=id_obra)

        if tipo:
            query = query.filter(AsientoCuaderno.tipo == tipo.strip())
        if estado:
            query = query.filter(AsientoCuaderno.estado == estado.strip().upper())
        if id_frente:
            query = query.filter(AsientoCuaderno.id_frente == id_frente)
        if plazo_vencido is True:
            query = query.filter(
                AsientoCuaderno.estado.in_(['REGISTRADO', 'OBSERVADO']),
                AsientoCuaderno.fecha_limite_absolucion.isnot(None),
                AsientoCuaderno.fecha_limite_absolucion < utcnow()
            )
        if fecha_inicio:
            query = query.filter(AsientoCuaderno.fecha_registro >= fecha_inicio)
        if fecha_fin:
            query = query.filter(AsientoCuaderno.fecha_registro <= fecha_fin)

        return query.order_by(AsientoCuaderno.numero_correlativo.asc()).all()

    @staticmethod
    def agregar_historial(id_asiento, estado_anterior, estado_nuevo, comentario, id_usuario):
        """Inserta una fila de historial (solo inserción). No hace commit: lo decide el servicio."""
        historial = HistorialCambio(
            id_asiento=id_asiento,
            estado_anterior=estado_anterior,
            estado_nuevo=estado_nuevo,
            comentario=comentario,
            id_usuario=id_usuario,
            fecha=utcnow().replace(microsecond=0)
        )
        db.session.add(historial)
        return historial

    @staticmethod
    def agregar_respuesta(id_asiento, id_usuario, tipo_respuesta, descripcion, fecha=None):
        respuesta = RespuestaAsiento(
            id_asiento=id_asiento,
            id_usuario=id_usuario,
            tipo_respuesta=tipo_respuesta,
            descripcion=descripcion,
            fecha_respuesta=(fecha or utcnow()).replace(microsecond=0)
        )
        db.session.add(respuesta)
        db.session.flush()
        return respuesta

    @staticmethod
    def get_historial(id_asiento: int):
        return HistorialCambio.query.filter_by(id_asiento=id_asiento).order_by(
            HistorialCambio.fecha.asc(), HistorialCambio.id.asc()
        ).all()
