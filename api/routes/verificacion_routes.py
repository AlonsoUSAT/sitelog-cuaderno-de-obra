from flask import Blueprint
from services.asiento_service import AsientoService
from utils.ratelimit import limitar_por_ip
from utils.response import desde_servicio

verificacion_bp = Blueprint('verificacion', __name__)


@verificacion_bp.route('/verificar/<string:token>', methods=['GET'])
@limitar_por_ip('VERIFICAR_LIMITE_POR_MINUTO')
def verificar(token):
    """
    GET /verificar/<token>  (público, con límite de peticiones)
    Recalcula hash y sello HMAC desde los datos actuales de la BD.
    200: data.resultado = VÁLIDO o ALTERADO (con la versión sellada). 404: codigo = NO_ENCONTRADO.
    """
    return desde_servicio(AsientoService.verificar_token(token))
