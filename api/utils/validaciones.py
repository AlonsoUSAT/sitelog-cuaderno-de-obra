"""
Reglas de validación de los campos de texto, compartidas por los servicios (y espejo de las de la app).

Cada función devuelve el mensaje de error para el usuario o None si el valor es válido. Los límites viven
aquí para que la API y la app (domain/Validador*.java, ReglasTexto.java) usen exactamente los mismos.
"""
import re

NOMBRE_PERSONA_MIN, NOMBRE_PERSONA_MAX = 3, 120
PASSWORD_MIN = 8
CODIGO_OBRA_MIN, CODIGO_OBRA_MAX = 5, 50
NOMBRE_OBRA_MIN, NOMBRE_OBRA_MAX = 5, 150
NOMBRE_FRENTE_MIN, NOMBRE_FRENTE_MAX = 3, 100
TITULO_MIN, TITULO_MAX = 5, 150
DESCRIPCION_ASIENTO_MIN, DESCRIPCION_ASIENTO_MAX = 10, 2000
DESCRIPCION_INCIDENCIA_MIN, DESCRIPCION_INCIDENCIA_MAX = 10, 1000
COMENTARIO_MIN, COMENTARIO_MAX = 5, 1000

_CODIGO_OBRA = re.compile(r'^[A-Z0-9-]+$')
_SIMBOLOS_NOMBRE = set(" .'-()")


def nombre_persona(nombre: str):
    """Letras (con tildes y ñ), espacios, punto, apóstrofo, guion y paréntesis; al menos 2 letras."""
    if not (NOMBRE_PERSONA_MIN <= len(nombre) <= NOMBRE_PERSONA_MAX):
        return f"El nombre debe tener de {NOMBRE_PERSONA_MIN} a {NOMBRE_PERSONA_MAX} caracteres"
    if any(not (c.isalpha() or c in _SIMBOLOS_NOMBRE) for c in nombre) or sum(c.isalpha() for c in nombre) < 2:
        return "El nombre solo admite letras, espacios, punto, guion y paréntesis (por ejemplo Ing. Ana Torres)"
    return None


def password(clave: str):
    if len(clave.strip()) < PASSWORD_MIN or clave != clave.strip():
        return (f"La contraseña debe tener al menos {PASSWORD_MIN} caracteres "
                "y no empezar ni terminar con espacios")
    if not any(c.isalpha() for c in clave) or not any(c.isdigit() for c in clave):
        return "La contraseña debe combinar letras y números"
    return None


def codigo_obra(codigo: str):
    if not (CODIGO_OBRA_MIN <= len(codigo) <= CODIGO_OBRA_MAX) or not _CODIGO_OBRA.match(codigo):
        return (f"El código de contrato debe tener de {CODIGO_OBRA_MIN} a {CODIGO_OBRA_MAX} caracteres: "
                "letras, números y guiones (por ejemplo OBRA-2026-LAM-03)")
    return None


def longitud(valor: str, minimo: int, maximo: int, campo: str):
    """Texto obligatorio con largo acotado: «La descripción debe tener de 10 a 2000 caracteres»."""
    if not (minimo <= len(valor) <= maximo):
        return f"{campo} debe tener de {minimo} a {maximo} caracteres"
    return None
