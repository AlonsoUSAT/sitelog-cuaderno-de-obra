import time
from collections import defaultdict, deque
from functools import wraps

from flask import current_app, request

from utils.response import error_response

_peticiones = defaultdict(deque)


def limitar_por_ip(config_key: str, ventana_s: int = 60):
    """Límite de peticiones por IP y ventana deslizante (en memoria; suficiente para una sola instancia)."""
    def wrapper(fn):
        @wraps(fn)
        def decorator(*args, **kwargs):
            limite = int(current_app.config.get(config_key, 30))
            ahora = time.monotonic()
            cola = _peticiones[(fn.__name__, request.remote_addr)]
            while cola and ahora - cola[0] > ventana_s:
                cola.popleft()
            if len(cola) >= limite:
                return error_response('Demasiadas solicitudes. Intente de nuevo en un minuto.', 429)
            cola.append(ahora)
            return fn(*args, **kwargs)
        return decorator
    return wrapper
