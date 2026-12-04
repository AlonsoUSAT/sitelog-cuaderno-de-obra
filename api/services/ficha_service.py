"""Ficha imprimible del asiento cerrado con su código QR (sección 9.2)."""
import io
import json
from datetime import datetime
from html import escape
from urllib.parse import urlsplit

import qrcode
import qrcode.image.svg
from flask import current_app, has_request_context, request

from repositories.asiento_repository import AsientoRepository
from services.asiento_service import puede_ver_obra
from utils.tiempo import a_hora_peru

LOCALES = ('localhost', '127.0.0.1', '::1')


def url_verificacion(token: str) -> str:
    base = (current_app.config.get('PANEL_BASE_URL') or '').rstrip('/')
    return f"{_base_publica(base)}/verificar/{token}"


def _base_publica(base: str) -> str:
    """URL del panel que irá en el QR.

    Si PANEL_BASE_URL apunta a localhost pero la petición llegó por la IP de la red (por ejemplo, la
    demo por WiFi), se usa esa IP con el puerto del panel: así el QR también abre desde otro celular.
    Con una URL pública configurada (o sin petición en curso) se respeta la configuración.
    """
    try:
        panel = urlsplit(base)
        if panel.hostname not in LOCALES or not has_request_context():
            return base
        host = urlsplit('//' + request.host).hostname
        if not host or host in LOCALES:
            return base
        host = f'[{host}]' if ':' in host else host
        return f"{panel.scheme or 'http'}://{host}{f':{panel.port}' if panel.port else ''}"
    except ValueError:
        return base


def qr_svg(url: str) -> str:
    """QR como SVG embebible (el QR contiene SOLO la URL de verificación, nada del asiento)."""
    img = qrcode.make(url, image_factory=qrcode.image.svg.SvgPathImage, box_size=10, border=2)
    buffer = io.BytesIO()
    img.save(buffer)
    return buffer.getvalue().decode('utf-8')


def _fmt(valor):
    return escape(str(valor)) if valor not in (None, '') else '—'


def _hora(valor):
    """Fecha UTC (datetime o ISO) → «dd/mm/aaaa hh:mm:ss» en hora oficial del Perú."""
    if valor in (None, ''):
        return '—'
    try:
        fecha = valor if isinstance(valor, datetime) else datetime.fromisoformat(str(valor).replace('Z', '+00:00'))
        return a_hora_peru(fecha).strftime('%d/%m/%Y %H:%M:%S')
    except ValueError:
        return _fmt(valor)


class FichaService:

    @staticmethod
    def generar(asiento_id: int, usuario):
        asiento = AsientoRepository.get_by_id(asiento_id)
        if not asiento:
            return False, "Asiento no encontrado", 404, None
        if not puede_ver_obra(usuario, asiento.obra):
            return False, "No tienes autorización para ver este asiento", 403, None
        if asiento.estado != 'CERRADO' or not asiento.token_verificacion:
            return False, "La ficha solo está disponible para asientos CERRADOS (sellados)", 409, None

        url = url_verificacion(asiento.token_verificacion)
        try:
            documento = json.loads(asiento.documento_sellado) if asiento.documento_sellado else {}
        except ValueError:
            documento = {}

        respuestas = ''.join(
            f"<li><b>{_fmt(r['tipo_respuesta'])}</b> — {_fmt(r['autor'])} ({_hora(r['fecha'])}):<br>"
            f"{_fmt(r['descripcion'])}</li>"
            for r in documento.get('respuestas', [])
        ) or '<li>—</li>'
        incidencias = ''.join(
            f"<li><b>{_fmt(i['tipo_incidencia'])}</b>: {_fmt(i['descripcion'])} "
            f"(impacto: {_fmt(i['impacto_contractual'])})</li>"
            for i in documento.get('incidencias', [])
        ) or '<li>Sin incidencias</li>'
        evidencias = ''.join(
            f"<li>{_fmt(e['archivo'])} — SHA-256 {_fmt(e['sha256'][:16])}…</li>"
            for e in documento.get('evidencias', [])
        ) or '<li>Sin evidencias</li>'

        html = f"""<!DOCTYPE html>
<html lang="es"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Ficha asiento N.º {asiento.numero_correlativo} — {escape(asiento.obra.codigo_contrato)}</title>
<style>
 body{{font-family:Arial,Helvetica,sans-serif;max-width:800px;margin:24px auto;padding:0 12px;color:#222}}
 h1{{font-size:20px;border-bottom:2px solid #1565c0;padding-bottom:6px}}
 table{{border-collapse:collapse;width:100%;margin:12px 0}}
 td{{border:1px solid #bbb;padding:6px 8px;font-size:14px;vertical-align:top}}
 td.k{{background:#f0f4fa;width:32%;font-weight:bold}}
 .qr{{float:right;width:170px;margin:0 0 12px 16px;text-align:center;font-size:11px}}
 .hash{{font-family:monospace;font-size:13px;word-break:break-all}}
 @media (max-width:600px){{
  body{{margin:12px auto}} h1{{font-size:17px}}
  .qr{{float:none;width:200px;margin:0 auto 12px}}
  td{{font-size:13px;padding:5px 6px}} td.k{{width:38%}}
 }}
</style></head><body>
<div class="qr">{qr_svg(url)}<div>Escanee para verificar</div></div>
<h1>SiteLog — Cuaderno de Obra Digital<br>Asiento N.º {asiento.numero_correlativo}</h1>
<table>
<tr><td class="k">Obra</td><td>{_fmt(asiento.obra.codigo_contrato)} — {_fmt(asiento.obra.nombre)}</td></tr>
<tr><td class="k">Tipo</td><td>{_fmt(asiento.tipo)}</td></tr>
<tr><td class="k">Frente</td><td>{_fmt(asiento.frente.nombre_sector if asiento.frente else None)}</td></tr>
<tr><td class="k">Fecha oficial de registro</td><td>{_hora(asiento.fecha_registro)}</td></tr>
<tr><td class="k">Fecha de captura (dispositivo)</td><td>{_hora(asiento.fecha_captura)}</td></tr>
<tr><td class="k">Ubicación de registro</td><td>{asiento.lat_registro:.6f}, {asiento.lon_registro:.6f} (precisión ±{asiento.precision_m:.1f} m)</td></tr>
<tr><td class="k">Autor</td><td>{_fmt(asiento.usuario.nombre if asiento.usuario else None)}</td></tr>
<tr><td class="k">Título</td><td>{_fmt(asiento.titulo)}</td></tr>
<tr><td class="k">Descripción</td><td>{_fmt(asiento.descripcion)}</td></tr>
<tr><td class="k">Cierre</td><td>{_fmt(asiento.tipo_cierre)} — {_hora(asiento.fecha_formalizacion)}</td></tr>
</table>
<h3>Respuestas</h3><ul>{respuestas}</ul>
<h3>Incidencias</h3><ul>{incidencias}</ul>
<h3>Evidencias</h3><ul>{evidencias}</ul>
<table>
<tr><td class="k">Token de verificación</td><td class="hash">{_fmt(asiento.token_verificacion)}</td></tr>
<tr><td class="k">Hash (primeros 16 caracteres)</td><td class="hash">{_fmt((asiento.hash_contenido or '')[:16])}</td></tr>
<tr><td class="k">URL de verificación</td><td class="hash">{_fmt(url)}</td></tr>
</table>
<p style="font-size:11px;color:#555">Fechas y horas en hora oficial del Perú (UTC−5). El sello HMAC protege frente a cambios en la base de datos hechos sin acceso a la
clave del servidor. No equivale a una firma digital con certificado (Ley N.º 27269).</p>
</body></html>"""
        return True, None, 200, html
