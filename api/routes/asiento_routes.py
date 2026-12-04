from flask import Blueprint, request, current_app, Response
from flask_jwt_extended import jwt_required
from utils.decorators import role_required, get_current_user
from utils.response import desde_servicio, error_response
from services.asiento_service import AsientoService
from services.incidencia_service import IncidenciaService
from services.ficha_service import FichaService

asientos_bp = Blueprint('asientos', __name__, url_prefix='/asientos')


@asientos_bp.route('', methods=['POST'])
@jwt_required()
@role_required(['Residente', 'Supervisor'])
def registrar_asiento():
    """
    POST /asientos  (BORRADOR → REGISTRADO). data = asiento registrado.
    Idempotente por uuid_operacion: 201 si es nuevo, 200 si es un reintento.
    Valida rol/tipo, asignación, geocerca (d + a ≤ r) y asigna el correlativo en una transacción.
    """
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return error_response('El cuerpo debe ser un JSON válido', 400)
    return desde_servicio(AsientoService.registrar_asiento(get_current_user(), data))


@asientos_bp.route('/<int:id>', methods=['GET'])
@jwt_required()
def detalle_asiento(id):
    """GET /asientos/<id>: detalle con respuestas, incidencias, evidencias y asientos vinculados."""
    return desde_servicio(AsientoService.obtener_detalle(id, get_current_user()), 'Asiento obtenido correctamente')


@asientos_bp.route('/<int:id>/observar', methods=['POST'])
@jwt_required()
@role_required(['Supervisor'])
def observar_asiento(id):
    """POST /asientos/<id>/observar: REGISTRADO → OBSERVADO (comentario obligatorio)."""
    data = request.get_json(silent=True) or {}
    comentario = data.get('comentario') or data.get('descripcion')
    return desde_servicio(AsientoService.observar(id, get_current_user(), comentario))


@asientos_bp.route('/<int:id>/absolver', methods=['POST'])
@jwt_required()
@role_required(['Supervisor'])
def absolver_asiento(id):
    """POST /asientos/<id>/absolver: REGISTRADO u OBSERVADO → CERRADO (ABSOLUCION). Genera sello y token."""
    data = request.get_json(silent=True) or {}
    descripcion = data.get('descripcion') or data.get('comentario')
    return desde_servicio(AsientoService.absolver(id, get_current_user(), descripcion))


@asientos_bp.route('/<int:id>/conformidad', methods=['POST'])
@jwt_required()
@role_required(['Supervisor', 'Residente'])
def conformidad_asiento(id):
    """
    POST /asientos/<id>/conformidad: REGISTRADO → CERRADO (CONFORMIDAD).
    Notificación: la da el Supervisor. Instrucción: la da el Residente.
    """
    data = request.get_json(silent=True) or {}
    comentario = data.get('comentario') or data.get('descripcion')
    return desde_servicio(AsientoService.conformidad(id, get_current_user(), comentario))


@asientos_bp.route('/<int:id>/incidencias', methods=['POST'])
@jwt_required()
@role_required(['Residente'])
def registrar_incidencia(id):
    """
    POST /asientos/<id>/incidencias  (Residente). data = incidencia registrada.
    JSON o multipart/form-data (campo `fotos`, repetible, o `evidencia_foto`). Idempotente por uuid_operacion.
    No admitido si el asiento está CERRADO (409).
    """
    if request.is_json:
        data = request.get_json(silent=True) or {}
        fotos = []
    else:
        data = request.form
        fotos = request.files.getlist('fotos') + request.files.getlist('evidencia_foto')

    return desde_servicio(IncidenciaService.registrar_en_asiento(
        asiento_id=id,
        usuario=get_current_user(),
        tipo_incidencia=data.get('tipo_incidencia') or data.get('tipo'),
        descripcion=data.get('descripcion'),
        impacto_contractual=data.get('impacto_contractual'),
        uuid_operacion=data.get('uuid_operacion'),
        fotos=fotos,
        upload_folder=current_app.config.get('UPLOAD_FOLDER', 'uploads')
    ))


@asientos_bp.route('/<int:id>/historial', methods=['GET'])
@jwt_required()
def historial_asiento(id):
    """GET /asientos/<id>/historial: transiciones y observaciones (solo inserción). data = lista."""
    return desde_servicio(AsientoService.obtener_historial(id, get_current_user()), 'Historial obtenido correctamente')


@asientos_bp.route('/<int:id>/ficha', methods=['GET'])
@jwt_required()
def ficha_asiento(id):
    """GET /asientos/<id>/ficha: ficha imprimible (HTML) del asiento cerrado con su QR."""
    success, error_msg, status_code, html = FichaService.generar(id, get_current_user())
    if not success:
        return error_response(error_msg, status_code)
    return Response(html, status=200, mimetype='text/html')
