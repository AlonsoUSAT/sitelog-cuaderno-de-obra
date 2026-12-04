"""
Envío de notificaciones push con Firebase Cloud Messaging.

La credencial es el JSON de la cuenta de servicio, cuya ruta se indica en FIREBASE_CREDENTIALS (.env).
Ese archivo vive en api/secrets/ y NUNCA se versiona. Sin credencial o sin firebase-admin instalado
(requirements-fcm.txt) el envío se omite y la API sigue funcionando.
"""
import logging

from flask import current_app

log = logging.getLogger(__name__)

_firebase_app = None
_firebase_intentado = False


def obtener_app():
    """Inicializa Firebase Admin una sola vez; devuelve None si no hay credencial válida."""
    global _firebase_app, _firebase_intentado
    if _firebase_intentado:
        return _firebase_app
    _firebase_intentado = True
    ruta = current_app.config.get('FIREBASE_CREDENTIALS')
    if not ruta:
        return None
    try:
        import firebase_admin
        from firebase_admin import credentials
        _firebase_app = firebase_admin.initialize_app(credentials.Certificate(ruta))
    except Exception:  # noqa: BLE001 - un fallo de Firebase no debe tumbar la API
        log.exception('No se pudo inicializar Firebase Admin')
        _firebase_app = None
    return _firebase_app


def enviar(token: str, titulo: str, cuerpo: str, data: dict) -> str:
    """
    Envía un mensaje con notificación y datos (los datos alimentan el deep link de la app).
    Devuelve el resultado que se audita: SENT:<id>, SKIPPED_SIN_CREDENCIALES o ERROR:<tipo>.
    """
    app_fb = obtener_app()
    if app_fb is None:
        return 'SKIPPED_SIN_CREDENCIALES'
    try:
        from firebase_admin import messaging
        mensaje = messaging.Message(
            token=token,
            notification=messaging.Notification(title=titulo, body=cuerpo),
            data={k: str(v) for k, v in data.items()},
        )
        return 'SENT:' + messaging.send(mensaje, app=app_fb)
    except Exception as exc:  # noqa: BLE001
        log.warning('Fallo de envío FCM: %s', exc)
        return f'ERROR:{type(exc).__name__}'
