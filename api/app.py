"""
SiteLog API REST — punto de entrada.

Ejecutar:   python app.py
Comandos:   flask --app app.py init-db | seed-db | reset-db | migrar-db | demo-alterar <token> | notificar-plazos
"""
import os

import click
import pymysql
from flask import Flask
from config import config_by_name
from database import db, jwt, cors
from models import AsientoCuaderno, NotificacionLog  # también registra todos los modelos en SQLAlchemy
from utils.response import error_response, success_response
from utils.tiempo import utcnow

__version__ = '2.0.0'


def create_app(config_name=None):
    """
    Fábrica de aplicaciones (Application Factory Pattern).
    Permite instanciar la app Flask configurada según el entorno (desarrollo, testing o producción).
    """
    if config_name is None:
        config_name = os.getenv('FLASK_ENV', 'development')

    config_cls = config_by_name.get(config_name, config_by_name['default'])
    # En producción se exigen secretos reales (SECRET_KEY, JWT_SECRET_KEY, SITELOG_SELLO_KEY).
    if hasattr(config_cls, 'validar'):
        config_cls.validar()

    app = Flask(__name__)
    app.config.from_object(config_cls)

    # Asegurar existencia de directorio de subida de evidencias
    os.makedirs(app.config['UPLOAD_FOLDER'], exist_ok=True)

    # Inicializar extensiones
    db.init_app(app)
    jwt.init_app(app)
    cors.init_app(app)

    if not app.config.get('SITELOG_SELLO_KEY') and not app.config.get('TESTING'):
        app.logger.warning(
            'SITELOG_SELLO_KEY no está definida: no se podrán cerrar (sellar) asientos hasta configurarla en .env'
        )

    # Configuración de respuestas JWT en caso de error
    @jwt.unauthorized_loader
    def unauthorized_callback(callback):
        return error_response('Falta el encabezado Authorization con formato Bearer <token>', 401, 'TOKEN_FALTANTE')

    @jwt.invalid_token_loader
    def invalid_token_callback(callback):
        return error_response('Token JWT inválido o corrupto', 401, 'TOKEN_INVALIDO')

    @jwt.token_in_blocklist_loader
    def usuario_desactivado(jwt_header, jwt_payload):
        from models.usuario import Usuario
        try:
            usuario = db.session.get(Usuario, int(jwt_payload.get('sub')))
        except (TypeError, ValueError):
            return True
        return usuario is None or not usuario.activo

    @jwt.revoked_token_loader
    def usuario_desactivado_callback(jwt_header, jwt_payload):
        return error_response('Tu cuenta fue desactivada. Contacta al Administrador.', 401, 'USUARIO_INACTIVO')

    @jwt.expired_token_loader
    def expired_token_callback(jwt_header, jwt_payload):
        return error_response('El token JWT ha expirado. Inicie sesión nuevamente.', 401, 'TOKEN_EXPIRADO')

    # Registrar Blueprints
    from routes import (
        auth_bp,
        obras_bp,
        asientos_bp,
        incidencias_bp,
        supervision_bp,
        usuarios_bp,
        verificacion_bp
    )

    app.register_blueprint(auth_bp)
    app.register_blueprint(obras_bp)
    app.register_blueprint(asientos_bp)
    app.register_blueprint(incidencias_bp)
    app.register_blueprint(supervision_bp)
    app.register_blueprint(usuarios_bp)
    app.register_blueprint(verificacion_bp)

    # Ruta raíz informativa
    @app.route('/', methods=['GET'])
    def root():
        return success_response({
            'app': 'SiteLog - Cuaderno de Obra Digital API REST',
            'version': __version__,
            'health_check': '/api/health'
        }, 'Servidor operativo')

    # Endpoint de verificación de estado (Health Check)
    @app.route('/api/health', methods=['GET'])
    def health_check():
        return success_response({'version': __version__, 'environment': config_name}, 'API operativa')

    # Manejo explícito de errores HTTP en JSON (sin filtrar detalles internos)
    @app.errorhandler(400)
    def bad_request(_excepcion):
        return error_response('Petición inválida (Bad Request)', 400)

    @app.errorhandler(404)
    def not_found(_excepcion):
        return error_response('Recurso no encontrado', 404)

    @app.errorhandler(405)
    def method_not_allowed(_excepcion):
        return error_response('Método HTTP no permitido', 405)

    @app.errorhandler(413)
    def payload_too_large(_excepcion):
        return error_response('El archivo supera el tamaño máximo permitido', 413)

    @app.errorhandler(500)
    def internal_error(_excepcion):
        return error_response('Error interno del servidor', 500)

    return app


app = create_app(os.getenv('FLASK_ENV', 'development'))


def ensure_database_exists():
    """Crea la base de datos en MySQL si aún no existe antes de ejecutar SQLAlchemy."""
    db_host = app.config.get('DB_HOST', 'localhost')
    db_port = int(app.config.get('DB_PORT', 3306))
    db_user = app.config.get('DB_USER', 'root')
    db_password = app.config.get('DB_PASSWORD', '')
    db_name = app.config.get('DB_NAME', 'sitelog_db')

    connection = pymysql.connect(
        host=db_host, port=db_port, user=db_user, password=db_password, charset='utf8mb4'
    )
    try:
        with connection.cursor() as cursor:
            cursor.execute(
                f"CREATE DATABASE IF NOT EXISTS `{db_name}` "
                f"CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
            )
        connection.commit()
        print(f" [OK] Base de datos '{db_name}' verificada/creada en MySQL ({db_host}:{db_port}).")
    finally:
        connection.close()


@app.cli.command('init-db')
def init_db():
    """Crea la base de datos, las 11 tablas y los triggers de inmutabilidad en MySQL."""
    from scripts.db_setup import instalar_triggers, migrar_esquema
    with app.app_context():
        ensure_database_exists()
        db.create_all()
        migrar_esquema()
        print(" [OK] Tablas creadas: usuarios, obras, frentes_obra, asientos_cuaderno, respuestas_asiento,")
        print("      incidencias_obra, evidencias, historial_cambios, notificaciones_log, asignaciones_obra,")
        print("      historial_obra")
        n = instalar_triggers()
        print(f" [OK] {n} triggers de inmutabilidad instalados.")


@app.cli.command('seed-db')
def seed_db():
    """Carga los datos de demostración (7 usuarios, 2 obras, 8 frentes, asientos sellados...)."""
    from scripts.db_setup import instalar_triggers, migrar_esquema
    from scripts.seed import sembrar_datos
    with app.app_context():
        ensure_database_exists()
        db.create_all()
        migrar_esquema()
        instalar_triggers()
        if sembrar_datos():
            print(" [OK] Datos de demostración cargados. Usuarios: ver README (credenciales de prueba).")
        else:
            print(" [--] Ya existen asientos: no se cargó nada. Use `flask reset-db` para reiniciar.")


@app.cli.command('reset-db')
@click.confirmation_option(prompt='Esto BORRA todas las tablas de SiteLog y las vuelve a crear. ¿Continuar?')
def reset_db():
    """Borra y recrea el esquema, los triggers y los datos de demostración."""
    from scripts.db_setup import instalar_triggers
    from scripts.seed import sembrar_datos
    with app.app_context():
        ensure_database_exists()
        db.drop_all()
        db.create_all()
        instalar_triggers()
        sembrar_datos()
        print(" [OK] Base de datos reiniciada con los datos de demostración.")


@app.cli.command('migrar-db')
def migrar_db():
    """Pone al día una base existente: obras.id_administrador y el historial de asignaciones."""
    from scripts.db_setup import migrar_esquema
    with app.app_context():
        n = migrar_esquema()
        print(f" [OK] Esquema al día. Asignaciones registradas en el historial: {n}.")


@app.cli.command('demo-alterar')
@click.argument('token')
def demo_alterar(token):
    """
    DEMO (reto R5): altera a propósito un asiento CERRADO directamente en la BD para que
    /verificar/{token} lo detecte como ALTERADO. Desinstala el trigger, modifica y lo reinstala.
    """
    from sqlalchemy import text
    from scripts.db_setup import instalar_triggers, quitar_trigger
    with app.app_context():
        asiento = AsientoCuaderno.query.filter_by(token_verificacion=token).first()
        if not asiento:
            raise click.ClickException('No existe un asiento con ese token_verificacion.')
        asiento_id, numero = asiento.id, asiento.numero_correlativo
        # Cerrar la transacción de la lectura ANTES de tocar el trigger: si sigue abierta, MySQL mantiene
        # un bloqueo de metadatos sobre la tabla y DROP TRIGGER (otra conexión) esperaría para siempre.
        db.session.remove()
        quitar_trigger('trg_asientos_bu')
        try:
            with db.engine.begin() as con:
                con.execute(
                    text("UPDATE asientos_cuaderno SET descripcion = CONCAT(descripcion, ' [ALTERADO EN BD]') "
                         "WHERE id = :id"), {'id': asiento_id})
        finally:
            instalar_triggers()
        print(f" [OK] Asiento N.º {numero} alterado en la BD. "
              f"GET /verificar/{token} debe responder ALTERADO.")


@app.cli.command('notificar-plazos')
def notificar_plazos():
    """Envía FCM por plazos de absolución por vencer (<48 h) o vencidos (también corre solo, ver abajo)."""
    from services.notificacion_service import enviar_avisos_de_plazo
    with app.app_context():
        print(f" [OK] {enviar_avisos_de_plazo()} notificaciones de plazo enviadas.")


def iniciar_avisos_de_plazo(aplicacion, cada_minutos: int):
    """
    Revisa los plazos de absolución cada `cada_minutos` mientras el servidor está encendido, para que los
    avisos de «plazo por vencer» y «plazo vencido» (Módulo 8) lleguen sin ejecutar ningún comando.
    """
    import threading
    import time
    from services.notificacion_service import enviar_avisos_de_plazo

    def ciclo():
        while True:
            try:
                with aplicacion.app_context():
                    n = enviar_avisos_de_plazo()
                    if n:
                        aplicacion.logger.info('Avisos de plazo enviados: %s', n)
            except Exception:  # noqa: BLE001 - un fallo no debe detener la API
                aplicacion.logger.exception('Error al revisar los plazos de absolución')
            time.sleep(cada_minutos * 60)

    threading.Thread(target=ciclo, name='avisos-de-plazo', daemon=True).start()


if __name__ == '__main__':
    port = int(os.getenv('PORT', 5000))
    debug = app.config.get('DEBUG', False)
    minutos = int(app.config.get('AVISOS_PLAZO_CADA_MINUTOS', 60))
    # Con el recargador de Flask el código corre en dos procesos: la revisión solo arranca en el que atiende.
    if minutos > 0 and (not debug or os.environ.get('WERKZEUG_RUN_MAIN') == 'true'):
        iniciar_avisos_de_plazo(app, minutos)
    app.run(host='0.0.0.0', port=port, debug=debug)
