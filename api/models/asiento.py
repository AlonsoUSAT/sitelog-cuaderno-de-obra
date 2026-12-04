from datetime import datetime
from database import db
from utils.tiempo import utcnow

# Ciclo de vida oficial (sección 5). BORRADOR solo existe en el dispositivo (Room).
ESTADOS_OFICIALES = ['REGISTRADO', 'OBSERVADO', 'CERRADO']

TIPO_CONSULTA = 'Consulta'
TIPO_NOTIFICACION = 'Notificación'
TIPO_INSTRUCCION = 'Instrucción'
TIPO_SOLICITUD = 'Solicitud de modificación'
TIPOS_VALIDOS = [TIPO_CONSULTA, TIPO_NOTIFICACION, TIPO_INSTRUCCION, TIPO_SOLICITUD]

# Quién puede redactar cada tipo (sección 5.2)
TIPOS_POR_ROL = {
    'Residente': [TIPO_CONSULTA, TIPO_NOTIFICACION, TIPO_SOLICITUD],
    'Supervisor': [TIPO_INSTRUCCION],
}

# Tipos que abren plazo de absolución
TIPOS_CON_PLAZO = [TIPO_CONSULTA, TIPO_SOLICITUD]
# Tipos que el Supervisor puede observar (asientos del Residente)
TIPOS_OBSERVABLES = [TIPO_CONSULTA, TIPO_NOTIFICACION, TIPO_SOLICITUD]

TIPO_CIERRE_ABSOLUCION = 'ABSOLUCION'
TIPO_CIERRE_CONFORMIDAD = 'CONFORMIDAD'


class AsientoCuaderno(db.Model):
    __tablename__ = 'asientos_cuaderno'
    __table_args__ = (
        db.UniqueConstraint('id_obra', 'numero_correlativo', name='uq_obra_correlativo'),
    )

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    uuid_operacion = db.Column(db.String(64), unique=True, nullable=True, index=True)
    id_obra = db.Column(db.Integer, db.ForeignKey('obras.id'), nullable=False, index=True)
    id_frente = db.Column(db.Integer, db.ForeignKey('frentes_obra.id'), nullable=False)
    numero_correlativo = db.Column(db.Integer, nullable=False)
    tipo = db.Column(db.String(50), nullable=False)
    titulo = db.Column(db.String(150), nullable=False)
    descripcion = db.Column(db.Text, nullable=False)
    id_asiento_referencia = db.Column(db.Integer, db.ForeignKey('asientos_cuaderno.id'), nullable=True)
    lat_registro = db.Column(db.Double, nullable=False)
    lon_registro = db.Column(db.Double, nullable=False)
    precision_m = db.Column(db.Double, nullable=False)
    fecha_captura = db.Column(db.DateTime, nullable=False)      # del dispositivo (informativa)
    fecha_registro = db.Column(db.DateTime, nullable=False)     # del servidor (oficial)
    fecha_limite_absolucion = db.Column(db.DateTime, nullable=True)
    estado = db.Column(db.Enum(*ESTADOS_OFICIALES, name='estado_asiento'), default='REGISTRADO', nullable=False, index=True)
    tipo_cierre = db.Column(db.String(20), nullable=True)
    fecha_formalizacion = db.Column(db.DateTime, nullable=True)
    hash_contenido = db.Column(db.String(64), nullable=True)
    sello_hmac = db.Column(db.String(64), nullable=True)
    token_verificacion = db.Column(db.String(64), unique=True, nullable=True, index=True)
    documento_sellado = db.Column(db.Text, nullable=True)       # versión canónica sellada
    id_usuario = db.Column(db.Integer, db.ForeignKey('usuarios.id'), nullable=False)

    # Relaciones
    usuario = db.relationship('Usuario', backref='asientos_registrados')
    referencia = db.relationship('AsientoCuaderno', remote_side=[id], backref='asientos_vinculados')
    respuestas = db.relationship('RespuestaAsiento', backref='asiento', lazy='dynamic',
                                 order_by='RespuestaAsiento.fecha_respuesta')
    incidencias = db.relationship('IncidenciaObra', backref='asiento', lazy='dynamic')
    evidencias = db.relationship('Evidencia', backref='asiento', lazy='dynamic')
    historial = db.relationship('HistorialCambio', backref='asiento', lazy='dynamic')

    # ------------------------------------------------------------------
    # Indicadores calculados (nunca se guardan en la columna estado)
    # ------------------------------------------------------------------
    @property
    def plazo_vencido(self) -> bool:
        return bool(
            self.estado in ('REGISTRADO', 'OBSERVADO')
            and self.fecha_limite_absolucion is not None
            and self.fecha_limite_absolucion < utcnow()
        )

    @property
    def consulta_sin_absolver(self) -> bool:
        return bool(self.tipo in TIPOS_CON_PLAZO and self.estado in ('REGISTRADO', 'OBSERVADO'))

    def to_dict(self, include_details=False):
        data = {
            'id': self.id,
            'uuid_operacion': self.uuid_operacion,
            'id_obra': self.id_obra,
            'obra_codigo': self.obra.codigo_contrato if self.obra else None,
            'id_frente': self.id_frente,
            'frente_nombre': self.frente.nombre_sector if self.frente else None,
            'numero_correlativo': self.numero_correlativo,
            'tipo': self.tipo,
            'titulo': self.titulo,
            'descripcion': self.descripcion,
            'id_asiento_referencia': self.id_asiento_referencia,
            'lat_registro': self.lat_registro,
            'lon_registro': self.lon_registro,
            'precision_m': self.precision_m,
            'fecha_captura': _iso(self.fecha_captura),
            'fecha_registro': _iso(self.fecha_registro),
            'fecha_limite_absolucion': _iso(self.fecha_limite_absolucion),
            'plazo_vencido': self.plazo_vencido,
            'consulta_sin_absolver': self.consulta_sin_absolver,
            'estado': self.estado,
            'tipo_cierre': self.tipo_cierre,
            'fecha_formalizacion': _iso(self.fecha_formalizacion),
            'hash_contenido': self.hash_contenido,
            'token_verificacion': self.token_verificacion,
            'id_usuario': self.id_usuario,
            'usuario_nombre': self.usuario.nombre if self.usuario else None,
        }
        if include_details:
            data['respuestas'] = [r.to_dict() for r in self.respuestas]
            data['incidencias'] = [i.to_dict(include_evidencias=True) for i in self.incidencias]
            data['evidencias'] = [e.to_dict() for e in self.evidencias]
            data['asientos_vinculados'] = [
                {'id': a.id, 'numero_correlativo': a.numero_correlativo, 'tipo': a.tipo,
                 'titulo': a.titulo, 'estado': a.estado}
                for a in self.asientos_vinculados
            ]
        return data

    def __repr__(self):
        return f"<AsientoCuaderno #{self.numero_correlativo} Obra {self.id_obra} [{self.estado}] - {self.titulo}>"


def _iso(valor):
    return valor.isoformat() if valor else None
