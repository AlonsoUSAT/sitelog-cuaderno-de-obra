"""
Reporte imprimible de una obra (sección 4: el Administrador «emite reportes»).

GET /obras/<id>/reporte devuelve un HTML listo para imprimir o guardar como PDF con el estado de la
obra, sus KPIs, los frentes con su geocerca, el registro cronológico de asientos y las incidencias.
Reutiliza los mismos servicios que la API (mismos datos que ven la app y el panel).
"""
from datetime import datetime
from html import escape

from services.incidencia_service import IncidenciaService
from services.obra_service import ObraService
from models.historial_obra import HistorialObra
from utils.tiempo import a_hora_peru, utcnow


def _f(valor):
    return escape(str(valor)) if valor not in (None, '') else '—'


def _fecha(iso):
    """Fecha ISO en UTC (como la guarda el servidor) → «dd/mm/aaaa hh:mm» en hora del Perú."""
    if not iso:
        return '—'
    try:
        fecha = iso if isinstance(iso, datetime) else datetime.fromisoformat(str(iso).replace('Z', '+00:00'))
        return a_hora_peru(fecha).strftime('%d/%m/%Y %H:%M')
    except ValueError:
        return _f(iso)


ETIQUETAS = {'REGISTRADO': 'Registrado', 'OBSERVADO': 'Observado', 'CERRADO': 'Cerrado'}
COLORES = {'REGISTRADO': '#006BBB', 'OBSERVADO': '#F57C00', 'CERRADO': '#2E7D32'}


class ReporteService:

    @staticmethod
    def generar(obra_id: int, usuario):
        ok, msg, status, obra = ObraService.obtener_detalle_obra(obra_id, usuario.id)
        if not ok:
            return False, msg, status, None
        ok, msg, status, asientos = ObraService.listar_asientos_obra(obra_id, usuario.id)
        if not ok:
            return False, msg, status, None
        ok, msg, status, incidencias = IncidenciaService.listar(usuario, id_obra=obra_id)
        if not ok:
            return False, msg, status, None

        r = obra.get('resumen') or {}
        kpis = [
            ('Total de asientos', r.get('total_asientos')), ('Registrados', r.get('registrados')),
            ('Observados', r.get('observados')), ('Cerrados', r.get('cerrados')),
            ('Consultas sin absolver', r.get('consultas_sin_absolver')), ('Plazo vencido', r.get('plazo_vencido')),
            ('Incidencias abiertas', r.get('incidencias_abiertas')),
        ]
        # Tarjetas que pasan a la línea siguiente si no entran: en el celular no se desborda la pantalla.
        celdas_kpi = ''.join(f'<div class="kpi"><div class="n">{_f(v if v is not None else 0)}</div>{escape(t)}</div>'
                             for t, v in kpis)

        frentes = ''.join(
            f"<tr><td>{_f(f.get('nombre_sector'))}</td><td class='num'>{f.get('latitud', 0):.6f}</td>"
            f"<td class='num'>{f.get('longitud', 0):.6f}</td><td class='num'>{f.get('radio_metros', 0):.0f} m</td>"
            f"<td>{'Activo' if f.get('activo', True) else 'Inactivo'}</td></tr>"
            for f in obra.get('frentes') or []
        ) or '<tr><td colspan="5">Sin frentes</td></tr>'

        filas = []
        for a in asientos:
            estado = a.get('estado')
            indicador = ' <span class="venc">Plazo vencido</span>' if a.get('plazo_vencido') else (
                ' <span class="pend">Sin absolver</span>' if a.get('consulta_sin_absolver') else '')
            filas.append(
                f"<tr><td class='num'>{_f(a.get('numero_correlativo'))}</td><td>{_fecha(a.get('fecha_registro'))}</td>"
                f"<td>{_f(a.get('tipo'))}</td><td><b>{_f(a.get('titulo'))}</b><br><small>{_f(a.get('usuario_nombre'))}"
                f" · {_f(a.get('frente_nombre'))}</small></td>"
                f"<td><span style='color:{COLORES.get(estado, '#555')};font-weight:bold'>"
                f"{escape(ETIQUETAS.get(estado, estado or '—'))}</span>{indicador}"
                f"{'<br><small>' + _f(a.get('tipo_cierre')) + '</small>' if a.get('tipo_cierre') else ''}</td>"
                f"<td>{_fecha(a.get('fecha_limite_absolucion'))}</td></tr>"
            )
        asientos_html = ''.join(filas) or '<tr><td colspan="6">La obra aún no tiene asientos</td></tr>'

        numero_de = {a.get('id'): a.get('numero_correlativo') for a in asientos}
        incid_html = ''.join(
            f"<tr><td>{_f(i.get('tipo_incidencia'))}</td><td>{_f(i.get('descripcion'))}<br>"
            f"<small>Impacto: {_f(i.get('impacto_evaluado') or i.get('impacto_contractual'))}"
            f"{' (evaluado por el Supervisor)' if i.get('impacto_evaluado') else ''}</small></td>"
            f"<td>{_f(i.get('estado'))}</td><td class='num'>N.º {_f(numero_de.get(i.get('id_asiento')))}</td>"
            f"<td>{_fecha(i.get('fecha_registro'))}</td><td class='num'>{len(i.get('evidencias') or [])}</td></tr>"
            for i in incidencias
        ) or '<tr><td colspan="6">Sin incidencias</td></tr>'

        # Cambios de estado de la obra con su motivo (lo que el Administrador escribe en «Cambiar estado»).
        cambios = (HistorialObra.query.filter_by(id_obra=obra_id)
                   .order_by(HistorialObra.fecha, HistorialObra.id).all())
        historial_html = ''.join(
            f"<tr><td class='num'>{_fecha(h.fecha)}</td><td>{_f(h.estado_anterior)} → <b>{_f(h.estado_nuevo)}</b></td>"
            f"<td>{_f(h.comentario)}</td><td>{_f(h.usuario.nombre if h.usuario else None)}</td></tr>"
            for h in cambios
        ) or '<tr><td colspan="4">Sin cambios de estado: la obra sigue «En ejecución» desde su registro</td></tr>'

        html = f"""<!DOCTYPE html>
<html lang="es"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Reporte {_f(obra.get('codigo_contrato'))} — SiteLog</title>
<style>
 body{{font-family:Arial,Helvetica,sans-serif;max-width:1000px;margin:24px auto;padding:0 16px;color:#222;font-size:13px}}
 h1{{font-size:20px;border-bottom:2px solid #006BBB;padding-bottom:6px;margin-bottom:4px}}
 h2{{font-size:15px;color:#004C8C;margin:22px 0 6px}}
 .meta{{color:#555;margin:0 0 12px}}
 table{{border-collapse:collapse;width:100%;margin:6px 0}}
 th,td{{border:1px solid #c9d3de;padding:5px 7px;vertical-align:top;text-align:left}}
 th{{background:#004C8C;color:#fff;font-size:12px}}
 tr:nth-child(even) td{{background:#f4f7fb}}
 .kpis{{display:flex;flex-wrap:wrap;gap:6px;margin:6px 0}}
 .kpi{{flex:1 1 110px;text-align:center;background:#f0f4fa;border:1px solid #c9d3de;padding:6px 4px;font-size:12px}}
 .kpi .n{{font-size:20px;font-weight:bold;color:#004C8C}}
 .tabla{{overflow-x:auto}}
 .num{{white-space:nowrap;font-family:monospace}}
 .venc{{background:#C62828;color:#fff;border-radius:8px;padding:0 6px;font-size:11px}}
 .pend{{color:#F57C00;font-size:11px;font-weight:bold}}
 small{{color:#666}}
 @media print{{body{{margin:0;max-width:none}} h2{{page-break-after:avoid}} tr{{page-break-inside:avoid}}}}
</style></head><body>
<h1>Reporte de obra — {_f(obra.get('codigo_contrato'))}</h1>
<p class="meta">{_f(obra.get('nombre'))}<br>
Estado: <b>{_f(obra.get('estado'))}</b> · Residente: {_f(obra.get('residente_nombre'))} ·
Supervisor: {_f(obra.get('supervisor_nombre'))} · Plazo de absolución: {_f(obra.get('plazo_absolucion_dias'))} días<br>
Generado el {_fecha(utcnow())} (hora del Perú) por {_f(usuario.nombre)}{'' if usuario.rol in (usuario.nombre or '') else ' (' + _f(usuario.rol) + ')'}</p>

<h2>Indicadores</h2>
<div class="kpis">{celdas_kpi}</div>

<h2>Frentes y geocercas</h2>
<table><tr><th>Frente</th><th>Latitud</th><th>Longitud</th><th>Radio</th><th>Estado</th></tr>{frentes}</table>

<h2>Registro cronológico de asientos</h2>
<table><tr><th>N.º</th><th>Registro</th><th>Tipo</th><th>Asiento</th><th>Estado</th><th>Límite de absolución</th></tr>
{asientos_html}</table>

<h2>Historial de estados de la obra</h2>
<div class="tabla"><table><tr><th>Fecha</th><th>Cambio</th><th>Motivo</th><th>Registrado por</th></tr>
{historial_html}</table></div>

<h2>Incidencias técnicas</h2>
<table><tr><th>Tipo</th><th>Descripción</th><th>Estado</th><th>Asiento</th><th>Fecha</th><th>Fotos</th></tr>
{incid_html}</table>

<p style="font-size:11px;color:#555;margin-top:18px">Reporte generado por SiteLog a partir de los datos oficiales del
servidor. Fechas y horas en hora oficial del Perú (UTC−5). Cada asiento cerrado puede verificarse con el QR
de su ficha.</p>
</body></html>"""
        return True, None, 200, html
