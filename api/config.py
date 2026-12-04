import os
from datetime import timedelta
from dotenv import load_dotenv

# Cargar variables de entorno desde .env si existe
load_dotenv()

# Valores de relleno SOLO permitidos en desarrollo/pruebas.
_DEV_SECRET = 'dev-only-secret-no-usar-en-produccion'
_DEV_JWT_SECRET = 'dev-only-jwt-secret-no-usar-en-produccion'


class Config:
    """Configuración base compartida."""
    SECRET_KEY = os.getenv('SECRET_KEY', _DEV_SECRET)
    JWT_SECRET_KEY = os.getenv('JWT_SECRET_KEY', _DEV_JWT_SECRET)
    JWT_ACCESS_TOKEN_EXPIRES = timedelta(
        seconds=int(os.getenv('JWT_ACCESS_TOKEN_EXPIRES', 86400))
    )

    # Clave HMAC del sello de integridad.
    # Vive solo en el entorno del servidor: nunca en la BD ni en el repositorio.
    SITELOG_SELLO_KEY = os.getenv('SITELOG_SELLO_KEY', '')

    # Firebase Cloud Messaging (opcional): ruta al JSON de la cuenta de servicio.
    FIREBASE_CREDENTIALS = os.getenv('FIREBASE_CREDENTIALS', '')

    # URL pública del panel donde vive /verificar/{token} (contenido del QR).
    PANEL_BASE_URL = os.getenv('PANEL_BASE_URL', 'http://localhost:8080')

    # Reglas de geocerca (sección 8)
    GEOCERCA_EDAD_MAX_SEGUNDOS = int(os.getenv('GEOCERCA_EDAD_MAX_SEGUNDOS', 60))

    # Límite de peticiones del endpoint público /verificar/{token} (por IP y minuto)
    VERIFICAR_LIMITE_POR_MINUTO = int(os.getenv('VERIFICAR_LIMITE_POR_MINUTO', 30))
    # Cada cuántos minutos se revisan los plazos de absolución para avisar por FCM (0 = desactivado).
    AVISOS_PLAZO_CADA_MINUTOS = int(os.getenv('AVISOS_PLAZO_CADA_MINUTOS', 60))

    # Configuración de Base de Datos MySQL
    DB_USER = os.getenv('DB_USER', 'root')
    DB_PASSWORD = os.getenv('DB_PASSWORD', '')
    DB_HOST = os.getenv('DB_HOST', 'localhost')
    DB_PORT = os.getenv('DB_PORT', '3306')
    DB_NAME = os.getenv('DB_NAME', 'sitelog_db')

    # URI de conexión con PyMySQL
    SQLALCHEMY_DATABASE_URI = (
        f"mysql+pymysql://{DB_USER}:{DB_PASSWORD}@{DB_HOST}:{DB_PORT}/{DB_NAME}?charset=utf8mb4"
    )
    SQLALCHEMY_TRACK_MODIFICATIONS = False
    SQLALCHEMY_ENGINE_OPTIONS = {
        'pool_recycle': 280,
        'pool_pre_ping': True,
    }

    # Carga de archivos / Evidencias
    UPLOAD_FOLDER = os.path.join(os.path.dirname(os.path.abspath(__file__)), os.getenv('UPLOAD_FOLDER', 'uploads'))
    MAX_CONTENT_LENGTH = int(os.getenv('MAX_CONTENT_LENGTH', 16 * 1024 * 1024))  # 16 MB


class DevelopmentConfig(Config):
    """Configuración para desarrollo."""
    DEBUG = True
    TESTING = False


class ProductionConfig(Config):
    """Configuración para producción: exige secretos reales por variable de entorno."""
    DEBUG = False
    TESTING = False

    @classmethod
    def validar(cls):
        faltantes = []
        if cls.SECRET_KEY == _DEV_SECRET:
            faltantes.append('SECRET_KEY')
        if cls.JWT_SECRET_KEY == _DEV_JWT_SECRET:
            faltantes.append('JWT_SECRET_KEY')
        if not cls.SITELOG_SELLO_KEY:
            faltantes.append('SITELOG_SELLO_KEY')
        if faltantes:
            raise RuntimeError(
                'Configuración de producción incompleta. Defina las variables de entorno: '
                + ', '.join(faltantes)
            )


class TestingConfig(Config):
    """Configuración para pruebas automatizadas."""
    TESTING = True
    DEBUG = False
    SQLALCHEMY_DATABASE_URI = 'sqlite:///:memory:'
    SQLALCHEMY_ENGINE_OPTIONS = {}
    SITELOG_SELLO_KEY = 'clave-de-pruebas-sello'
    VERIFICAR_LIMITE_POR_MINUTO = 1000


config_by_name = {
    'development': DevelopmentConfig,
    'production': ProductionConfig,
    'testing': TestingConfig,
    'default': DevelopmentConfig
}
