from datetime import datetime
from database import db
from utils.tiempo import utcnow

CATALOGO_TIPOS_INCIDENCIA = [
    'Retraso de proveedor',
    'Vicio oculto',
    'Clima adverso',
    'Interferencia de terceros',
    'Otro'
]

ESTADOS_INCIDENCIA = ['ABIERTA', 'EN_ATENCION', 'RESUELTA']
# Ciclo propio de la incidencia, independiente del asiento (sección 5.4)
TRANSICIONES_INCIDENCIA = {
    'ABIERTA': ['EN_ATENCION'],
    'EN_ATENCION': ['RESUELTA'],
    'RESUELTA': [],
}


class IncidenciaObra(db.Model):
    __tablename__ = 'incidencias_obra'

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    uuid_operacion = db.Column(db.String(64), unique=True, nullable=True, index=True)
    id_asiento = db.Column(db.Integer, db.ForeignKey('asientos_cuaderno.id'), nullable=False, index=True)
    tipo_incidencia = db.Column(db.String(100), nullable=False)
    descripcion = db.Column(db.Text, nullable=False)
    impacto_contractual = db.Column(db.String(255), default='Por evaluar', nullable=False)
    # Lo reportado por el Residente es inmutable (trigger); la evaluación del Supervisor se guarda aparte.
    impacto_evaluado = db.Column(db.String(255), nullable=True)
    estado = db.Column(db.Enum(*ESTADOS_INCIDENCIA, name='estado_incidencia'), default='ABIERTA', nullable=False)
    fecha_registro = db.Column(db.DateTime, default=lambda: utcnow().replace(microsecond=0), nullable=False)
    id_usuario = db.Column(db.Integer, db.ForeignKey('usuarios.id'), nullable=False)

    usuario = db.relationship('Usuario', backref='incidencias_registradas')
    evidencias = db.relationship('Evidencia', backref='incidencia', lazy='dynamic')

    def to_dict(self, include_evidencias=False):
        data = {
            'id': self.id,
            'uuid_operacion': self.uuid_operacion,
            'id_asiento': self.id_asiento,
            'tipo_incidencia': self.tipo_incidencia,
            'descripcion': self.descripcion,
            'impacto_contractual': self.impacto_contractual,
            'impacto_evaluado': self.impacto_evaluado,
            'estado': self.estado,
            'fecha_registro': self.fecha_registro.isoformat() if self.fecha_registro else None,
            'id_usuario': self.id_usuario,
            'usuario_nombre': self.usuario.nombre if self.usuario else None,
        }
        if include_evidencias:
            data['evidencias'] = [e.to_dict() for e in self.evidencias]
        return data

    def __repr__(self):
        return f"<IncidenciaObra #{self.id} Asiento {self.id_asiento} - {self.tipo_incidencia}>"
