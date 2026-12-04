from flask import Blueprint
from flask_jwt_extended import jwt_required
from utils.decorators import role_required, get_current_user
from utils.response import desde_servicio
from services.supervision_service import SupervisionService

supervision_bp = Blueprint('supervision', __name__, url_prefix='/supervision')


@supervision_bp.route('/kpis-contractuales', methods=['GET'])
@jwt_required()
@role_required(['Supervisor', 'Administrador'])
def kpis_contractuales():
    """GET /supervision/kpis-contractuales: KPIs consolidados. data = objeto con los indicadores."""
    return desde_servicio(SupervisionService.obtener_kpis(get_current_user()), 'KPIs obtenidos correctamente')
