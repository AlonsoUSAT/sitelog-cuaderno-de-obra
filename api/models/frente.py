from database import db


class FrenteObra(db.Model):
    __tablename__ = 'frentes_obra'

    id = db.Column(db.Integer, primary_key=True, autoincrement=True)
    id_obra = db.Column(db.Integer, db.ForeignKey('obras.id'), nullable=False, index=True)
    nombre_sector = db.Column(db.String(100), nullable=False)
    latitud = db.Column(db.Double, nullable=False)
    longitud = db.Column(db.Double, nullable=False)
    # Geocerca circular: centro (latitud, longitud) + radio de tolerancia.
    radio_metros = db.Column(db.Double, default=50.0, nullable=False)
    activo = db.Column(db.Boolean, default=True, nullable=False)

    asientos = db.relationship('AsientoCuaderno', backref='frente', lazy='dynamic')

    def to_dict(self):
        return {
            'id': self.id,
            'id_obra': self.id_obra,
            'nombre_sector': self.nombre_sector,
            'latitud': self.latitud,
            'longitud': self.longitud,
            'radio_metros': self.radio_metros,
            'activo': self.activo
        }

    def __repr__(self):
        return f"<FrenteObra {self.nombre_sector} (Obra {self.id_obra})>"
