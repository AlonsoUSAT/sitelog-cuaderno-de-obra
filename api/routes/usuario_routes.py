from flask import Blueprint, request
from flask_jwt_extended import jwt_required
from utils.decorators import role_required, get_current_user
from utils.response import desde_servicio
from services.supervision_service import SupervisionService
from services.usuario_service import UsuarioService

usuarios_bp = Blueprint('usuarios', __name__, url_prefix='/usuarios')


@usuarios_bp.route('', methods=['GET'])
@jwt_required()
@role_required(['Administrador'])
def listar_usuarios():
    """GET /usuarios: todas las cuentas con su rol, estado y obra actual (Administrador)."""
    return desde_servicio(UsuarioService.listar(), 'Usuarios obtenidos correctamente')


@usuarios_bp.route('', methods=['POST'])
@jwt_required()
@role_required(['Administrador'])
def crear_usuario():
    """POST /usuarios: el Administrador crea una cuenta (nombre, correo, rol, colegiatura, contraseña inicial)."""
    return desde_servicio(UsuarioService.crear(request.get_json(silent=True)), 'Usuario creado correctamente')


@usuarios_bp.route('/<int:id>/estado', methods=['PUT'])
@jwt_required()
@role_required(['Administrador'])
def cambiar_estado_usuario(id):
    """PUT /usuarios/<id>/estado: {"activo": false} desactiva la cuenta y cierra sus sesiones."""
    data = request.get_json(silent=True) or {}
    return desde_servicio(UsuarioService.cambiar_estado(id, data.get('activo'), get_current_user()),
                          'Estado del usuario actualizado')


@usuarios_bp.route('/<int:id>', methods=['PUT'])
@jwt_required()
@role_required(['Administrador'])
def actualizar_usuario(id):
    """PUT /usuarios/<id>: edita nombre, colegiatura, correo, rol y (opcional) la contraseña."""
    return desde_servicio(UsuarioService.actualizar(id, request.get_json(silent=True), get_current_user()),
                          'Usuario actualizado')


@usuarios_bp.route('/<int:id>', methods=['DELETE'])
@jwt_required()
@role_required(['Administrador'])
def eliminar_usuario(id):
    """DELETE /usuarios/<id>: solo cuentas sin registros; las demás se desactivan (409 USUARIO_CON_REGISTROS)."""
    return desde_servicio(UsuarioService.eliminar(id, get_current_user()), 'Usuario eliminado')


@usuarios_bp.route('/residentes', methods=['GET'])
@jwt_required()
@role_required(['Supervisor', 'Administrador'])
def listar_residentes():
    """GET /usuarios/residentes: residentes activos para asignación. data = lista."""
    return desde_servicio(SupervisionService.listar_residentes(), 'Residentes obtenidos correctamente')


@usuarios_bp.route('/supervisores', methods=['GET'])
@jwt_required()
@role_required(['Administrador'])
def listar_supervisores():
    """GET /usuarios/supervisores: supervisores activos para asignar a una obra (Administrador). data = lista."""
    return desde_servicio(SupervisionService.listar_supervisores(), 'Supervisores obtenidos correctamente')
