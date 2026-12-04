import logging
from repositories.supervision_repository import SupervisionRepository
from repositories.usuario_repository import UsuarioRepository

log = logging.getLogger(__name__)


def _con_obra_actual(usuario) -> dict:
    """Usuario + su obra actual: la app no ofrece a quien ya está en otra obra (una obra a la vez)."""
    from services.usuario_service import con_obra_actual
    return con_obra_actual(usuario)


class SupervisionService:
    """Lógica de negocio para KPIs contractuales y gestión de usuarios asignables."""

    @staticmethod
    def obtener_kpis(usuario=None):
        try:
            return True, None, 200, SupervisionRepository.get_kpis_contractuales(usuario)
        except Exception:  # noqa: BLE001
            log.exception('Error al calcular KPIs contractuales')
            return False, "Error interno al calcular los KPIs contractuales", 500, None

    @staticmethod
    def listar_residentes():
        try:
            return True, None, 200, [_con_obra_actual(r) for r in UsuarioRepository.get_residentes_activos()]
        except Exception:  # noqa: BLE001
            log.exception('Error al consultar residentes')
            return False, "Error interno al consultar residentes", 500, None

    @staticmethod
    def listar_supervisores():
        try:
            return True, None, 200, [_con_obra_actual(s) for s in UsuarioRepository.get_supervisores_activos()]
        except Exception:  # noqa: BLE001
            log.exception('Error al consultar supervisores')
            return False, "Error interno al consultar supervisores", 500, None
