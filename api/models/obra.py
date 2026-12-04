from sqlalchemy import and_, exists

from database import db

# Estados que se guardan. Toda obra nace «En ejecución»; el Administrador la pasa a Paralizada o
# Concluida con «Cambiar estado» (PUT /obras/{id}/estado). Concluida es final y deja la obra en solo lectura.
ESTADO_INICIAL = 'En ejecución'
ESTADO_PARALIZADA = 'Paralizada'
ESTADO_CONCLUIDA = 'Concluida'
ESTADOS_OBRA = [ESTADO_INICIAL, ESTADO_PARALIZADA, ESTADO_CONCLUIDA]
# «Con observaciones» no se elige: se calcula. Una obra en ejecución lo muestra mientras tenga algún
# asiento OBSERVADO (la observación sigue abierta hasta que el Supervisor la absuelve).
ESTADO_CON_OBSERVACIONES = 'Con observaciones'
ESTADOS_VISIBLES = [ESTADO_INICIAL, ESTADO_CON_OBSERVACIONES, ESTADO_PARALIZADA, ESTADO_CONCLUIDA]

# Respuesta común cuando se intenta escribir en una obra Concluida (solo lectura).
ERROR_OBRA_CONCLUIDA = ("La obra está Concluida: su Cuaderno de Obra quedó cerrado y solo se puede consultar", 409,
                        {'codigo': 'OBRA_CONCLUIDA'})


def _tiene_observados():
    from models.asiento import AsientoCuaderno
    return exists().where(and_(AsientoCuaderno.id_obra == Obra.id, AsientoCuaderno.estado == 'OBSERVADO'))


def filtro_estado_visible(estado: str):
    """Condición SQL para filtrar obras por el estado que se muestra (incluido el calculado)."""
    if estado == ESTADO_CON_OBSERVACIONES:
        return and_(Obra.estado == ESTADO_INICIAL, _tiene_observados())
    if estado == ESTADO_INICIAL:
        return and_(Obra.estado == ESTADO_INICIAL, ~_tiene_observados())
    return Obra.estado == estado


class Obra(db.Model):
    __tablename__ = 'obras'

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    codigo_contrato = db.Column(db.String(50), unique=True, nullable=False, index=True)
    nombre = db.Column(db.String(150), nullable=False)
    # Punto de referencia: solo sirve para centrar el mapa (la geocerca vive en cada frente).
    lat_referencia = db.Column(db.Double, nullable=False)
    lon_referencia = db.Column(db.Double, nullable=False)
    # Contador oficial del correlativo (se incrementa bajo SELECT ... FOR UPDATE).
    ultimo_correlativo = db.Column(db.Integer, default=0, nullable=False)
    plazo_absolucion_dias = db.Column(db.Integer, default=7, nullable=False)
    estado = db.Column(db.String(50), default=ESTADO_INICIAL, nullable=False)
    id_residente = db.Column(db.Integer, db.ForeignKey('usuarios.id'), nullable=True)
    id_supervisor = db.Column(db.Integer, db.ForeignKey('usuarios.id'), nullable=True)
    # Administrador Contractual responsable de la obra (quien la registró).
    id_administrador = db.Column(db.Integer, db.ForeignKey('usuarios.id'), nullable=True)

    # Relaciones
    residente = db.relationship('Usuario', foreign_keys=[id_residente], backref='obras_residente')
    supervisor = db.relationship('Usuario', foreign_keys=[id_supervisor], backref='obras_supervisor')
    administrador = db.relationship('Usuario', foreign_keys=[id_administrador])
    frentes = db.relationship('FrenteObra', backref='obra', lazy='dynamic', cascade='all, delete-orphan')
    asientos = db.relationship('AsientoCuaderno', backref='obra', lazy='dynamic')

    def to_dict(self, include_frentes=False):
        data = {
            'id': self.id,
            'codigo_contrato': self.codigo_contrato,
            'nombre': self.nombre,
            'lat_referencia': self.lat_referencia,
            'lon_referencia': self.lon_referencia,
            'ultimo_correlativo': self.ultimo_correlativo,
            'plazo_absolucion_dias': self.plazo_absolucion_dias,
            'estado': self.estado_visible,
            'id_residente': self.id_residente,
            'residente_nombre': self.residente.nombre if self.residente else None,
            'id_supervisor': self.id_supervisor,
            'supervisor_nombre': self.supervisor.nombre if self.supervisor else None,
            'id_administrador': self.id_administrador,
            'administrador_nombre': self.administrador.nombre if self.administrador else None
        }
        if include_frentes:
            data['frentes'] = [f.to_dict() for f in self.frentes.filter_by(activo=True)]
        return data

    @property
    def estado_visible(self) -> str:
        """El estado guardado, salvo que una obra en ejecución con asientos Observados se muestra «Con observaciones»."""
        if self.estado == ESTADO_INICIAL:
            from models.asiento import AsientoCuaderno
            if AsientoCuaderno.query.filter_by(id_obra=self.id, estado='OBSERVADO').first() is not None:
                return ESTADO_CON_OBSERVACIONES
        return self.estado

    @property
    def concluida(self) -> bool:
        return self.estado == ESTADO_CONCLUIDA

    def __repr__(self):
        return f"<Obra {self.codigo_contrato} - {self.nombre}>"
