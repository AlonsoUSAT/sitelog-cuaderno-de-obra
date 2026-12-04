from flask import Blueprint, Response, request
from flask_jwt_extended import jwt_required, get_jwt_identity
from utils.decorators import role_required, get_current_user
from utils.response import desde_servicio, error_response, success_response
from services.obra_service import ObraService
from services.reporte_service import ReporteService

obras_bp = Blueprint('obras', __name__, url_prefix='/obras')


@obras_bp.route('', methods=['GET'])
@jwt_required()
def listar_obras():
    """GET /obras: obras según rol. Filtros: estado, residente. data = lista de obras."""
    id_residente_str = request.args.get('residente') or request.args.get('id_residente')
    id_residente = None
    if id_residente_str:
        try:
            id_residente = int(id_residente_str)
        except ValueError:
            return error_response('El parámetro residente debe ser un ID numérico', 400)
    return desde_servicio(ObraService.listar_obras(
        user_id=int(get_jwt_identity()), estado=request.args.get('estado'), id_residente=id_residente
    ), 'Obras obtenidas correctamente')


@obras_bp.route('', methods=['POST'])
@jwt_required()
@role_required(['Administrador'])
def crear_obra():
    """POST /obras: el Administrador registra una obra con su Residente y Supervisor (opcionales)."""
    return desde_servicio(ObraService.crear_obra(request.get_json(silent=True), get_current_user()),
                          'Obra registrada correctamente')


@obras_bp.route('/<int:id>/frentes', methods=['POST'])
@jwt_required()
@role_required(['Administrador'])
def crear_frente(id):
    """POST /obras/<id>/frentes: el Administrador agrega un frente (centro + radio de la geocerca)."""
    return desde_servicio(ObraService.crear_frente(id, request.get_json(silent=True)),
                          'Frente registrado correctamente')


@obras_bp.route('/<int:id>', methods=['GET'])
@jwt_required()
def detalle_obra(id):
    """GET /obras/<id>: detalle de la obra con frentes y resumen de asientos por estado."""
    return desde_servicio(ObraService.obtener_detalle_obra(id, int(get_jwt_identity())),
                          'Obra obtenida correctamente')


@obras_bp.route('/<int:id>/asignacion', methods=['PUT'])
@jwt_required()
@role_required(['Administrador'])
def asignar_obra(id):
    """PUT /obras/<id>/asignacion: el Administrador asigna Residente y Supervisor."""
    data = request.get_json(silent=True) or {}
    return desde_servicio(ObraService.asignar(id, data.get('id_residente'), data.get('id_supervisor')),
                          'Asignación actualizada')


@obras_bp.route('/<int:id>/estado', methods=['PUT'])
@jwt_required()
@role_required(['Administrador'])
def cambiar_estado_obra(id):
    """PUT /obras/<id>/estado: {"estado": "Paralizada|En ejecución|Concluida", "comentario": "motivo"}."""
    return desde_servicio(ObraService.cambiar_estado(id, request.get_json(silent=True), get_current_user()),
                          'Estado de la obra actualizado')


@obras_bp.route('/<int:id>/frentes', methods=['GET'])
@jwt_required()
def listar_frentes(id):
    """GET /obras/<id>/frentes: frentes con latitud, longitud y radio (geocerca circular)."""
    return desde_servicio(ObraService.listar_frentes(id, int(get_jwt_identity())),
                          'Frentes obtenidos correctamente')


@obras_bp.route('/<int:id>/asientos', methods=['GET'])
@jwt_required()
def listar_asientos_obra(id):
    """GET /obras/<id>/asientos: lista cronológica. Filtros: tipo, estado, plazo_vencido, id_frente, fechas."""
    id_frente_str = request.args.get('id_frente')
    id_frente = None
    if id_frente_str:
        try:
            id_frente = int(id_frente_str)
        except ValueError:
            return error_response('id_frente debe ser un número entero', 400)

    plazo_str = request.args.get('plazo_vencido')
    plazo_vencido = None
    if plazo_str is not None:
        plazo_vencido = plazo_str.strip().lower() in ('1', 'true', 'si', 'sí')

    return desde_servicio(ObraService.listar_asientos_obra(
        obra_id=id, user_id=int(get_jwt_identity()),
        tipo=request.args.get('tipo'),
        estado=request.args.get('estado'),
        id_frente=id_frente,
        plazo_vencido=plazo_vencido,
        fecha_inicio_str=request.args.get('fecha_inicio'),
        fecha_fin_str=request.args.get('fecha_fin')
    ), 'Asientos obtenidos correctamente')


@obras_bp.route('/<int:id>/reporte', methods=['GET'])
@jwt_required()
@role_required(['Supervisor', 'Administrador'])
def reporte_obra(id):
    """GET /obras/<id>/reporte: reporte imprimible (HTML) de la obra: KPIs, frentes, asientos e incidencias."""
    ok, mensaje, codigo_http, html = ReporteService.generar(id, get_current_user())
    if not ok:
        return error_response(mensaje, codigo_http)
    return Response(html, status=200, mimetype='text/html')
