from datetime import datetime, timedelta, timezone

# Perú no usa horario de verano: la hora oficial es siempre UTC−5.
ZONA_PERU = timezone(timedelta(hours=-5), 'PET')


def utcnow() -> datetime:
    """Fecha/hora UTC sin zona horaria (naive), como se almacena en MySQL DATETIME."""
    return datetime.now(timezone.utc).replace(tzinfo=None)


def a_hora_peru(fecha: datetime) -> datetime:
    """Convierte una fecha UTC (naive, como se guarda en MySQL) a la hora oficial del Perú."""
    if fecha.tzinfo is None:
        fecha = fecha.replace(tzinfo=timezone.utc)
    return fecha.astimezone(ZONA_PERU)
