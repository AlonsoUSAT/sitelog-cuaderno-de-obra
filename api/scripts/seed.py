"""
Datos de demostración con sellos HMAC reales.

Escenario: 2 obras (En ejecución / Con observaciones), 8 frentes, asientos de los cuatro tipos en
REGISTRADO / OBSERVADO (con su subsanación) / CERRADO, uno con plazo vencido, dos incidencias de tipos
distintos (una con foto) y notificaciones de eventos distintos.

Responsables (un Residente y un Supervisor solo pueden estar en UNA obra a la vez):
  - OBRA-2026-CHIC-01: residente@ / supervisor@.
  - OBRA-2026-PIM-02: residente2@ / supervisor2@. Antes la llevaban residente@ / supervisor@, que la
    siguen viendo en solo lectura como «obra anterior».
  - residente3@ / supervisor3@ quedan libres para asignarlos a una obra nueva.
"""
import hashlib
import os
import struct
import uuid
import zlib
from datetime import datetime, timedelta

from flask import current_app

from database import db
from models import (
    Usuario, Obra, FrenteObra, AsientoCuaderno, IncidenciaObra, Evidencia, NotificacionLog, AsignacionObra
)
from models.asiento import TIPOS_CON_PLAZO
from repositories.asiento_repository import AsientoRepository
from services.sello_service import SelloService
from utils.tiempo import utcnow

# Credenciales de demostración (documentadas en el README)
USUARIOS_DEMO = [
    ('Ing. Carlos Mendoza (Administrador)', 'admin@sitelog.pe', 'Administrador', 'CIP-100234', 'admin123'),
    ('Ing. Alonso Pérez (Residente)', 'residente@sitelog.pe', 'Residente', 'CIP-245890', 'residente123'),
    ('Ing. Diana Salazar (Supervisora)', 'supervisor@sitelog.pe', 'Supervisor', 'CIP-189745', 'supervisor123'),
    ('Ing. Rosa Quispe (Residente)', 'residente2@sitelog.pe', 'Residente', 'CIP-251337', 'residente123'),
    ('Ing. Jorge Ramos (Supervisor)', 'supervisor2@sitelog.pe', 'Supervisor', 'CIP-190221', 'supervisor123'),
    ('Ing. Luis Vera (Residente)', 'residente3@sitelog.pe', 'Residente', 'CIP-262418', 'residente123'),
    ('Ing. Ana Torres (Supervisora)', 'supervisor3@sitelog.pe', 'Supervisor', 'CIP-195530', 'supervisor123'),
]

# (nombre, latitud, longitud, radio_m) - coordenadas reales de la zona de prueba (Chiclayo / Pimentel)
FRENTES_OBRA1 = [
    ('Sector A: Intersección Av. Bolognesi', -6.77100, -79.84050, 50.0),
    ('Sector B: Tramo Plaza Principal', -6.77140, -79.84090, 50.0),
    ('Sector C: Tramo Mercado Central', -6.77180, -79.84120, 60.0),
    ('Sector D: Cruce Pedro Ruiz', -6.77220, -79.84160, 50.0),
]
FRENTES_OBRA2 = [
    ('Módulo 1: Emergencia y Triaje', -6.83710, -79.93400, 50.0),
    ('Módulo 2: Consulta Externa', -6.83725, -79.93415, 50.0),
    ('Módulo 3: Hospitalización y Quirófano', -6.83740, -79.93430, 80.0),
    ('Módulo 4: Subestación Eléctrica y Almacén', -6.83755, -79.93445, 50.0),
]


def _png_gris(lado=64) -> bytes:
    """PNG válido de color gris generado sin dependencias externas (evidencia de demostración)."""
    def chunk(tipo, datos):
        c = struct.pack('>I', len(datos)) + tipo + datos
        return c + struct.pack('>I', zlib.crc32(tipo + datos) & 0xffffffff)
    fila = b'\x00' + bytes([150, 150, 150]) * lado
    cuerpo = zlib.compress(fila * lado)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', lado, lado, 8, 2, 0, 0, 0))
            + chunk(b'IDAT', cuerpo) + chunk(b'IEND', b''))


def _crear_asiento(obra, frente, autor, tipo, titulo, descripcion, hace_dias, *, hace_horas_captura=0,
                   referencia=None, precision=10.0):
    """Inserta un asiento REGISTRADO como lo haría POST /asientos, pero con fecha retroactiva."""
    ahora = utcnow().replace(microsecond=0)
    fecha_registro = ahora - timedelta(days=hace_dias)
    obra.ultimo_correlativo += 1
    asiento = AsientoCuaderno(
        uuid_operacion=str(uuid.uuid4()),
        id_obra=obra.id,
        id_frente=frente.id,
        numero_correlativo=obra.ultimo_correlativo,
        tipo=tipo,
        titulo=titulo,
        descripcion=descripcion,
        id_asiento_referencia=referencia.id if referencia else None,
        lat_registro=frente.latitud + 0.00004,      # ~4 m del centro: dentro de la geocerca
        lon_registro=frente.longitud + 0.00003,
        precision_m=precision,
        fecha_captura=fecha_registro - timedelta(hours=hace_horas_captura, seconds=5),
        fecha_registro=fecha_registro,
        fecha_limite_absolucion=(fecha_registro + timedelta(days=obra.plazo_absolucion_dias)
                                 if tipo in TIPOS_CON_PLAZO else None),
        estado='REGISTRADO',
        id_usuario=autor.id
    )
    db.session.add(asiento)
    db.session.flush()
    AsientoRepository.agregar_historial(
        asiento.id, None, 'REGISTRADO', f'Registro oficial del asiento N.º {asiento.numero_correlativo}', autor.id
    )
    return asiento


def _cerrar(asiento, usuario, tipo_respuesta, tipo_cierre, texto, hace_dias):
    fecha = utcnow().replace(microsecond=0) - timedelta(days=hace_dias)
    AsientoRepository.agregar_respuesta(asiento.id, usuario.id, tipo_respuesta, texto, fecha=fecha)
    estado_previo = asiento.estado
    with db.session.no_autoflush:
        SelloService.sellar(asiento, tipo_cierre, ahora=fecha)
        asiento.estado = 'CERRADO'
    AsientoRepository.agregar_historial(asiento.id, estado_previo, 'CERRADO', f'{tipo_cierre}: {texto}', usuario.id)
    db.session.flush()


def _observar(asiento, supervisor, comentario, hace_dias):
    AsientoRepository.agregar_respuesta(asiento.id, supervisor.id, 'OBSERVACION', comentario,
                                        fecha=utcnow() - timedelta(days=hace_dias))
    asiento.estado = 'OBSERVADO'
    AsientoRepository.agregar_historial(asiento.id, 'REGISTRADO', 'OBSERVADO', comentario, supervisor.id)
    db.session.flush()


def sembrar_datos():
    """Carga los datos de demostración. Es idempotente: no hace nada si ya hay asientos."""
    if not current_app.config.get('SITELOG_SELLO_KEY'):
        raise RuntimeError('Defina SITELOG_SELLO_KEY en el .env antes de ejecutar seed-db '
                           '(los asientos cerrados de demostración se sellan con esa clave).')

    # 1. Usuarios -----------------------------------------------------------
    usuarios = {}
    for nombre, correo, rol, colegiatura, password in USUARIOS_DEMO:
        u = Usuario.query.filter_by(correo=correo).first()
        if not u:
            u = Usuario(nombre=nombre, correo=correo, rol=rol, colegiatura=colegiatura, activo=True)
            u.set_password(password)
            db.session.add(u)
        usuarios[correo] = u
    db.session.flush()
    admin = usuarios['admin@sitelog.pe']
    res, sup = usuarios['residente@sitelog.pe'], usuarios['supervisor@sitelog.pe']
    res2, sup2 = usuarios['residente2@sitelog.pe'], usuarios['supervisor2@sitelog.pe']

    if AsientoCuaderno.query.count() > 0:
        db.session.commit()
        return False

    # 2. Obras y frentes ----------------------------------------------------
    obra1 = Obra(codigo_contrato='OBRA-2026-CHIC-01',
                 nombre='Mejoramiento de la Transitabilidad Urbana en Av. Balta - Chiclayo',
                 lat_referencia=-6.77137, lon_referencia=-79.84088, plazo_absolucion_dias=7,
                 estado='En ejecución', id_residente=res.id, id_supervisor=sup.id, id_administrador=admin.id)
    # PIM-02 se muestra «Con observaciones» porque tiene asientos Observados (estado calculado).
    obra2 = Obra(codigo_contrato='OBRA-2026-PIM-02',
                 nombre='Construcción del Centro de Salud Nivel I-4 en Pimentel',
                 lat_referencia=-6.83720, lon_referencia=-79.93410, plazo_absolucion_dias=5,
                 estado='En ejecución', id_residente=res2.id, id_supervisor=sup2.id,
                 id_administrador=admin.id)
    db.session.add_all([obra1, obra2])
    db.session.flush()

    f1 = [FrenteObra(id_obra=obra1.id, nombre_sector=n, latitud=la, longitud=lo, radio_metros=r)
          for n, la, lo, r in FRENTES_OBRA1]
    f2 = [FrenteObra(id_obra=obra2.id, nombre_sector=n, latitud=la, longitud=lo, radio_metros=r)
          for n, la, lo, r in FRENTES_OBRA2]
    db.session.add_all(f1 + f2)
    db.session.flush()

    # 3. Obra 1: un asiento de cada tipo, uno CERRADO por conformidad, otro por absolución,
    #            y una Consulta con plazo vencido ---------------------------------------
    a1 = _crear_asiento(obra1, f1[0], res, 'Notificación', 'Apertura del Cuaderno de Obra Digital y entrega de terreno',
                        'Se deja constancia del inicio oficial de partidas preliminares en el Sector A con '
                        'presencia del Residente y la Supervisión.', hace_dias=20)
    _cerrar(a1, sup, 'CONFORMIDAD', 'CONFORMIDAD',
            'Se da por conforme el acta de entrega de terreno y trazo inicial en el Sector A.', hace_dias=19)

    a2 = _crear_asiento(obra1, f1[0], res, 'Consulta', 'Consulta sobre interferencia de red de agua potable matriz',
                        'Durante la excavación de subrasante a -1.20 m se halló tubería PVC no contemplada en el '
                        'expediente técnico. Se solicita absolución.', hace_dias=15, hace_horas_captura=2)
    # hace 15 días con plazo de 7 días: PLAZO VENCIDO

    a3 = _crear_asiento(obra1, f1[1], sup, 'Instrucción', 'Instrucción de señalización de seguridad en el Tramo Plaza',
                        'Se instruye implementar señalización y cerco perimétrico en la zona de excavación '
                        'antes de reanudar los trabajos.', hace_dias=2)

    a4 = _crear_asiento(obra1, f1[2], res, 'Solicitud de modificación', 'Solicitud de adicional por mejoramiento de suelo',
                        'Se registra sustento técnico del ensayo de mecánica de suelos para reemplazo del estrato '
                        'arcilloso en el Tramo Mercado Central.', hace_dias=10)
    _cerrar(a4, sup, 'ABSOLUCION', 'ABSOLUCION',
            'Se absuelve favorablemente: procede el adicional según el informe técnico adjunto.', hace_dias=8)

    a5 = _crear_asiento(obra1, f1[3], res, 'Consulta', 'Consulta sobre cota de rasante en el cruce Pedro Ruiz',
                        'La cota de rasante del plano difiere 8 cm de la cota existente en la intersección.',
                        hace_dias=1)

    # 4. Obra 2: CERRADO por conformidad del Residente, OBSERVADO con su subsanación -----
    b1 = _crear_asiento(obra2, f2[0], sup, 'Instrucción', 'Instrucción de protección del acero de refuerzo expuesto',
                        'Se instruye cubrir el acero expuesto en columnas del Módulo 1 para evitar oxidación.',
                        hace_dias=12)
    _cerrar(b1, res, 'CONFORMIDAD', 'CONFORMIDAD', 'Conforme: se ejecutó la protección indicada.', hace_dias=11)

    b2 = _crear_asiento(obra2, f2[0], res, 'Consulta', 'Consulta sobre el curado de concreto en zapatas del Módulo 1',
                        'Se consulta el método de curado aprobado para zapatas vaciadas con temperatura mayor a 30 °C.',
                        hace_dias=6)
    _observar(b2, sup, 'La consulta no adjunta el diseño de mezcla aprobado; sustente con la ficha técnica.', hace_dias=5)

    b3 = _crear_asiento(obra2, f2[0], res, 'Notificación', 'Subsanación a la consulta N.º 2: diseño de mezcla y método de curado',
                        'Se adjunta el diseño de mezcla f\'c=210 kg/cm² y el procedimiento de curado con arpillera '
                        'húmeda durante 7 días.', hace_dias=3, referencia=b2)

    b4 = _crear_asiento(obra2, f2[1], res, 'Solicitud de modificación', 'Solicitud de cambio de luminarias en Consulta Externa',
                        'Se solicita reemplazar las luminarias especificadas por equivalentes LED de mayor eficiencia.',
                        hace_dias=1)

    # 5. Incidencias (2 tipos distintos; una con foto) -----------------------------
    ahora = utcnow().replace(microsecond=0)
    inc1 = IncidenciaObra(
        uuid_operacion=str(uuid.uuid4()), id_asiento=a2.id, tipo_incidencia='Interferencia de terceros',
        descripcion='Red matriz de EPSEL sin catastro actualizado paraliza la excavación en la progresiva 0+120.',
        impacto_contractual='Riesgo de ampliación de plazo de 3 días calendario', estado='EN_ATENCION',
        fecha_registro=ahora - timedelta(days=14), id_usuario=res.id)
    inc2 = IncidenciaObra(
        uuid_operacion=str(uuid.uuid4()), id_asiento=b2.id, tipo_incidencia='Vicio oculto',
        descripcion='Afloramiento de napa freática superficial en la excavación de la cisterna principal.',
        impacto_contractual='Requiere bombeo permanente y aditivo impermeabilizante', estado='ABIERTA',
        fecha_registro=ahora - timedelta(days=5), id_usuario=res.id)
    db.session.add_all([inc1, inc2])
    db.session.flush()

    carpeta = current_app.config['UPLOAD_FOLDER']
    os.makedirs(carpeta, exist_ok=True)
    contenido = _png_gris()
    nombre_foto = 'seed_evidencia_tuberia_sector_a.png'
    with open(os.path.join(carpeta, nombre_foto), 'wb') as fh:
        fh.write(contenido)
    db.session.add(Evidencia(
        id_asiento=a2.id, id_incidencia=inc1.id, ruta_archivo=nombre_foto,
        hash_sha256=hashlib.sha256(contenido).hexdigest(), tipo_mime='image/png',
        tamano_bytes=len(contenido), fecha=ahora - timedelta(days=14)))

    # 6. Historial de responsables: la obra 2 la llevaron residente@ / supervisor@ hasta ayer --------
    inicio = ahora - timedelta(days=21)
    relevo = ahora - timedelta(hours=12)
    db.session.add_all([
        AsignacionObra(id_obra=obra1.id, id_usuario=admin.id, rol='Administrador', fecha_inicio=inicio),
        AsignacionObra(id_obra=obra1.id, id_usuario=res.id, rol='Residente', fecha_inicio=inicio),
        AsignacionObra(id_obra=obra1.id, id_usuario=sup.id, rol='Supervisor', fecha_inicio=inicio),
        AsignacionObra(id_obra=obra2.id, id_usuario=admin.id, rol='Administrador', fecha_inicio=inicio),
        AsignacionObra(id_obra=obra2.id, id_usuario=res.id, rol='Residente', fecha_inicio=inicio, fecha_fin=relevo),
        AsignacionObra(id_obra=obra2.id, id_usuario=sup.id, rol='Supervisor', fecha_inicio=inicio, fecha_fin=relevo),
        AsignacionObra(id_obra=obra2.id, id_usuario=res2.id, rol='Residente', fecha_inicio=relevo),
        AsignacionObra(id_obra=obra2.id, id_usuario=sup2.id, rol='Supervisor', fecha_inicio=relevo),
    ])

    # 7. Auditoría de notificaciones (3 eventos FCM distintos) -------------------
    db.session.add_all([
        NotificacionLog(id_usuario=sup.id, id_asiento=a2.id, tipo='NUEVA_CONSULTA',
                        mensaje=f'Nueva Consulta N.º {a2.numero_correlativo} en {obra1.codigo_contrato}.',
                        fcm_result='SENT_DEMO_OK', fecha=a2.fecha_registro),
        NotificacionLog(id_usuario=sup.id, id_asiento=a2.id, tipo='PLAZO_VENCIDO',
                        mensaje=f'El plazo de absolución de la Consulta N.º {a2.numero_correlativo} está vencido.',
                        fcm_result='SENT_DEMO_OK', fecha=a2.fecha_limite_absolucion),
        NotificacionLog(id_usuario=res.id, id_asiento=b2.id, tipo='ASIENTO_OBSERVADO',
                        mensaje=f'Tu asiento N.º {b2.numero_correlativo} fue OBSERVADO.',
                        fcm_result='SENT_DEMO_OK', fecha=ahora - timedelta(days=5)),
    ])

    db.session.commit()
    return True
