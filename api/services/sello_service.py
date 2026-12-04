"""
Sello de integridad del asiento.

Al pasar a CERRADO el servidor:
  1. arma el documento canónico del asiento (incluye respuestas, incidencias y SHA-256 de las evidencias),
  2. lo serializa siempre igual (JSON UTF-8, claves ordenadas, sin espacios, fechas ISO 8601 UTC),
  3. calcula hash_contenido = SHA-256(documento canónico),
  4. genera token_verificacion = secrets.token_urlsafe(16) (128 bits),
  5. calcula sello_hmac = HMAC-SHA256(SITELOG_SELLO_KEY, token + "|" + hash_contenido).

Al verificar, todo se recalcula a partir de los datos ACTUALES de la base de datos.
"""
import hashlib
import hmac
import json
import secrets
from datetime import datetime

from flask import current_app
from utils.tiempo import utcnow

RESULTADO_VALIDO = 'VÁLIDO'
RESULTADO_ALTERADO = 'ALTERADO'
RESULTADO_NO_ENCONTRADO = 'NO_ENCONTRADO'


class SelloError(RuntimeError):
    """La clave del sello no está configurada en el servidor."""


def _iso_utc(valor):
    if valor is None:
        return None
    return valor.replace(microsecond=0).strftime('%Y-%m-%dT%H:%M:%SZ')


def _clave() -> bytes:
    clave = current_app.config.get('SITELOG_SELLO_KEY') or ''
    if not clave:
        raise SelloError('SITELOG_SELLO_KEY no está configurada en el entorno del servidor')
    return clave.encode('utf-8')


class SelloService:

    @staticmethod
    def documento_canonico(asiento) -> dict:
        """Documento canónico del asiento a partir de su estado actual en la base de datos."""
        obra = asiento.obra
        frente = asiento.frente
        referencia = asiento.referencia

        respuestas = sorted(
            (
                {
                    'tipo_respuesta': r.tipo_respuesta,
                    'descripcion': r.descripcion,
                    'autor': r.usuario.nombre if r.usuario else None,
                    'id_autor': r.id_usuario,
                    'fecha': _iso_utc(r.fecha_respuesta),
                }
                for r in asiento.respuestas
            ),
            key=lambda x: (x['fecha'] or '', x['tipo_respuesta'], x['descripcion'])
        )

        incidencias = sorted(
            (
                {
                    'tipo_incidencia': i.tipo_incidencia,
                    'descripcion': i.descripcion,
                    'impacto_contractual': i.impacto_contractual,
                    'fecha': _iso_utc(i.fecha_registro),
                }
                for i in asiento.incidencias
            ),
            key=lambda x: (x['fecha'] or '', x['tipo_incidencia'], x['descripcion'])
        )

        evidencias = sorted(
            (
                {'archivo': e.ruta_archivo, 'sha256': e.hash_sha256}
                for e in asiento.evidencias
            ),
            key=lambda x: (x['archivo'], x['sha256'])
        )

        return {
            'obra': {'id': obra.id, 'codigo_contrato': obra.codigo_contrato},
            'numero_correlativo': asiento.numero_correlativo,
            'tipo': asiento.tipo,
            'titulo': asiento.titulo,
            'descripcion': asiento.descripcion,
            'frente': {'id': frente.id, 'nombre': frente.nombre_sector} if frente else None,
            'ubicacion': {
                'lat': round(float(asiento.lat_registro), 7),
                'lon': round(float(asiento.lon_registro), 7),
                'precision_m': round(float(asiento.precision_m), 3),
            },
            'fecha_captura': _iso_utc(asiento.fecha_captura),
            'fecha_registro': _iso_utc(asiento.fecha_registro),
            'autor': {'id': asiento.id_usuario, 'nombre': asiento.usuario.nombre if asiento.usuario else None},
            'asiento_referencia': (
                {'id': referencia.id, 'numero_correlativo': referencia.numero_correlativo}
                if referencia else None
            ),
            'tipo_cierre': asiento.tipo_cierre,
            'respuestas': respuestas,
            'incidencias': incidencias,
            'evidencias': evidencias,
        }

    @staticmethod
    def serializar(documento: dict) -> str:
        return json.dumps(documento, sort_keys=True, ensure_ascii=False, separators=(',', ':'))

    @staticmethod
    def calcular_hash(documento_serializado: str) -> str:
        return hashlib.sha256(documento_serializado.encode('utf-8')).hexdigest()

    @staticmethod
    def calcular_sello(token: str, hash_contenido: str) -> str:
        return hmac.new(_clave(), f"{token}|{hash_contenido}".encode('utf-8'), hashlib.sha256).hexdigest()

    @staticmethod
    def sellar(asiento, tipo_cierre: str, ahora: datetime = None):
        """
        Calcula y asigna hash, token, sello HMAC y fecha de formalización al asiento.
        Debe invocarse dentro de la misma transacción del cierre (el commit lo hace el llamador).
        """
        asiento.tipo_cierre = tipo_cierre
        documento = SelloService.serializar(SelloService.documento_canonico(asiento))
        token = secrets.token_urlsafe(16)
        hash_contenido = SelloService.calcular_hash(documento)

        asiento.documento_sellado = documento
        asiento.hash_contenido = hash_contenido
        asiento.token_verificacion = token
        asiento.sello_hmac = SelloService.calcular_sello(token, hash_contenido)
        asiento.fecha_formalizacion = (ahora or utcnow()).replace(microsecond=0)
        return asiento

    @staticmethod
    def verificar(asiento) -> dict:
        """
        Recalcula hash y sello a partir de los datos actuales y los compara con los guardados
        usando hmac.compare_digest. Devuelve un dict con el resultado.
        """
        documento_actual = SelloService.serializar(SelloService.documento_canonico(asiento))
        hash_actual = SelloService.calcular_hash(documento_actual)
        sello_actual = SelloService.calcular_sello(asiento.token_verificacion, hash_actual)

        hash_ok = hmac.compare_digest(hash_actual, asiento.hash_contenido or '')
        sello_ok = hmac.compare_digest(sello_actual, asiento.sello_hmac or '')
        # El documento sellado guardado también debe corresponder al hash guardado.
        sellado_ok = hmac.compare_digest(
            SelloService.calcular_hash(asiento.documento_sellado or ''), asiento.hash_contenido or ''
        )
        integro = hash_ok and sello_ok and sellado_ok

        return {
            'resultado': RESULTADO_VALIDO if integro else RESULTADO_ALTERADO,
            'hash_guardado': asiento.hash_contenido,
            'hash_recalculado': hash_actual,
            'hash_coincide': hash_ok,
            'sello_coincide': sello_ok,
        }
