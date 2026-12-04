"""
Formato único de respuesta de la API:

    Éxito:  {"data": <objeto | lista | null>, "message": "...", "status": true}
    Error:  {"data": null, "message": "...", "status": false, "codigo": "CODIGO"}

«codigo» solo aparece en los errores: la app lo usa para explicar la causa (FUERA_DE_GEOCERCA,
TOKEN_EXPIRADO, NO_ENCONTRADO…). Ningún dato se repite en la respuesta.
"""
from flask import jsonify

CODIGOS_POR_ESTADO = {
    400: 'SOLICITUD_INVALIDA',
    401: 'NO_AUTORIZADO',
    403: 'PROHIBIDO',
    404: 'NO_ENCONTRADO',
    405: 'METODO_NO_PERMITIDO',
    409: 'CONFLICTO',
    413: 'ARCHIVO_DEMASIADO_GRANDE',
    422: 'VALIDACION',
    429: 'LIMITE_EXCEDIDO',
    500: 'ERROR_INTERNO',
}


def success_response(data=None, message='Operación realizada correctamente', http_code=200):
    return jsonify({'data': data, 'message': message, 'status': True}), http_code


def error_response(message, http_code=400, codigo=None):
    return jsonify({
        'data': None,
        'message': message,
        'status': False,
        'codigo': codigo or CODIGOS_POR_ESTADO.get(http_code, 'ERROR'),
    }), http_code


def desde_servicio(resultado, message_exito='Operación realizada correctamente'):
    """Convierte la tupla (ok, mensaje, http_code, data) de los servicios en la respuesta JSON."""
    ok, message, http_code, data = resultado
    if ok:
        return success_response(data, message or message_exito, http_code)
    codigo = data.get('codigo') if isinstance(data, dict) else None
    return error_response(message, http_code, codigo)
