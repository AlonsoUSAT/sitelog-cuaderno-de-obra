from flask import Blueprint, request
from flask_jwt_extended import jwt_required, get_jwt_identity
from services.auth_service import AuthService
from utils.response import desde_servicio, error_response, success_response

auth_bp = Blueprint('auth', __name__, url_prefix='/auth')


@auth_bp.route('/login', methods=['POST'])
def login():
    """POST /auth/login: valida credenciales. data = {token, usuario}."""
    data = request.get_json(silent=True) or {}
    return desde_servicio(AuthService.login(data.get('correo', ''), data.get('password', '')))


@auth_bp.route('/fcm-token', methods=['POST'])
@jwt_required()
def registrar_fcm_token():
    """POST /auth/fcm-token: registra o actualiza el token FCM del dispositivo."""
    user_id = int(get_jwt_identity())
    data = request.get_json(silent=True) or {}
    fcm_token = str(data.get('fcm_token') or '').strip()
    if not fcm_token:
        return error_response('fcm_token es obligatorio', 422)
    success, message, status_code = AuthService.actualizar_fcm_token(user_id, fcm_token)
    return success_response(None, message, status_code) if success else error_response(message, status_code)


@auth_bp.route('/fcm-token', methods=['DELETE'])
@jwt_required()
def desasociar_fcm_token():
    """DELETE /auth/fcm-token: desasocia el token FCM del dispositivo (cierre de sesión)."""
    user_id = int(get_jwt_identity())
    success, message, status_code = AuthService.actualizar_fcm_token(user_id, None)
    if not success:
        return error_response(message, status_code)
    return success_response(None, 'Token FCM desasociado correctamente', status_code)
