import json
import logging
from datetime import datetime, timedelta, timezone

from sqlalchemy.exc import IntegrityError

from database import db
from flask import current_app
from models.asiento import (
    AsientoCuaderno, TIPOS_VALIDOS, TIPOS_POR_ROL, TIPOS_CON_PLAZO, TIPOS_OBSERVABLES,
    TIPO_NOTIFICACION, TIPO_INSTRUCCION, TIPO_CIERRE_ABSOLUCION, TIPO_CIERRE_CONFORMIDAD
)
from models.respuesta import (
    TIPO_RESPUESTA_ABSOLUCION, TIPO_RESPUESTA_OBSERVACION, TIPO_RESPUESTA_CONFORMIDAD
)
from repositories.asiento_repository import AsientoRepository
from models.obra import ERROR_OBRA_CONCLUIDA
from repositories.obra_repository import ObraRepository
from services.sello_service import (
    SelloService, SelloError, RESULTADO_NO_ENCONTRADO, RESULTADO_VALIDO
)
from services import notificacion_service as notif
from services.notificacion_service import NotificacionService
from utils.geo import validar_geocerca
from utils.tiempo import utcnow
from utils import validaciones

log = logging.getLogger(__name__)

# Respuesta uniforme de los servicios: (success, message, status_code, data)


def tiene_acceso_a_obra(usuario, obra) -> bool:
    """
    Responsable VIGENTE de la obra (puede registrar y responder asientos). El Administrador tiene
    acceso a todas; Residente y Supervisor solo a la obra que tienen asignada hoy.
    """
    if not usuario or not obra:
        return False
    if usuario.rol == 'Administrador':
        return True
    if usuario.rol == 'Residente':
        return obra.id_residente == usuario.id
    if usuario.rol == 'Supervisor':
        return obra.id_supervisor == usuario.id
    return False


def puede_ver_obra(usuario, obra) -> bool:
    """
    Lectura: además de la obra vigente, Residente y Supervisor ven (sin poder modificar) las obras
    en las que estuvieron asignados antes.
    """
    if tiene_acceso_a_obra(usuario, obra):
        return True
    if not usuario or not obra or usuario.rol not in ('Residente', 'Supervisor'):
        return False
    from repositories.asignacion_repository import AsignacionRepository
    return obra.id in AsignacionRepository.ids_obras_anteriores(usuario.id)


def _parse_fecha(valor):
    """Acepta ISO 8601 (con 'Z' u offset) o epoch (s/ms). Devuelve datetime UTC naive o None."""
    if valor is None or valor == '':
        return None
    if isinstance(valor, (int, float)):
        segundos = valor / 1000.0 if valor > 1e11 else float(valor)
        return datetime.fromtimestamp(segundos, tz=timezone.utc).replace(tzinfo=None, microsecond=0)
    texto = str(valor).strip().replace('Z', '+00:00')
    dt = datetime.fromisoformat(texto)
    if dt.tzinfo is not None:
        dt = dt.astimezone(timezone.utc).replace(tzinfo=None)
    return dt.replace(microsecond=0)


def _como_bool(valor) -> bool:
    if isinstance(valor, str):
        return valor.strip().lower() in ('1', 'true', 'si', 'sí', 'yes')
    return bool(valor)


class AsientoService:
    """Lógica de negocio: máquina de estados, correlativo transaccional, geocerca y sello."""

    # ------------------------------------------------------------------
    # POST /asientos   (BORRADOR -> REGISTRADO)
    # ------------------------------------------------------------------
    @staticmethod
    def registrar_asiento(usuario, data: dict):
        uuid_operacion = str(data.get('uuid_operacion') or '').strip()
        if not uuid_operacion or len(uuid_operacion) > 64:
            return False, "uuid_operacion es obligatorio (UUID v4 generado en el dispositivo, máx. 64 caracteres)", 422, None

        # 1. Idempotencia: si la operación ya fue registrada se devuelve el asiento existente (200).
        previo = AsientoRepository.get_by_uuid(uuid_operacion)
        if previo:
            return AsientoService._respuesta_reintento(previo, usuario)

        # 2. Rol y tipo de asiento
        tipos_permitidos = TIPOS_POR_ROL.get(usuario.rol)
        if not tipos_permitidos:
            return False, f"El rol {usuario.rol} no puede redactar asientos", 403, None

        tipo = str(data.get('tipo') or '').strip()
        titulo = str(data.get('titulo') or '').strip()
        descripcion = str(data.get('descripcion') or '').strip()
        id_obra = data.get('id_obra')
        id_frente = data.get('id_frente')
        lat = data.get('lat_registro')
        lon = data.get('lon_registro')
        precision = data.get('precision_m')

        faltantes = [
            nombre for nombre, valor in (
                ('id_obra', id_obra), ('id_frente', id_frente), ('tipo', tipo), ('titulo', titulo),
                ('descripcion', descripcion), ('lat_registro', lat), ('lon_registro', lon),
                ('precision_m', precision)
            ) if valor is None or valor == ''
        ]
        if faltantes:
            return False, f"Faltan campos obligatorios: {', '.join(faltantes)}", 422, None

        if tipo not in TIPOS_VALIDOS:
            return False, f"Tipo inválido. Valores permitidos: {', '.join(TIPOS_VALIDOS)}", 422, None
        if tipo not in tipos_permitidos:
            return False, (f"El rol {usuario.rol} solo puede redactar asientos de tipo: "
                           f"{', '.join(tipos_permitidos)}"), 403, None
        error = (validaciones.longitud(titulo, validaciones.TITULO_MIN, validaciones.TITULO_MAX, 'El título')
                 or validaciones.longitud(descripcion, validaciones.DESCRIPCION_ASIENTO_MIN,
                                          validaciones.DESCRIPCION_ASIENTO_MAX, 'La descripción'))
        if error:
            return False, error, 422, None

        try:
            id_obra = int(id_obra)
            id_frente = int(id_frente)
            lat = float(lat)
            lon = float(lon)
            precision = float(precision)
        except (TypeError, ValueError):
            return False, "id_obra, id_frente, lat_registro, lon_registro y precision_m deben ser numéricos", 422, None

        if not (-90 <= lat <= 90 and -180 <= lon <= 180):
            return False, "Coordenadas fuera de rango válido", 422, None
        if precision < 0:
            return False, "precision_m no puede ser negativa", 422, None

        try:
            ahora = utcnow().replace(microsecond=0)
            fecha_captura = _parse_fecha(data.get('fecha_captura')) or ahora
            timestamp_ubicacion = _parse_fecha(data.get('timestamp_ubicacion'))
        except (TypeError, ValueError):
            return False, "fecha_captura/timestamp_ubicacion deben ser fechas ISO 8601 o epoch", 422, None

        # 3. Obra y asignación del autor
        obra = ObraRepository.get_by_id(id_obra)
        if not obra:
            return False, "Obra no encontrada", 404, None
        if not tiene_acceso_a_obra(usuario, obra):
            return False, "No estás asignado a esta obra", 403, None
        if obra.concluida:
            return (False,) + ERROR_OBRA_CONCLUIDA

        # 4. Frente y geocerca (d + a <= r)
        frente = AsientoRepository.get_frente(id_frente)
        if not frente or frente.id_obra != obra.id or not frente.activo:
            return False, "El frente indicado no existe, está inactivo o no pertenece a esta obra", 422, None

        ok, codigo, mensaje = validar_geocerca(
            lat, lon, precision, frente,
            es_mock=_como_bool(data.get('es_mock', False)),
            fecha_captura=fecha_captura,
            timestamp_ubicacion=timestamp_ubicacion,
            edad_max_s=current_app.config.get('GEOCERCA_EDAD_MAX_SEGUNDOS', 60)
        )
        if not ok:
            return False, mensaje, 422, {'codigo': codigo}

        # 5. Asiento de referencia (subsanación / corrección)
        id_referencia = data.get('id_asiento_referencia')
        referencia = None
        if id_referencia not in (None, ''):
            try:
                referencia = AsientoRepository.get_by_id(int(id_referencia))
            except (TypeError, ValueError):
                return False, "id_asiento_referencia debe ser numérico", 422, None
            if not referencia or referencia.id_obra != obra.id:
                return False, "El asiento de referencia no existe o no pertenece a esta obra", 422, None

        try:
            # 6. Transacción: bloqueo de la fila de la obra, correlativo, inserción e historial
            obra = AsientoRepository.get_obra_con_bloqueo(obra.id)
            siguiente = obra.ultimo_correlativo + 1

            fecha_limite = None
            if tipo in TIPOS_CON_PLAZO:
                fecha_limite = ahora + timedelta(days=obra.plazo_absolucion_dias)

            nuevo = AsientoCuaderno(
                uuid_operacion=uuid_operacion,
                id_obra=obra.id,
                id_frente=frente.id,
                numero_correlativo=siguiente,
                tipo=tipo,
                titulo=titulo,
                descripcion=descripcion,
                id_asiento_referencia=referencia.id if referencia else None,
                lat_registro=lat,
                lon_registro=lon,
                precision_m=precision,
                fecha_captura=fecha_captura,
                fecha_registro=ahora,
                fecha_limite_absolucion=fecha_limite,
                estado='REGISTRADO',
                id_usuario=usuario.id
            )
            db.session.add(nuevo)
            db.session.flush()
            obra.ultimo_correlativo = siguiente
            AsientoRepository.agregar_historial(
                nuevo.id, None, 'REGISTRADO',
                f'Registro oficial del asiento N.º {siguiente} (BORRADOR → REGISTRADO)', usuario.id
            )
            db.session.commit()
        except IntegrityError:
            db.session.rollback()
            # Envío concurrente del mismo uuid: devolver el que ganó la carrera.
            previo = AsientoRepository.get_by_uuid(uuid_operacion)
            if previo:
                return AsientoService._respuesta_reintento(previo, usuario)
            return False, "Conflicto al registrar el asiento (restricción de unicidad). Intente nuevamente.", 409, None
        except Exception:  # noqa: BLE001
            db.session.rollback()
            log.exception('Error al registrar asiento')
            return False, "Error interno al registrar el asiento", 500, None

        AsientoService._notificar_registro(nuevo, obra)
        return True, f"Asiento N.º {nuevo.numero_correlativo} registrado en estado REGISTRADO", 201, \
            nuevo.to_dict(include_details=True)

    @staticmethod
    def _respuesta_reintento(previo, usuario):
        if previo.id_usuario != usuario.id:
            return False, "El uuid_operacion ya fue utilizado por otro usuario", 409, None
        return True, "Operación ya registrada anteriormente; se devuelve el asiento existente", 200, \
            previo.to_dict(include_details=True)

    @staticmethod
    def _notificar_registro(asiento, obra):
        if asiento.tipo in TIPOS_CON_PLAZO:
            NotificacionService.notificar(
                obra.supervisor, notif.EVENTO_NUEVA_CONSULTA,
                f"Nueva {asiento.tipo} N.º {asiento.numero_correlativo} en {obra.codigo_contrato}. "
                f"Plazo de absolución: {asiento.fecha_limite_absolucion:%d/%m/%Y}.",
                asiento.id
            )
        elif asiento.tipo == TIPO_INSTRUCCION:
            NotificacionService.notificar(
                obra.residente, notif.EVENTO_NUEVA_INSTRUCCION,
                f"Nueva Instrucción N.º {asiento.numero_correlativo} del Supervisor en {obra.codigo_contrato}.",
                asiento.id
            )

    # ------------------------------------------------------------------
    # GET /asientos/<id>
    # ------------------------------------------------------------------
    @staticmethod
    def obtener_detalle(asiento_id: int, usuario):
        asiento = AsientoRepository.get_by_id(asiento_id)
        if not asiento:
            return False, "Asiento no encontrado", 404, None
        if not puede_ver_obra(usuario, asiento.obra):
            return False, "No tienes autorización para ver este asiento", 403, None
        return True, None, 200, asiento.to_dict(include_details=True)

    # ------------------------------------------------------------------
    # Transiciones: REGISTRADO -> OBSERVADO | CERRADO ; OBSERVADO -> CERRADO
    # ------------------------------------------------------------------
    @staticmethod
    def _cargar_para_transicion(asiento_id, usuario, roles_permitidos):
        """Carga y bloquea el asiento y valida rol y asignación. Devuelve (asiento, error)."""
        asiento = AsientoRepository.get_by_id_with_lock(asiento_id)
        if not asiento:
            db.session.rollback()
            return None, (False, "Asiento no encontrado", 404, None)
        if usuario.rol not in roles_permitidos:
            db.session.rollback()
            return None, (False, f"Acceso denegado: el rol {usuario.rol} no puede realizar esta transición", 403, None)
        if not tiene_acceso_a_obra(usuario, asiento.obra):
            db.session.rollback()
            return None, (False, "No estás asignado a la obra de este asiento", 403, None)
        return asiento, None

    @staticmethod
    def observar(asiento_id: int, usuario, comentario: str):
        """POST /asientos/<id>/observar  (REGISTRADO -> OBSERVADO)."""
        asiento, error = AsientoService._cargar_para_transicion(asiento_id, usuario, ['Supervisor'])
        if error:
            return error

        if asiento.estado != 'REGISTRADO':
            db.session.rollback()
            return False, f"Transición no permitida: un asiento {asiento.estado} no puede pasar a OBSERVADO", 409, None
        if asiento.tipo not in TIPOS_OBSERVABLES:
            db.session.rollback()
            return False, f"Transición no permitida: un asiento de tipo '{asiento.tipo}' no puede ser observado", 409, None

        comentario = str(comentario or '').strip()
        if not comentario:
            db.session.rollback()
            return False, "El comentario de la observación es obligatorio", 422, None
        error = validaciones.longitud(comentario, validaciones.COMENTARIO_MIN, validaciones.COMENTARIO_MAX,
                                      'El comentario de la observación')
        if error:
            db.session.rollback()
            return False, error, 422, None

        try:
            AsientoRepository.agregar_respuesta(asiento.id, usuario.id, TIPO_RESPUESTA_OBSERVACION, comentario)
            asiento.estado = 'OBSERVADO'
            AsientoRepository.agregar_historial(asiento.id, 'REGISTRADO', 'OBSERVADO', comentario, usuario.id)
            db.session.commit()
        except Exception:  # noqa: BLE001
            db.session.rollback()
            log.exception('Error al observar asiento')
            return False, "Error interno al observar el asiento", 500, None

        NotificacionService.notificar(
            asiento.usuario, notif.EVENTO_ASIENTO_OBSERVADO,
            f"Tu asiento N.º {asiento.numero_correlativo} de {asiento.obra.codigo_contrato} fue OBSERVADO: {comentario[:120]}",
            asiento.id
        )
        return True, "Asiento observado (REGISTRADO → OBSERVADO)", 200, asiento.to_dict(include_details=True)

    @staticmethod
    def absolver(asiento_id: int, usuario, descripcion: str):
        """POST /asientos/<id>/absolver  (REGISTRADO | OBSERVADO -> CERRADO con ABSOLUCION)."""
        asiento, error = AsientoService._cargar_para_transicion(asiento_id, usuario, ['Supervisor'])
        if error:
            return error

        if asiento.estado == 'CERRADO':
            db.session.rollback()
            return False, "El asiento ya está CERRADO e inmutable; no admite más transiciones", 409, None

        if asiento.estado == 'REGISTRADO' and asiento.tipo not in TIPOS_CON_PLAZO:
            db.session.rollback()
            return False, (f"Transición no permitida: un asiento '{asiento.tipo}' REGISTRADO se cierra con "
                           "conformidad, no con absolución"), 409, None

        descripcion = str(descripcion or '').strip()
        if not descripcion:
            db.session.rollback()
            return False, "La respuesta formal (descripcion) es obligatoria", 422, None
        error = validaciones.longitud(descripcion, validaciones.COMENTARIO_MIN, validaciones.COMENTARIO_MAX,
                                      'La respuesta formal')
        if error:
            db.session.rollback()
            return False, error, 422, None

        if asiento.estado == 'OBSERVADO':
            subsanaciones = [
                s for s in AsientoRepository.get_subsanaciones(asiento.id)
                if s.estado in ('REGISTRADO', 'CERRADO')
            ]
            if not subsanaciones:
                db.session.rollback()
                return False, ("Aún no se puede absolver: el Residente todavía no registra la subsanación de "
                               "esta observación."), 409, {'codigo': 'SIN_SUBSANACION'}

        return AsientoService._cerrar(asiento, usuario, TIPO_RESPUESTA_ABSOLUCION, TIPO_CIERRE_ABSOLUCION, descripcion)

    @staticmethod
    def conformidad(asiento_id: int, usuario, comentario: str = None):
        """POST /asientos/<id>/conformidad  (REGISTRADO -> CERRADO con CONFORMIDAD)."""
        asiento, error = AsientoService._cargar_para_transicion(asiento_id, usuario, ['Supervisor', 'Residente'])
        if error:
            return error

        # La contraparte: Supervisor da conformidad a una Notificación; Residente a una Instrucción.
        contraparte = {TIPO_NOTIFICACION: 'Supervisor', TIPO_INSTRUCCION: 'Residente'}.get(asiento.tipo)
        if contraparte is None:
            db.session.rollback()
            return False, (f"Transición no permitida: la conformidad solo aplica a Notificaciones e "
                           f"Instrucciones, no a '{asiento.tipo}'"), 409, None
        if usuario.rol != contraparte:
            db.session.rollback()
            return False, f"Solo el {contraparte} puede dar conformidad a una {asiento.tipo}", 403, None
        if asiento.estado != 'REGISTRADO':
            db.session.rollback()
            return False, f"Transición no permitida: un asiento {asiento.estado} no admite conformidad", 409, None

        if len(str(comentario or '').strip()) > validaciones.COMENTARIO_MAX:
            db.session.rollback()
            return False, f"El comentario admite como máximo {validaciones.COMENTARIO_MAX} caracteres", 422, None
        texto = str(comentario or '').strip() or 'Toma de conocimiento y conformidad.'
        return AsientoService._cerrar(asiento, usuario, TIPO_RESPUESTA_CONFORMIDAD, TIPO_CIERRE_CONFORMIDAD, texto)

    @staticmethod
    def _cerrar(asiento, usuario, tipo_respuesta, tipo_cierre, texto):
        """Cierra el asiento y lo sella (hash + HMAC + token) en la MISMA transacción."""
        estado_previo = asiento.estado
        try:
            AsientoRepository.agregar_respuesta(asiento.id, usuario.id, tipo_respuesta, texto)
            with db.session.no_autoflush:
                SelloService.sellar(asiento, tipo_cierre)
                asiento.estado = 'CERRADO'
            AsientoRepository.agregar_historial(
                asiento.id, estado_previo, 'CERRADO',
                f'{tipo_cierre}: {texto}', usuario.id
            )
            db.session.commit()
        except SelloError as exc:
            db.session.rollback()
            return False, str(exc), 500, None
        except Exception:  # noqa: BLE001
            db.session.rollback()
            log.exception('Error al cerrar asiento')
            return False, "Error interno al cerrar el asiento", 500, None

        obra = asiento.obra
        for destinatario in {u.id: u for u in (asiento.usuario, obra.residente, obra.supervisor) if u}.values():
            if destinatario.id == usuario.id:
                continue
            NotificacionService.notificar(
                destinatario, notif.EVENTO_ASIENTO_CERRADO,
                f"El asiento N.º {asiento.numero_correlativo} de {obra.codigo_contrato} fue CERRADO ({tipo_cierre}).",
                asiento.id
            )
        return True, f"Asiento cerrado con {tipo_cierre} y sellado ({estado_previo} → CERRADO)", 200, \
            asiento.to_dict(include_details=True)

    # ------------------------------------------------------------------
    # GET /verificar/<token>   (público)
    # ------------------------------------------------------------------
    @staticmethod
    def verificar_token(token: str):
        asiento = AsientoRepository.get_by_token(token)
        if not asiento or asiento.estado != 'CERRADO':
            return False, "Token de verificación no reconocido", 404, {'codigo': RESULTADO_NO_ENCONTRADO}

        try:
            veredicto = SelloService.verificar(asiento)
        except SelloError as exc:
            return False, str(exc), 500, None

        try:
            version_sellada = json.loads(asiento.documento_sellado) if asiento.documento_sellado else None
        except ValueError:
            version_sellada = None

        veredicto.update({
            'token': asiento.token_verificacion,
            'numero_correlativo': asiento.numero_correlativo,
            'obra_codigo': asiento.obra.codigo_contrato,
            'tipo': asiento.tipo,
            'tipo_cierre': asiento.tipo_cierre,
            'fecha_formalizacion': asiento.fecha_formalizacion.isoformat() if asiento.fecha_formalizacion else None,
            'version_sellada': version_sellada,
            'verificado_en': utcnow().replace(microsecond=0).isoformat() + 'Z',
        })
        mensaje = ('Documento íntegro: coincide con el sello emitido al cerrarse.'
                   if veredicto['resultado'] == RESULTADO_VALIDO else
                   'ALERTA: el contenido registrado en la base de datos fue modificado después del cierre.')
        return True, mensaje, 200, veredicto

    # ------------------------------------------------------------------
    # GET /asientos/<id>/historial
    # ------------------------------------------------------------------
    @staticmethod
    def obtener_historial(asiento_id: int, usuario):
        asiento = AsientoRepository.get_by_id(asiento_id)
        if not asiento:
            return False, "Asiento no encontrado", 404, None
        if not puede_ver_obra(usuario, asiento.obra):
            return False, "No tienes autorización para ver este asiento", 403, None
        return True, None, 200, [h.to_dict() for h in AsientoRepository.get_historial(asiento_id)]
