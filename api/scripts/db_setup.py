"""Utilidades de base de datos: creación del esquema y de los triggers de inmutabilidad."""
import os
import re


from database import db

TRIGGERS_SQL = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'sql', 'triggers.sql')


def _leer_sentencias_triggers():
    """Parsea sql/triggers.sql (formato DELIMITER $$) en sentencias independientes."""
    with open(TRIGGERS_SQL, encoding='utf-8') as fh:
        contenido = fh.read()
    # Quitar comentarios de línea y directivas DELIMITER del cliente mysql.
    lineas = [l for l in contenido.splitlines()
              if not l.strip().startswith('--') and not l.strip().upper().startswith('DELIMITER')]
    return [s.strip() for s in '\n'.join(lineas).split('$$') if s.strip()]


def instalar_triggers():
    """Instala (o reinstala) los triggers. Solo aplica a MySQL/MariaDB."""
    if db.engine.dialect.name not in ('mysql', 'mariadb'):
        return 0
    sentencias = _leer_sentencias_triggers()
    with db.engine.begin() as conexion:
        for sentencia in sentencias:
            conexion.exec_driver_sql(sentencia)
    return len([s for s in sentencias if s.upper().startswith('CREATE TRIGGER')])


def migrar_esquema():
    """
    Pone al día una base creada con una versión anterior (idempotente):
      - agrega obras.id_administrador si falta (db.create_all no altera tablas existentes);
      - crea asignaciones_obra e historial_obra (db.create_all) y registra a los responsables actuales de cada
        obra que aún no tenga historial;
      - agrega incidencias_obra.impacto_evaluado si falta (impacto que evalúa el Supervisor al resolverla).
    Devuelve el número de asignaciones creadas.
    """
    from sqlalchemy import inspect
    from models.asignacion import AsignacionObra
    from models.asiento import AsientoCuaderno
    from models.obra import Obra
    from models.usuario import Usuario
    from utils.tiempo import utcnow

    columnas = {c['name'] for c in inspect(db.engine).get_columns('obras')}
    if 'id_administrador' not in columnas:
        with db.engine.begin() as conexion:
            conexion.exec_driver_sql('ALTER TABLE obras ADD COLUMN id_administrador INT NULL')
            if db.engine.dialect.name in ('mysql', 'mariadb'):
                conexion.exec_driver_sql('ALTER TABLE obras ADD CONSTRAINT fk_obras_administrador '
                                         'FOREIGN KEY (id_administrador) REFERENCES usuarios(id) '
                                         'ON DELETE SET NULL')
    db.create_all()   # también crea historial_obra si falta

    # El impacto reportado por el Residente es inmutable (trigger); la evaluación del Supervisor va aparte.
    columnas_inc = {c['name'] for c in inspect(db.engine).get_columns('incidencias_obra')}
    if 'impacto_evaluado' not in columnas_inc:
        with db.engine.begin() as conexion:
            conexion.exec_driver_sql('ALTER TABLE incidencias_obra ADD COLUMN impacto_evaluado VARCHAR(255) NULL')

    # «Con observaciones» ya no se guarda: se calcula con los asientos Observados.
    with db.engine.begin() as conexion:
        conexion.exec_driver_sql("UPDATE obras SET estado = 'En ejecución' WHERE estado = 'Con observaciones'")

    admin = Usuario.query.filter_by(rol='Administrador', activo=True).order_by(Usuario.id).first()
    creadas = 0
    for obra in Obra.query.order_by(Obra.id).all():
        if obra.id_administrador is None and admin is not None:
            obra.id_administrador = admin.id
        if AsignacionObra.query.filter_by(id_obra=obra.id).first():
            continue
        primero = (db.session.query(db.func.min(AsientoCuaderno.fecha_registro))
                   .filter(AsientoCuaderno.id_obra == obra.id).scalar())
        inicio = primero or utcnow()
        for rol, uid in (('Administrador', obra.id_administrador), ('Residente', obra.id_residente),
                         ('Supervisor', obra.id_supervisor)):
            if uid:
                db.session.add(AsignacionObra(id_obra=obra.id, id_usuario=uid, rol=rol, fecha_inicio=inicio))
                creadas += 1
    db.session.commit()
    return creadas


def quitar_trigger(nombre: str):
    if not re.fullmatch(r'[a-z_]+', nombre):
        raise ValueError('nombre de trigger inválido')
    with db.engine.begin() as conexion:
        conexion.exec_driver_sql(f'DROP TRIGGER IF EXISTS {nombre}')
