from database import db
from utils.tiempo import utcnow


class HistorialObra(db.Model):
    """Cambios de estado de una obra (En ejecución, Paralizada, Concluida) con su motivo. Solo inserción."""
    __tablename__ = 'historial_obra'

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    id_obra = db.Column(db.Integer, db.ForeignKey('obras.id', ondelete='CASCADE'), nullable=False, index=True)
    estado_anterior = db.Column(db.String(50), nullable=False)
    estado_nuevo = db.Column(db.String(50), nullable=False)
    comentario = db.Column(db.Text, nullable=False)
    id_usuario = db.Column(db.Integer, db.ForeignKey('usuarios.id'), nullable=False)
    fecha = db.Column(db.DateTime, default=utcnow, nullable=False)

    usuario = db.relationship('Usuario')

    def to_dict(self):
        return {
            'id': self.id,
            'id_obra': self.id_obra,
            'estado_anterior': self.estado_anterior,
            'estado_nuevo': self.estado_nuevo,
            'comentario': self.comentario,
            'id_usuario': self.id_usuario,
            'usuario_nombre': self.usuario.nombre if self.usuario else None,
            'fecha': self.fecha.isoformat() if self.fecha else None,
        }
