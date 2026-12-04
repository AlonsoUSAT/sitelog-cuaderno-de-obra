import hashlib
import logging
import os
import uuid as uuidlib
from datetime import datetime

from werkzeug.utils import secure_filename

from database import db
from models.evidencia import Evidencia
from models.incidencia import (
    IncidenciaObra, CATALOGO_TIPOS_INCIDENCIA, ESTADOS_INCIDENCIA, TRANSICIONES_INCIDENCIA
)
from models.obra import ERROR_OBRA_CONCLUIDA
from repositories.asiento_repository import AsientoRepository
from repositories.incidencia_repository import IncidenciaRepository
from services.asiento_service import puede_ver_obra, tiene_acceso_a_obra
from services import notificacion_service as notif
from services.notificacion_service import NotificacionService
from utils.tiempo import utcnow
from utils import validaciones

log = logging.getLogger(__name__)

MIMES_PERMITIDOS = {'image/jpeg': '.jpg', 'image/png': '.png', 'image/webp': '.webp'}
# Firmas ("magic bytes") para no fiarse solo del Content-Type que declara el cliente.
_FIRMAS = [(b'\xff\xd8\xff', 'image/jpeg'), (b'\x89PNG\r\n\x1a\n', 'image/png')]
TIPOS_CRITICOS = ['Vicio oculto']


def _detectar_mime(contenido: bytes):
    for firma, mime in _FIRMAS:
        if contenido.startswith(firma):
            return mime
    if contenido[:4] == b'RIFF' and contenido[8:12] == b'WEBP':
        return 'image/webp'
    return None


class IncidenciaService:
    """Lógica de negocio de incidencias técnicas y su evidencia fotográfica."""

    @staticmethod
    def listar(usuario, id_asiento: int = None, id_obra: int = None, estado: str = None):
        incidencias = IncidenciaRepository.get_all(usuario, id_asiento=id_asiento, id_obra=id_obra, estado=estado)
        return True, None, 200, [i.to_dict(include_evidencias=True) for i in incidencias]

    @staticmethod
    def obtener_detalle(incidencia_id: int, usuario):
        incidencia = IncidenciaRepository.get_by_id(incidencia_id)
        if not incidencia:
            return False, "Incidencia no encontrada", 404, None
        if not puede_ver_obra(usuario, incidencia.asiento.obra):
            return False, "No tienes autorización para ver esta incidencia", 403, None
        return True, None, 200, incidencia.to_dict(include_evidencias=True)

    @staticmethod
    def registrar_en_asiento(asiento_id: int, usuario, tipo_incidencia: str, descripcion: str,
                             impacto_contractual: str = None, uuid_operacion: str = None,
                             fotos=None, upload_folder: str = 'uploads'):
        """POST /asientos/<id>/incidencias  (Residente). No admitido si el asiento está CERRADO."""
        # Idempotencia por uuid_operacion (reintentos de WorkManager)
        uuid_operacion = str(uuid_operacion or '').strip() or None
        if uuid_operacion:
            previa = IncidenciaRepository.get_by_uuid(uuid_operacion)
            if previa:
                if previa.id_usuario != usuario.id:
                    return False, "El uuid_operacion ya fue utilizado por otro usuario", 409, None
                return True, "Operación ya registrada anteriormente; se devuelve la incidencia existente", 200, \
                    previa.to_dict(include_evidencias=True)

        asiento = AsientoRepository.get_by_id(asiento_id)
        if not asiento:
            return False, f"Asiento con ID {asiento_id} no encontrado", 404, None
        if not tiene_acceso_a_obra(usuario, asiento.obra):
            return False, "No estás asignado a la obra de este asiento", 403, None
        if asiento.estado not in ('REGISTRADO', 'OBSERVADO'):
            return False, ("No se pueden registrar incidencias sobre un asiento CERRADO: "
                           "solo en estado REGISTRADO u OBSERVADO"), 409, None

        tipo_str = str(tipo_incidencia or '').strip()
        desc_str = str(descripcion or '').strip()
        if not desc_str:
            return False, "La descripción de la incidencia es obligatoria", 422, None
        error = validaciones.longitud(desc_str, validaciones.DESCRIPCION_INCIDENCIA_MIN,
                                      validaciones.DESCRIPCION_INCIDENCIA_MAX, 'La descripción de la incidencia')
        if error:
            return False, error, 422, None
        if not tipo_str:
            return False, "El tipo de incidencia es obligatorio", 422, None
        tipo_normalizado = next((c for c in CATALOGO_TIPOS_INCIDENCIA if c.lower() == tipo_str.lower()), None)
        if not tipo_normalizado:
            return False, (f"Tipo '{tipo_str}' fuera del catálogo. Valores permitidos: "
                           f"{', '.join(CATALOGO_TIPOS_INCIDENCIA)}"), 422, None

        # Validar y leer las fotos ANTES de tocar la base de datos
        archivos = []
        for foto in (fotos or []):
            if not foto or not getattr(foto, 'filename', ''):
                continue
            contenido = foto.read()
            if not contenido:
                return False, f"El archivo '{foto.filename}' está vacío", 422, None
            mime = _detectar_mime(contenido)
            if mime not in MIMES_PERMITIDOS:
                return False, (f"El archivo '{foto.filename}' no es una imagen válida "
                               "(se aceptan JPEG, PNG y WebP)"), 422, None
            archivos.append((foto.filename, contenido, mime))

        guardados = []
        try:
            ahora = utcnow().replace(microsecond=0)
            incidencia = IncidenciaObra(
                uuid_operacion=uuid_operacion,
                id_asiento=asiento.id,
                tipo_incidencia=tipo_normalizado,
                descripcion=desc_str,
                impacto_contractual=str(impacto_contractual or '').strip() or 'Por evaluar',
                estado='ABIERTA',
                fecha_registro=ahora,
                id_usuario=usuario.id
            )
            db.session.add(incidencia)
            db.session.flush()

            os.makedirs(upload_folder, exist_ok=True)
            for nombre_original, contenido, mime in archivos:
                base = secure_filename(os.path.splitext(nombre_original)[0]) or 'foto'
                nombre = f"inc{incidencia.id}_{uuidlib.uuid4().hex[:8]}_{base}{MIMES_PERMITIDOS[mime]}"
                ruta = os.path.join(upload_folder, nombre)
                with open(ruta, 'wb') as fh:
                    fh.write(contenido)
                guardados.append(ruta)
                db.session.add(Evidencia(
                    id_asiento=asiento.id,
                    id_incidencia=incidencia.id,
                    ruta_archivo=nombre,
                    hash_sha256=hashlib.sha256(contenido).hexdigest(),   # huella calculada por el servidor
                    tipo_mime=mime,
                    tamano_bytes=len(contenido),
                    fecha=ahora
                ))
            db.session.commit()
        except Exception:  # noqa: BLE001
            db.session.rollback()
            for ruta in guardados:
                try:
                    os.remove(ruta)
                except OSError:
                    pass
            log.exception('Error al registrar incidencia')
            return False, "Error interno al registrar la incidencia", 500, None

        if incidencia.tipo_incidencia in TIPOS_CRITICOS and asiento.obra.supervisor:
            NotificacionService.notificar(
                asiento.obra.supervisor, notif.EVENTO_INCIDENCIA_CRITICA,
                f"Incidencia crítica ({incidencia.tipo_incidencia}) en {asiento.obra.codigo_contrato}, "
                f"asiento N.º {asiento.numero_correlativo}.",
                asiento.id
            )
        return True, "Incidencia registrada con estado ABIERTA", 201, incidencia.to_dict(include_evidencias=True)

    @staticmethod
    def cambiar_estado(incidencia_id: int, usuario, nuevo_estado: str, impacto_contractual: str = None):
        """PUT /incidencias/<id>/estado  (Supervisor): ABIERTA → EN_ATENCION → RESUELTA.

        Opcionalmente el Supervisor registra el impacto contractual evaluado (p. ej., al resolverla). Se
        guarda en impacto_evaluado: lo que reportó el Residente no se modifica (trigger de inmutabilidad).
        """
        incidencia = IncidenciaRepository.get_by_id(incidencia_id)
        if not incidencia:
            return False, "Incidencia no encontrada", 404, None
        if not tiene_acceso_a_obra(usuario, incidencia.asiento.obra):
            return False, "No estás asignado a la obra de esta incidencia", 403, None
        if incidencia.asiento.obra.concluida:
            return (False,) + ERROR_OBRA_CONCLUIDA

        destino = str(nuevo_estado or '').strip().upper()
        if destino not in ESTADOS_INCIDENCIA:
            return False, f"Estado inválido. Valores permitidos: {', '.join(ESTADOS_INCIDENCIA)}", 422, None
        if destino not in TRANSICIONES_INCIDENCIA[incidencia.estado]:
            return False, f"Transición no permitida: {incidencia.estado} → {destino}", 409, None

        impacto = str(impacto_contractual or '').strip()
        if len(impacto) > 255:
            return False, "El impacto contractual admite como máximo 255 caracteres", 422, None

        try:
            incidencia.estado = destino
            if impacto:
                incidencia.impacto_evaluado = impacto
            db.session.commit()
        except Exception:  # noqa: BLE001
            db.session.rollback()
            log.exception('Error al cambiar estado de incidencia')
            return False, "Error interno al actualizar la incidencia", 500, None
        return True, f"Incidencia actualizada a {destino}", 200, incidencia.to_dict(include_evidencias=True)

    @staticmethod
    def obtener_archivo(evidencia_id: int, usuario, upload_folder: str):
        evidencia = IncidenciaRepository.get_evidencia(evidencia_id)
        if not evidencia:
            return False, "Evidencia no encontrada", 404, None
        if not puede_ver_obra(usuario, evidencia.asiento.obra):
            return False, "No tienes autorización para ver esta evidencia", 403, None
        ruta = os.path.join(upload_folder, os.path.basename(evidencia.ruta_archivo))
        if not os.path.isfile(ruta):
            return False, "El archivo de la evidencia no se encuentra en el servidor", 404, None
        return True, None, 200, (ruta, evidencia.tipo_mime)
