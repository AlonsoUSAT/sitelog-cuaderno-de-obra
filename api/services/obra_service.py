from datetime import datetime
from repositories.obra_repository import ObraRepository
from repositories.usuario_repository import UsuarioRepository
from repositories.asiento_repository import AsientoRepository
from repositories.asignacion_repository import AsignacionRepository, ESTADO_LIBERA
from models.asiento import ESTADOS_OFICIALES, TIPOS_VALIDOS
from database import db
from models.asiento import AsientoCuaderno
from models.historial_obra import HistorialObra
from models.obra import (ESTADOS_OBRA, ESTADO_INICIAL, ESTADO_CONCLUIDA, ESTADO_CON_OBSERVACIONES,
                         ERROR_OBRA_CONCLUIDA)
from services.asiento_service import tiene_acceso_a_obra, puede_ver_obra
from utils import validaciones

RADIO_MIN, RADIO_MAX = 10.0, 500.0


def _con_mi_asignacion(data: dict, obra, usuario) -> dict:
    """
    Añade a la obra cómo la ve este usuario: asignacion_vigente = True si hoy es su responsable
    (puede registrar y responder); False si es una obra anterior que solo puede consultar.
    """
    vigente = tiene_acceso_a_obra(usuario, obra)
    data['asignacion_vigente'] = vigente
    data['asignacion_fin'] = None
    if not vigente:
        ultima = AsignacionRepository.ultima_asignacion(usuario.id, obra.id)
        if ultima and ultima.fecha_fin:
            data['asignacion_fin'] = ultima.fecha_fin.isoformat()
    return data


def _numero(valor, nombre, minimo=None, maximo=None):
    """Convierte a float validando el rango; devuelve (valor, mensaje_error)."""
    if valor is None or valor == '':
        return None, f"{nombre} es obligatorio"
    try:
        v = float(valor)
    except (TypeError, ValueError):
        return None, f"{nombre} debe ser numérico"
    if (minimo is not None and v < minimo) or (maximo is not None and v > maximo):
        return None, f"{nombre} debe estar entre {minimo:g} y {maximo:g}"
    return v, None


class ObraService:
    """Lógica de negocio para obras, frentes, asignaciones y consultas de asientos."""

    @staticmethod
    def listar_obras(user_id: int, estado: str = None, id_residente: int = None):
        usuario = UsuarioRepository.get_by_id(user_id)
        if not usuario:
            return False, "Usuario no válido o sesión expirada", 401, None
        obras = ObraRepository.get_all(usuario, estado=estado, id_residente=id_residente)
        resultado = []
        for obra in obras:
            data = _con_mi_asignacion(obra.to_dict(include_frentes=True), obra, usuario)
            # La app muestra el resumen por estado en cada tarjeta y lo guarda en Room.
            data['resumen'] = ObraRepository.get_metricas_resumen(obra.id)
            resultado.append(data)
        return True, None, 200, resultado

    @staticmethod
    def _obra_autorizada(obra_id: int, user_id: int):
        usuario = UsuarioRepository.get_by_id(user_id)
        if not usuario:
            return None, None, (False, "Usuario no válido o sesión expirada", 401, None)
        obra = ObraRepository.get_by_id(obra_id)
        if not obra:
            return None, None, (False, f"Obra con ID {obra_id} no encontrada", 404, None)
        if not puede_ver_obra(usuario, obra):
            return None, None, (False, "No tienes autorización para acceder a esta obra", 403, None)
        return usuario, obra, None

    @staticmethod
    def obtener_detalle_obra(obra_id: int, user_id: int):
        usuario, obra, error = ObraService._obra_autorizada(obra_id, user_id)
        if error:
            return error
        data = _con_mi_asignacion(obra.to_dict(include_frentes=True), obra, usuario)
        data['resumen'] = ObraRepository.get_metricas_resumen(obra_id)
        data['historial_asignaciones'] = [a.to_dict() for a in AsignacionRepository.historial_de_obra(obra_id)]
        data['historial_estados'] = [h.to_dict() for h in
                                     HistorialObra.query.filter_by(id_obra=obra_id).order_by(HistorialObra.id.desc())]
        return True, None, 200, data

    @staticmethod
    def cambiar_estado(obra_id: int, datos: dict, administrador):
        """PUT /obras/<id>/estado (Administrador): En ejecución ↔ Paralizada, o → Concluida (final).

        El motivo es obligatorio y queda en historial_obra. Para concluir, la obra no debe tener asientos
        REGISTRADO u OBSERVADO pendientes; al concluir, sus responsables quedan libres y la obra pasa a
        solo lectura. «Con observaciones» no se elige: se calcula con los asientos observados.
        """
        obra = ObraRepository.get_by_id(obra_id)
        if not obra:
            return False, f"Obra con ID {obra_id} no encontrada", 404, None
        datos = datos or {}
        nuevo = str(datos.get('estado') or '').strip()
        comentario = str(datos.get('comentario') or '').strip()
        if nuevo == ESTADO_CON_OBSERVACIONES:
            return False, ("«Con observaciones» no se elige: la obra lo muestra sola mientras tenga asientos "
                           "Observados"), 422, None
        if nuevo not in ESTADOS_OBRA:
            return False, f"Estado inválido. Valores permitidos: {', '.join(ESTADOS_OBRA)}", 422, None
        if len(comentario) < 5:
            return False, "Indica el motivo del cambio de estado (al menos 5 caracteres)", 422, None
        if obra.concluida:
            return (False,) + ERROR_OBRA_CONCLUIDA
        if nuevo == obra.estado:
            return False, f"La obra ya está «{nuevo}»", 409, {'codigo': 'MISMO_ESTADO'}
        if nuevo == ESTADO_CONCLUIDA:
            pendientes = AsientoCuaderno.query.filter(
                AsientoCuaderno.id_obra == obra.id,
                AsientoCuaderno.estado.in_(['REGISTRADO', 'OBSERVADO'])).count()
            if pendientes:
                return False, (f"No se puede concluir: la obra tiene {pendientes} asiento(s) Registrado(s) u "
                               "Observado(s) sin cerrar. Ciérralos primero."), 409, {'codigo': 'OBRA_CON_PENDIENTES'}

        db.session.add(HistorialObra(id_obra=obra.id, estado_anterior=obra.estado, estado_nuevo=nuevo,
                                     comentario=comentario, id_usuario=administrador.id))
        obra.estado = nuevo
        db.session.commit()
        data = _con_mi_asignacion(obra.to_dict(include_frentes=True), obra, administrador)
        data['resumen'] = ObraRepository.get_metricas_resumen(obra.id)
        return True, f"Estado de la obra: {nuevo}", 200, data

    @staticmethod
    def listar_frentes(obra_id: int, user_id: int):
        """Frentes con latitud, longitud y radio (la app los guarda en Room para validar offline)."""
        _, obra, error = ObraService._obra_autorizada(obra_id, user_id)
        if error:
            return error
        return True, None, 200, [f.to_dict() for f in ObraRepository.get_frentes(obra_id)]

    @staticmethod
    def _validar_responsable(valor, rol: str, obra_id=None):
        """
        Comprueba que el id corresponda a un usuario activo con ese rol y que no esté ya a cargo de
        otra obra no concluida (un Residente o Supervisor solo puede tener UNA obra a la vez).
        Devuelve (id, error).
        """
        if valor is None or valor == '':
            return None, None
        try:
            uid = int(valor)
        except (TypeError, ValueError):
            return None, (False, f"id_{rol.lower()} debe ser numérico", 422, None)
        u = UsuarioRepository.get_by_id(uid)
        if not u or not u.activo or u.rol != rol:
            return None, (False, f"id_{rol.lower()} no corresponde a un usuario {rol} activo", 422, None)
        ocupada = AsignacionRepository.obra_activa_de(uid, rol, excluir_obra_id=obra_id)
        if ocupada:
            return None, (False, (f"{u.nombre} ya está a cargo de la obra {ocupada.codigo_contrato} "
                                  f"({ocupada.estado}). Un {rol} solo puede estar en una obra a la vez: "
                                  f"primero asigna a otra persona en esa obra o cámbiala a {ESTADO_LIBERA} "
                                  "con «Cambiar estado»."),
                          409, {'codigo': 'USUARIO_OCUPADO'})
        return uid, None

    @staticmethod
    def asignar(obra_id: int, id_residente, id_supervisor):
        """PUT /obras/<id>/asignacion (Administrador). Respeta la regla de una obra por persona."""
        obra = ObraRepository.get_by_id(obra_id)
        if not obra:
            return False, f"Obra con ID {obra_id} no encontrada", 404, None
        if id_residente is None and id_supervisor is None:
            return False, "Debe indicar id_residente y/o id_supervisor", 422, None
        if obra.concluida:
            return (False,) + ERROR_OBRA_CONCLUIDA

        id_residente, error = ObraService._validar_responsable(id_residente, 'Residente', obra.id)
        if error:
            return error
        id_supervisor, error = ObraService._validar_responsable(id_supervisor, 'Supervisor', obra.id)
        if error:
            return error

        ObraRepository.asignar(obra, id_residente=id_residente, id_supervisor=id_supervisor)
        return True, "Asignación actualizada", 200, obra.to_dict(include_frentes=True)

    @staticmethod
    def crear_obra(datos: dict, administrador):
        """POST /obras (Administrador): registra la obra con su Residente, Supervisor y Administrador."""
        datos = datos or {}
        codigo = str(datos.get('codigo_contrato') or '').strip().upper()
        nombre = str(datos.get('nombre') or '').strip()
        if not codigo or not nombre:
            return False, "codigo_contrato y nombre son obligatorios", 422, None
        error = (validaciones.codigo_obra(codigo)
                 or validaciones.longitud(nombre, validaciones.NOMBRE_OBRA_MIN, validaciones.NOMBRE_OBRA_MAX,
                                          'El nombre de la obra'))
        if error:
            return False, error, 422, None
        if ObraRepository.get_by_codigo(codigo):
            return False, f"Ya existe una obra con el código {codigo}", 409, {'codigo': 'CODIGO_DUPLICADO'}

        lat, err = _numero(datos.get('lat_referencia'), 'lat_referencia', -90, 90)
        if err:
            return False, err, 422, None
        lon, err = _numero(datos.get('lon_referencia'), 'lon_referencia', -180, 180)
        if err:
            return False, err, 422, None
        plazo, err = _numero(datos.get('plazo_absolucion_dias', 7), 'plazo_absolucion_dias', 1, 60)
        if err:
            return False, err, 422, None
        # Toda obra nace «En ejecución»; Paralizada y Concluida se ponen después con «Cambiar estado».
        estado = str(datos.get('estado') or ESTADO_INICIAL).strip()
        if estado != ESTADO_INICIAL:
            return False, (f"Una obra nueva empieza «{ESTADO_INICIAL}». Paralizada o Concluida se registran "
                           "después con «Cambiar estado»."), 422, None

        id_residente, error = ObraService._validar_responsable(datos.get('id_residente'), 'Residente')
        if error:
            return error
        id_supervisor, error = ObraService._validar_responsable(datos.get('id_supervisor'), 'Supervisor')
        if error:
            return error

        obra = ObraRepository.crear({
            'codigo_contrato': codigo, 'nombre': nombre, 'lat_referencia': lat, 'lon_referencia': lon,
            'plazo_absolucion_dias': int(plazo), 'estado': estado,
            'id_residente': id_residente, 'id_supervisor': id_supervisor,
        }, administrador.id)
        data = _con_mi_asignacion(obra.to_dict(include_frentes=True), obra, administrador)
        data['resumen'] = ObraRepository.get_metricas_resumen(obra.id)
        return True, "Obra registrada correctamente", 201, data

    @staticmethod
    def crear_frente(obra_id: int, datos: dict):
        """POST /obras/<id>/frentes (Administrador): agrega un frente con su geocerca circular."""
        obra = ObraRepository.get_by_id(obra_id)
        if not obra:
            return False, f"Obra con ID {obra_id} no encontrada", 404, None
        if obra.concluida:
            return (False,) + ERROR_OBRA_CONCLUIDA
        datos = datos or {}
        nombre = str(datos.get('nombre_sector') or '').strip()
        error = validaciones.longitud(nombre, validaciones.NOMBRE_FRENTE_MIN, validaciones.NOMBRE_FRENTE_MAX,
                                      'El nombre del frente')
        if error:
            return False, error, 422, None
        lat, err = _numero(datos.get('latitud'), 'latitud', -90, 90)
        if err:
            return False, err, 422, None
        lon, err = _numero(datos.get('longitud'), 'longitud', -180, 180)
        if err:
            return False, err, 422, None
        radio, err = _numero(datos.get('radio_metros', 50), 'radio_metros', RADIO_MIN, RADIO_MAX)
        if err:
            return False, err, 422, None
        if any(f.nombre_sector.strip().lower() == nombre.lower() for f in obra.frentes):
            return False, f"La obra ya tiene un frente llamado «{nombre}»", 409, {'codigo': 'FRENTE_DUPLICADO'}
        frente = ObraRepository.crear_frente(obra.id, nombre, lat, lon, radio)
        return True, "Frente registrado correctamente", 201, frente.to_dict()

    @staticmethod
    def listar_asientos_obra(obra_id: int, user_id: int, tipo: str = None, estado: str = None,
                             id_frente: int = None, plazo_vencido: bool = None,
                             fecha_inicio_str: str = None, fecha_fin_str: str = None):
        _, obra, error = ObraService._obra_autorizada(obra_id, user_id)
        if error:
            return error

        if tipo and tipo.strip() not in TIPOS_VALIDOS:
            return False, f"Tipo inválido. Valores permitidos: {', '.join(TIPOS_VALIDOS)}", 422, None
        if estado and estado.strip().upper() not in ESTADOS_OFICIALES:
            return False, f"Estado inválido. Valores permitidos: {', '.join(ESTADOS_OFICIALES)}", 422, None

        fecha_inicio = None
        if fecha_inicio_str:
            try:
                fecha_inicio = datetime.strptime(fecha_inicio_str.strip()[:10], '%Y-%m-%d')
            except ValueError:
                return False, "Formato de fecha_inicio inválido (use YYYY-MM-DD)", 422, None

        fecha_fin = None
        if fecha_fin_str:
            try:
                fecha_fin = datetime.strptime(fecha_fin_str.strip()[:10] + ' 23:59:59', '%Y-%m-%d %H:%M:%S')
            except ValueError:
                return False, "Formato de fecha_fin inválido (use YYYY-MM-DD)", 422, None

        asientos = AsientoRepository.get_asientos_by_obra(
            id_obra=obra_id, tipo=tipo, estado=estado, id_frente=id_frente,
            plazo_vencido=plazo_vencido, fecha_inicio=fecha_inicio, fecha_fin=fecha_fin
        )
        return True, None, 200, [a.to_dict() for a in asientos]
