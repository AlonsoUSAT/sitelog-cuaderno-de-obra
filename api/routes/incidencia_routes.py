from flask import Blueprint, request, current_app, send_file
from flask_jwt_extended import jwt_required
from utils.decorators import role_required, get_current_user
from utils.response import desde_servicio, error_response
from services.incidencia_service import IncidenciaService

incidencias_bp = Blueprint('incidencias', __name__, url_prefix='/incidencias')


@incidencias_bp.route('', methods=['GET'])
@jwt_required()
def listar_incidencias():
    """GET /incidencias: consulta por asiento (id_asiento), por obra (id_obra) y/o estado. data = lista."""
    def _entero(nombre):
        valor = request.args.get(nombre)
        return int(valor) if valor else None
    try:
        id_asiento, id_obra = _entero('id_asiento'), _entero('id_obra')
    except ValueError:
        return error_response('id_asiento e id_obra deben ser numéricos', 400)
    return desde_servicio(IncidenciaService.listar(
        get_current_user(), id_asiento=id_asiento, id_obra=id_obra, estado=request.args.get('estado')
    ), 'Incidencias obtenidas correctamente')


@incidencias_bp.route('/<int:id>', methods=['GET'])
@jwt_required()
def detalle_incidencia(id):
    """GET /incidencias/<id>: detalle con sus evidencias."""
    return desde_servicio(IncidenciaService.obtener_detalle(id, get_current_user()),
                          'Incidencia obtenida correctamente')


@incidencias_bp.route('/<int:id>/estado', methods=['PUT'])
@jwt_required()
@role_required(['Supervisor'])
def cambiar_estado_incidencia(id):
    """PUT /incidencias/<id>/estado (Supervisor): ABIERTA → EN_ATENCION → RESUELTA."""
    body = request.get_json(silent=True) or {}
    return desde_servicio(IncidenciaService.cambiar_estado(
        id, get_current_user(), body.get('estado') or body.get('nuevo_estado'), body.get('impacto_contractual')
    ))


@incidencias_bp.route('/evidencias/<int:id>/archivo', methods=['GET'])
@jwt_required()
def descargar_evidencia(id):
    """GET /incidencias/evidencias/<id>/archivo: descarga la foto (la respuesta es la imagen, no JSON)."""
    success, error_msg, status_code, data = IncidenciaService.obtener_archivo(
        id, get_current_user(), current_app.config['UPLOAD_FOLDER']
    )
    if not success:
        return error_response(error_msg, status_code)
    ruta, mime = data
    return send_file(ruta, mimetype=mime)
