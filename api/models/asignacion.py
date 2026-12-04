from database import db
from utils.tiempo import utcnow


class AsignacionObra(db.Model):
    """
    Historial de responsables de cada obra (Residente / Supervisor / Administrador).

    La fila con fecha_fin NULL es la asignación vigente; al reasignar se cierra (fecha_fin) y se abre
    otra. Con este historial un Residente o Supervisor sigue viendo, en solo lectura, las obras en las
    que estuvo antes.
    """
    __tablename__ = 'asignaciones_obra'

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    id_obra = db.Column(db.Integer, db.ForeignKey('obras.id', ondelete='CASCADE'), nullable=False, index=True)
    id_usuario = db.Column(db.Integer, db.ForeignKey('usuarios.id', ondelete='CASCADE'), nullable=False, index=True)
    rol = db.Column(db.String(20), nullable=False)  # Residente / Supervisor / Administrador
    fecha_inicio = db.Column(db.DateTime, nullable=False, default=utcnow)
    fecha_fin = db.Column(db.DateTime, nullable=True)

    usuario = db.relationship('Usuario')

    def to_dict(self):
        return {
            'id': self.id,
            'id_obra': self.id_obra,
            'id_usuario': self.id_usuario,
            'usuario_nombre': self.usuario.nombre if self.usuario else None,
            'rol': self.rol,
            'fecha_inicio': self.fecha_inicio.isoformat() if self.fecha_inicio else None,
            'fecha_fin': self.fecha_fin.isoformat() if self.fecha_fin else None,
            'vigente': self.fecha_fin is None,
        }
