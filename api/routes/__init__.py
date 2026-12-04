from routes.auth_routes import auth_bp
from routes.obra_routes import obras_bp
from routes.asiento_routes import asientos_bp
from routes.incidencia_routes import incidencias_bp
from routes.supervision_routes import supervision_bp
from routes.usuario_routes import usuarios_bp
from routes.verificacion_routes import verificacion_bp

__all__ = [
    'auth_bp',
    'obras_bp',
    'asientos_bp',
    'incidencias_bp',
    'supervision_bp',
    'usuarios_bp',
    'verificacion_bp'
]