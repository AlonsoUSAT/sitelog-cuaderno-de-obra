from datetime import datetime
from database import db
from utils.tiempo import utcnow

TIPO_RESPUESTA_ABSOLUCION = 'ABSOLUCION'
TIPO_RESPUESTA_OBSERVACION = 'OBSERVACION'
TIPO_RESPUESTA_CONFORMIDAD = 'CONFORMIDAD'


class RespuestaAsiento(db.Model):
    __tablename__ = 'respuestas_asiento'

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    id_asiento = db.Column(db.Integer, db.ForeignKey('asientos_cuaderno.id'), nullable=False, index=True)
    id_usuario = db.Column(db.Integer, db.ForeignKey('usuarios.id'), nullable=False)
    tipo_respuesta = db.Column(
        db.Enum('ABSOLUCION', 'OBSERVACION', 'CONFORMIDAD', name='tipo_respuesta'), nullable=False
    )
    descripcion = db.Column(db.Text, nullable=False)
    fecha_respuesta = db.Column(db.DateTime, default=lambda: utcnow().replace(microsecond=0), nullable=False)

    usuario = db.relationship('Usuario', backref='respuestas_emitidas')

    def to_dict(self):
        return {
            'id': self.id,
            'id_asiento': self.id_asiento,
            'id_usuario': self.id_usuario,
            'usuario_nombre': self.usuario.nombre if self.usuario else None,
            'tipo_respuesta': self.tipo_respuesta,
            'descripcion': self.descripcion,
            'fecha_respuesta': self.fecha_respuesta.isoformat() if self.fecha_respuesta else None
        }

    def __repr__(self):
        return f"<RespuestaAsiento #{self.id} Asiento {self.id_asiento} [{self.tipo_respuesta}]>"
