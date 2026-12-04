"""
Notificaciones push con Firebase Cloud Messaging (módulo 8).

- Si `FIREBASE_CREDENTIALS` apunta al JSON de la cuenta de servicio y `firebase-admin` está
  instalado (requirements-fcm.txt), el mensaje se envía realmente por FCM.
- En caso contrario el evento igualmente queda auditado en `notificaciones_log` con el
  resultado `SKIPPED_SIN_CREDENCIALES`, de modo que la API funciona sin Firebase en desarrollo.
Un fallo de envío NUNCA revierte ni bloquea la operación contractual que lo originó.
"""
import logging
from datetime import timedelta
from database import db
from firebase import fcm
from models.asiento import AsientoCuaderno
from models.notificacion import NotificacionLog
from utils.tiempo import utcnow

log = logging.getLogger(__name__)

EVENTO_NUEVA_CONSULTA = 'NUEVA_CONSULTA'
EVENTO_NUEVA_INSTRUCCION = 'NUEVA_INSTRUCCION'
EVENTO_ASIENTO_OBSERVADO = 'ASIENTO_OBSERVADO'
EVENTO_ASIENTO_CERRADO = 'ASIENTO_CERRADO'
EVENTO_PLAZO_POR_VENCER = 'PLAZO_POR_VENCER'
EVENTO_PLAZO_VENCIDO = 'PLAZO_VENCIDO'
EVENTO_INCIDENCIA_CRITICA = 'INCIDENCIA_CRITICA'

class NotificacionService:

    @staticmethod
    def notificar(usuario, tipo: str, mensaje: str, id_asiento: int = None):
        """Envía (si es posible) y audita una notificación para `usuario`. Nunca lanza excepciones."""
        if usuario is None:
            return None
        try:
            resultado = NotificacionService._enviar_fcm(usuario, tipo, mensaje, id_asiento)
            registro = NotificacionLog(
                id_usuario=usuario.id,
                id_asiento=id_asiento,
                tipo=tipo,
                mensaje=mensaje,
                fcm_result=resultado,
                fecha=utcnow().replace(microsecond=0)
            )
            db.session.add(registro)
            db.session.commit()
            return registro
        except Exception:  # noqa: BLE001
            db.session.rollback()
            log.exception('Error al registrar/enviar la notificación %s', tipo)
            return None

    @staticmethod
    def _enviar_fcm(usuario, tipo, mensaje, id_asiento) -> str:
        if not usuario.fcm_token:
            return 'SKIPPED_SIN_TOKEN'
        # Datos para el deep link (reto R4): la app abre el detalle del asiento.
        return fcm.enviar(usuario.fcm_token, 'SiteLog', mensaje, {'tipo': tipo, 'id_asiento': id_asiento or ''})


def enviar_avisos_de_plazo() -> int:
    """
    Módulo 8: avisa al Supervisor de las Consultas y Solicitudes de modificación cuyo plazo de absolución
    vence en menos de 48 h o ya venció. No repite el mismo aviso para el mismo asiento en el mismo día.
    Requiere contexto de aplicación. Devuelve cuántos avisos se enviaron.
    """
    ahora = utcnow()
    hoy = ahora.replace(hour=0, minute=0, second=0, microsecond=0)
    pendientes = AsientoCuaderno.query.filter(
        AsientoCuaderno.tipo.in_(['Consulta', 'Solicitud de modificación']),
        AsientoCuaderno.estado.in_(['REGISTRADO', 'OBSERVADO']),
        AsientoCuaderno.fecha_limite_absolucion.isnot(None)
    ).all()
    enviados = 0
    for a in pendientes:
        if a.fecha_limite_absolucion < ahora:
            tipo = EVENTO_PLAZO_VENCIDO
            msg = f"El plazo de absolución del asiento N.º {a.numero_correlativo} de {a.obra.codigo_contrato} está VENCIDO."
        elif a.fecha_limite_absolucion - ahora <= timedelta(hours=48):
            tipo = EVENTO_PLAZO_POR_VENCER
            msg = f"El plazo de absolución del asiento N.º {a.numero_correlativo} de {a.obra.codigo_contrato} vence pronto."
        else:
            continue
        ya_avisado = NotificacionLog.query.filter(
            NotificacionLog.id_asiento == a.id, NotificacionLog.tipo == tipo, NotificacionLog.fecha >= hoy
        ).first()
        if ya_avisado:
            continue
        NotificacionService.notificar(a.obra.supervisor, tipo, msg, a.id)
        enviados += 1
    return enviados
