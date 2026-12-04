"""Administración de cuentas desde la app (solo Administrador): alta, listado, edición, activación y baja."""
import re

from database import db
from models.asiento import AsientoCuaderno
from models.asignacion import AsignacionObra
from models.historial import HistorialCambio
from models.incidencia import IncidenciaObra
from models.notificacion import NotificacionLog
from models.obra import Obra
from models.respuesta import RespuestaAsiento
from models.usuario import Usuario
from repositories.asignacion_repository import AsignacionRepository
from repositories.usuario_repository import UsuarioRepository
from utils import validaciones

ROLES = ('Residente', 'Supervisor', 'Administrador')
PASSWORD_MIN = 8
_CORREO = re.compile(r'^[^@\s]+@[^@\s]+\.[^@\s]+$')
# Colegiatura (CIP): opcional; de 6 a 10 caracteres en mayúsculas (número y posibles sufijos), p. ej. CIP-245890.
_COLEGIATURA = re.compile(r'^[A-Z0-9-]{6,10}$')
ERROR_COLEGIATURA = "La colegiatura debe tener de 6 a 10 caracteres: letras, números y guion (por ejemplo CIP-245890)"


def tiene_registros(usuario_id: int) -> bool:
    """True si la cuenta dejó huella: asientos, respuestas, incidencias, historial, obras o notificaciones.

    Los asientos son inmutables y guardan a su autor; una cuenta con huella no se borra (se desactiva)
    ni cambia de rol, para no alterar lo que ya quedó registrado en el Cuaderno de Obra.
    """
    consultas = (
        AsientoCuaderno.query.filter_by(id_usuario=usuario_id),
        RespuestaAsiento.query.filter_by(id_usuario=usuario_id),
        IncidenciaObra.query.filter_by(id_usuario=usuario_id),
        HistorialCambio.query.filter_by(id_usuario=usuario_id),
        AsignacionObra.query.filter_by(id_usuario=usuario_id),
        NotificacionLog.query.filter_by(id_usuario=usuario_id),
        Obra.query.filter((Obra.id_residente == usuario_id) | (Obra.id_supervisor == usuario_id)
                          | (Obra.id_administrador == usuario_id)),
    )
    return any(q.first() is not None for q in consultas)


def con_obra_actual(usuario) -> dict:
    """Usuario + la obra no concluida que tiene a su cargo (null si está libre o es Administrador)."""
    data = usuario.to_dict()
    obra = (AsignacionRepository.obra_activa_de(usuario.id, usuario.rol)
            if usuario.rol in ('Residente', 'Supervisor') else None)
    data['id_obra_actual'] = obra.id if obra else None
    data['obra_actual'] = obra.codigo_contrato if obra else None
    data['tiene_registros'] = tiene_registros(usuario.id)
    return data


def _validar_password(password: str):
    error = validaciones.password(password)
    return (False, error, 422, None) if error else None


class UsuarioService:

    @staticmethod
    def listar():
        """GET /usuarios: todas las cuentas (activas primero), con su obra actual."""
        usuarios = Usuario.query.order_by(Usuario.activo.desc(), Usuario.rol.asc(), Usuario.nombre.asc()).all()
        return True, None, 200, [con_obra_actual(u) for u in usuarios]

    @staticmethod
    def crear(datos: dict):
        """POST /usuarios: alta de una cuenta con contraseña inicial."""
        datos = datos or {}
        nombre = str(datos.get('nombre') or '').strip()
        correo = str(datos.get('correo') or '').strip().lower()
        rol = str(datos.get('rol') or '').strip()
        colegiatura = str(datos.get('colegiatura') or '').strip().upper() or None
        password = str(datos.get('password') or '')

        error_nombre = validaciones.nombre_persona(nombre)
        if error_nombre:
            return False, error_nombre, 422, None
        if not _CORREO.match(correo) or len(correo) > 120:
            return False, "Ingresa un correo válido", 422, None
        if rol not in ROLES:
            return False, f"Rol inválido. Valores permitidos: {', '.join(ROLES)}", 422, None
        if colegiatura and not _COLEGIATURA.match(colegiatura):
            return False, ERROR_COLEGIATURA, 422, None
        error = _validar_password(password)
        if error:
            return error
        if UsuarioRepository.get_by_correo(correo):
            return False, f"Ya existe una cuenta con el correo {correo}", 409, {'codigo': 'CORREO_DUPLICADO'}

        usuario = Usuario(nombre=nombre, correo=correo, rol=rol, colegiatura=colegiatura, activo=True)
        usuario.set_password(password)
        db.session.add(usuario)
        db.session.commit()
        return True, "Usuario creado correctamente", 201, con_obra_actual(usuario)

    @staticmethod
    def cambiar_estado(usuario_id: int, activo, administrador):
        """PUT /usuarios/<id>/estado: activar o desactivar una cuenta (cierra sus sesiones al desactivar)."""
        if not isinstance(activo, bool):
            return False, "Indica activo: true o false", 422, None
        usuario = UsuarioRepository.get_by_id(usuario_id)
        if not usuario:
            return False, "Usuario no encontrado", 404, None
        if not activo:
            if usuario.id == administrador.id:
                return False, "No puedes desactivar tu propia cuenta", 409, {'codigo': 'PROPIA_CUENTA'}
            obra = (AsignacionRepository.obra_activa_de(usuario.id, usuario.rol)
                    if usuario.rol in ('Residente', 'Supervisor') else None)
            if obra:
                return False, (f"{usuario.nombre} está a cargo de la obra {obra.codigo_contrato}. "
                               "Primero asigna a otra persona en esa obra."), 409, {'codigo': 'USUARIO_CON_OBRA'}
            usuario.fcm_token = None  # deja de recibir notificaciones en su celular
        usuario.activo = activo
        db.session.commit()
        return True, ("Usuario activado" if activo else "Usuario desactivado"), 200, con_obra_actual(usuario)

    @staticmethod
    def actualizar(usuario_id: int, datos: dict, administrador):
        """PUT /usuarios/<id>: edita nombre, colegiatura, correo, rol y, si se envía, la contraseña.

        Solo se cambian los campos presentes. El rol solo cambia si la cuenta no tiene registros
        (ni obra a cargo): un asiento sellado guarda el rol con el que se registró.
        """
        datos = datos or {}
        usuario = UsuarioRepository.get_by_id(usuario_id)
        if not usuario:
            return False, "Usuario no encontrado", 404, None

        nombre = str(datos['nombre']).strip() if 'nombre' in datos else usuario.nombre
        correo = str(datos['correo']).strip().lower() if 'correo' in datos else usuario.correo
        rol = str(datos['rol']).strip() if 'rol' in datos else usuario.rol
        colegiatura = (str(datos.get('colegiatura') or '').strip().upper() or None) if 'colegiatura' in datos \
            else usuario.colegiatura
        password = datos.get('password')

        # Al editar, el nombre solo se valida si cambia (no se bloquean cuentas creadas antes de esta regla).
        if 'nombre' in datos and nombre != usuario.nombre:
            error_nombre = validaciones.nombre_persona(nombre)
            if error_nombre:
                return False, error_nombre, 422, None
        if not nombre:
            return False, "El nombre es obligatorio", 422, None
        if not _CORREO.match(correo) or len(correo) > 120:
            return False, "Ingresa un correo válido", 422, None
        if rol not in ROLES:
            return False, f"Rol inválido. Valores permitidos: {', '.join(ROLES)}", 422, None
        if colegiatura and not _COLEGIATURA.match(colegiatura):
            return False, ERROR_COLEGIATURA, 422, None
        if password is not None and password != '':
            error = _validar_password(str(password))
            if error:
                return error

        if correo != usuario.correo:
            otro = UsuarioRepository.get_by_correo(correo)
            if otro and otro.id != usuario.id:
                return False, f"Ya existe una cuenta con el correo {correo}", 409, {'codigo': 'CORREO_DUPLICADO'}
        if rol != usuario.rol:
            if usuario.id == administrador.id:
                return False, "No puedes cambiar el rol de tu propia cuenta", 409, {'codigo': 'PROPIA_CUENTA'}
            if tiene_registros(usuario.id):
                return False, (f"{usuario.nombre} ya tiene registros u obras como {usuario.rol}: su rol no se "
                               "puede cambiar. Crea una cuenta nueva con el otro rol."), 409, \
                    {'codigo': 'USUARIO_CON_REGISTROS'}

        usuario.nombre = nombre
        usuario.correo = correo
        usuario.rol = rol
        usuario.colegiatura = colegiatura
        if password:
            usuario.set_password(str(password))
        db.session.commit()
        return True, "Usuario actualizado", 200, con_obra_actual(usuario)

    @staticmethod
    def eliminar(usuario_id: int, administrador):
        """DELETE /usuarios/<id>: borra una cuenta que nunca registró nada; si tiene registros, 409."""
        usuario = UsuarioRepository.get_by_id(usuario_id)
        if not usuario:
            return False, "Usuario no encontrado", 404, None
        if usuario.id == administrador.id:
            return False, "No puedes eliminar tu propia cuenta", 409, {'codigo': 'PROPIA_CUENTA'}
        if tiene_registros(usuario.id):
            return False, (f"{usuario.nombre} tiene registros en el Cuaderno de Obra u obras asignadas y no se "
                           "puede eliminar: desactiva su cuenta."), 409, {'codigo': 'USUARIO_CON_REGISTROS'}
        db.session.delete(usuario)
        db.session.commit()
        return True, "Usuario eliminado", 200, {'id': usuario_id}
