from datetime import datetime
from database import db
from utils.tiempo import utcnow


class Evidencia(db.Model):
    __tablename__ = 'evidencias'

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    id_asiento = db.Column(db.Integer, db.ForeignKey('asientos_cuaderno.id'), nullable=False, index=True)
    id_incidencia = db.Column(db.Integer, db.ForeignKey('incidencias_obra.id'), nullable=True, index=True)
    ruta_archivo = db.Column(db.String(255), nullable=False)
    hash_sha256 = db.Column(db.String(64), nullable=False)   # huella del archivo recibido
    tipo_mime = db.Column(db.String(100), nullable=False)
    tamano_bytes = db.Column(db.Integer, nullable=False)
    fecha = db.Column(db.DateTime, default=lambda: utcnow().replace(microsecond=0), nullable=False)

    def to_dict(self):
        return {
            'id': self.id,
            'id_asiento': self.id_asiento,
            'id_incidencia': self.id_incidencia,
            'ruta_archivo': self.ruta_archivo,
            'hash_sha256': self.hash_sha256,
            'tipo_mime': self.tipo_mime,
            'tamano_bytes': self.tamano_bytes,
            'fecha': self.fecha.isoformat() if self.fecha else None
        }

    def __repr__(self):
        return f"<Evidencia #{self.id} Archivo {self.ruta_archivo}>"
