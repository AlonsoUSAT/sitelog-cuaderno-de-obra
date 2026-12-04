import math
from datetime import datetime, timedelta


def distancia_metros(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """Distancia geodésica entre dos puntos mediante la fórmula de Haversine (metros)."""
    r = 6371000.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dphi = p2 - p1
    dlambda = math.radians(lon2 - lon1)
    a = math.sin(dphi / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dlambda / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def validar_geocerca(lat, lon, precision_m, frente, es_mock=False,
                     fecha_captura=None, timestamp_ubicacion=None, edad_max_s=60):
    """
    Regla de la sección 8: la ubicación es válida solo si  d + a <= r.

    d = distancia Haversine al centro del frente, a = precisión horizontal del GPS,
    r = radio del frente. Además se rechazan ubicaciones simuladas y lecturas con más de
    `edad_max_s` segundos de antigüedad respecto del momento de captura.

    Devuelve (ok, codigo, mensaje). Códigos de rechazo:
    UBICACION_SIMULADA, LECTURA_ANTIGUA, PRECISION_INSUFICIENTE, FUERA_DE_GEOCERCA.
    """
    if es_mock:
        return False, 'UBICACION_SIMULADA', 'Se rechazan las ubicaciones simuladas (mock location).'

    if timestamp_ubicacion is not None and fecha_captura is not None:
        edad = (fecha_captura - timestamp_ubicacion).total_seconds()
        if abs(edad) > edad_max_s:
            return (False, 'LECTURA_ANTIGUA',
                    f'La lectura GPS tiene {abs(edad):.0f} s de antigüedad respecto de la captura '
                    f'(máximo {edad_max_s} s).')

    radio = float(frente.radio_metros)
    d = distancia_metros(lat, lon, frente.latitud, frente.longitud)
    a = float(precision_m)

    if a > radio:
        return (False, 'PRECISION_INSUFICIENTE',
                f'Precisión GPS insuficiente: la incertidumbre ({a:.1f} m) supera el radio '
                f'del frente ({radio:.1f} m).')

    if d + a > radio:
        if d <= radio:
            return (False, 'PRECISION_INSUFICIENTE',
                    f'Precisión GPS insuficiente: d + a = {d + a:.1f} m supera el radio de {radio:.1f} m '
                    f'(d = {d:.1f} m, a = {a:.1f} m).')
        return (False, 'FUERA_DE_GEOCERCA',
                f"Fuera de la geocerca del frente '{frente.nombre_sector}': d + a = {d + a:.1f} m "
                f"supera el radio de {radio:.1f} m (d = {d:.1f} m, a = {a:.1f} m).")

    return True, 'OK', f'Dentro de la geocerca (d + a = {d + a:.1f} m <= {radio:.1f} m).'
