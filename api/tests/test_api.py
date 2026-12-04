"""
Pruebas automatizadas de la API SiteLog v2 (SQLite en memoria).

Ejecutar:  python -m pytest -q
Nota: los triggers de MySQL no existen en SQLite; su efecto se prueba contra MySQL con
sql/triggers.sql. Aquí se prueba toda la lógica de negocio de la API (estados, geocerca,
correlativo, idempotencia, sello HMAC y verificación).
"""
import io
import struct
import uuid
import zlib
from datetime import datetime, timedelta, timezone

import pytest
from sqlalchemy import text

from app import create_app
from database import db
from models.notificacion import NotificacionLog
from models import Usuario, Obra, FrenteObra, AsientoCuaderno
from utils.geo import distancia_metros, validar_geocerca

LAT0, LON0 = -6.77100, -79.84050  # centro del frente de pruebas


def png_bytes():
    def chunk(t, d):
        c = struct.pack('>I', len(d)) + t + d
        return c + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    fila = b'\x00' + bytes([10, 20, 30]) * 8
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 8, 8, 8, 2, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(fila * 8)) + chunk(b'IEND', b''))


def offset_lat(metros):
    """Desplaza `metros` hacia el norte desde el centro (1° de latitud ≈ 111 195 m)."""
    return LAT0 + metros / 111195.0


@pytest.fixture()
def app(tmp_path):
    app = create_app('testing')
    app.config['UPLOAD_FOLDER'] = str(tmp_path / 'uploads')
    with app.app_context():
        db.create_all()
        admin = Usuario(nombre='Admin', correo='admin@t.pe', rol='Administrador'); admin.set_password('x')
        res = Usuario(nombre='Residente', correo='res@t.pe', rol='Residente'); res.set_password('x')
        sup = Usuario(nombre='Supervisor', correo='sup@t.pe', rol='Supervisor'); sup.set_password('x')
        otro = Usuario(nombre='Otro Residente', correo='otro@t.pe', rol='Residente'); otro.set_password('x')
        db.session.add_all([admin, res, sup, otro])
        db.session.flush()
        obra = Obra(codigo_contrato='T-01', nombre='Obra de prueba', lat_referencia=LAT0, lon_referencia=LON0,
                    plazo_absolucion_dias=7, id_residente=res.id, id_supervisor=sup.id)
        db.session.add(obra)
        db.session.flush()
        db.session.add(FrenteObra(id_obra=obra.id, nombre_sector='Frente 1', latitud=LAT0, longitud=LON0,
                                  radio_metros=50.0))
        db.session.commit()
        yield app
        db.session.remove()
        db.drop_all()


@pytest.fixture()
def client(app):
    return app.test_client()


def login(client, correo):
    r = client.post('/auth/login', json={'correo': correo, 'password': 'x'})
    assert r.status_code == 200, r.get_json()
    return {'Authorization': f"Bearer {r.get_json()['data']['token']}"}


@pytest.fixture()
def h(client):
    return {
        'res': login(client, 'res@t.pe'),
        'sup': login(client, 'sup@t.pe'),
        'admin': login(client, 'admin@t.pe'),
        'otro': login(client, 'otro@t.pe'),
    }


def payload(**kw):
    ahora = datetime.now(timezone.utc)
    base = {
        'uuid_operacion': str(uuid.uuid4()), 'id_obra': 1, 'id_frente': 1, 'tipo': 'Consulta',
        'titulo': 'Consulta de prueba', 'descripcion': 'Descripción de la consulta de prueba',
        'lat_registro': LAT0, 'lon_registro': LON0, 'precision_m': 8.0,
        'fecha_captura': ahora.isoformat(), 'timestamp_ubicacion': ahora.isoformat(), 'es_mock': False,
    }
    base.update(kw)
    return base


def registrar(client, headers, **kw):
    return client.post('/asientos', json=payload(**kw), headers=headers)


# ---------------------------------------------------------------- autenticación
def test_login_ok_y_credenciales_invalidas(client, h):
    assert client.post('/auth/login', json={'correo': 'res@t.pe', 'password': 'mal'}).status_code == 401
    assert client.get('/obras').status_code == 401
    r = client.get('/obras', headers=h['res'])
    assert r.status_code == 200 and len(r.get_json()['data']) == 1


def test_fcm_token_registro_y_desasociacion(client, h, app):
    assert client.post('/auth/fcm-token', json={'fcm_token': 'abc'}, headers=h['res']).status_code == 200
    with app.app_context():
        assert Usuario.query.filter_by(correo='res@t.pe').first().fcm_token == 'abc'
    assert client.delete('/auth/fcm-token', headers=h['res']).status_code == 200
    with app.app_context():
        assert Usuario.query.filter_by(correo='res@t.pe').first().fcm_token is None


# ----------------------------------------------------- registro, correlativo, idempotencia
def test_registro_correlativo_e_idempotencia(client, h):
    p1 = payload()
    r1 = client.post('/asientos', json=p1, headers=h['res'])
    assert r1.status_code == 201
    a1 = r1.get_json()['data']
    assert a1['numero_correlativo'] == 1 and a1['estado'] == 'REGISTRADO'
    assert a1['fecha_limite_absolucion'] is not None          # Consulta abre plazo

    # reintento con el mismo uuid_operacion -> 200 y el MISMO asiento, sin consumir correlativo
    r1b = client.post('/asientos', json=p1, headers=h['res'])
    assert r1b.status_code == 200 and r1b.get_json()['data']['id'] == a1['id']

    r2 = registrar(client, h['res'], titulo='Segunda')
    assert r2.status_code == 201 and r2.get_json()['data']['numero_correlativo'] == 2


def test_validaciones_de_campos_y_roles(client, h):
    assert registrar(client, h['res'], tipo='Instrucción').status_code == 403   # Residente no redacta Instrucción
    assert registrar(client, h['sup'], tipo='Consulta').status_code == 403      # Supervisor solo Instrucción
    assert registrar(client, h['admin']).status_code == 403
    assert registrar(client, h['otro']).status_code == 403                       # no asignado a la obra
    assert registrar(client, h['res'], tipo='Otra cosa').status_code == 422
    assert registrar(client, h['res'], titulo='').status_code == 422
    assert registrar(client, h['res'], id_frente=999).status_code == 422
    assert registrar(client, h['res'], id_obra=999).status_code == 404
    assert client.post('/asientos', data='no es json', headers=h['res']).status_code == 400
    r = registrar(client, h['sup'], tipo='Instrucción')
    assert r.status_code == 201 and r.get_json()['data']['fecha_limite_absolucion'] is None


# ------------------------------------------------------------------------ geocerca
@pytest.mark.parametrize('d,a,codigo_http', [
    (30, 12, 201),   # d + a = 42 <= 50 -> válido
    (30, 25, 422),   # 55 > 50 -> precisión insuficiente
    (10, 60, 422),   # la incertidumbre supera el radio
    (65, 5, 422),    # fuera de la geocerca
])
def test_geocerca_ejemplos(client, h, d, a, codigo_http):
    r = registrar(client, h['res'], lat_registro=offset_lat(d), precision_m=float(a))
    assert r.status_code == codigo_http, r.get_json()


def test_geocerca_rechaza_mock_y_lectura_antigua(client, h):
    r = registrar(client, h['res'], es_mock=True)
    assert r.status_code == 422 and r.get_json()['codigo'] == 'UBICACION_SIMULADA'
    vieja = (datetime.now(timezone.utc) - timedelta(seconds=120)).isoformat()
    r = registrar(client, h['res'], timestamp_ubicacion=vieja)
    assert r.status_code == 422 and r.get_json()['codigo'] == 'LECTURA_ANTIGUA'


def test_distancia_haversine_y_regla():
    assert distancia_metros(LAT0, LON0, LAT0, LON0) == pytest.approx(0, abs=1e-6)
    assert distancia_metros(LAT0, LON0, offset_lat(100), LON0) == pytest.approx(100, abs=0.5)

    class F: radio_metros = 50.0; latitud = LAT0; longitud = LON0; nombre_sector = 'F'
    assert validar_geocerca(offset_lat(30), LON0, 12, F())[0] is True
    assert validar_geocerca(offset_lat(30), LON0, 25, F())[1] == 'PRECISION_INSUFICIENTE'
    assert validar_geocerca(offset_lat(65), LON0, 5, F())[1] == 'FUERA_DE_GEOCERCA'


# -------------------------------------------------- máquina de estados y sello
def test_ciclo_observar_subsanar_absolver_y_verificar(client, h):
    a = registrar(client, h['res']).get_json()['data']
    aid = a['id']

    # transiciones prohibidas o sin permiso
    assert client.post(f'/asientos/{aid}/observar', json={}, headers=h['sup']).status_code == 422   # sin comentario
    assert client.post(f'/asientos/{aid}/observar', json={'comentario': 'x'}, headers=h['res']).status_code == 403
    assert client.post(f'/asientos/{aid}/conformidad', json={}, headers=h['sup']).status_code == 409  # Consulta no usa conformidad
    assert client.post(f'/asientos/{aid}/absolver', json={}, headers=h['sup']).status_code == 422     # respuesta vacía

    r = client.post(f'/asientos/{aid}/observar', json={'comentario': 'Falta sustento'}, headers=h['sup'])
    assert r.status_code == 200 and r.get_json()['data']['estado'] == 'OBSERVADO'
    assert client.post(f'/asientos/{aid}/observar', json={'comentario': 'otra'}, headers=h['sup']).status_code == 409

    # OBSERVADO -> CERRADO exige un asiento de subsanación
    assert client.post(f'/asientos/{aid}/absolver', json={'descripcion': 'Absuelto con sustento'}, headers=h['sup']).status_code == 409
    sub = registrar(client, h['res'], tipo='Notificación', titulo='Subsanación', id_asiento_referencia=aid)
    assert sub.status_code == 201 and sub.get_json()['data']['id_asiento_referencia'] == aid

    r = client.post(f'/asientos/{aid}/absolver', json={'descripcion': 'Absuelto con sustento'}, headers=h['sup'])
    assert r.status_code == 200, r.get_json()
    cerrado = r.get_json()['data']
    assert cerrado['estado'] == 'CERRADO' and cerrado['tipo_cierre'] == 'ABSOLUCION'
    token = cerrado['token_verificacion']
    assert token and len(cerrado['hash_contenido']) == 64

    # CERRADO es final
    assert client.post(f'/asientos/{aid}/absolver', json={'descripcion': 'Otra respuesta formal'}, headers=h['sup']).status_code == 409
    assert client.post(f'/asientos/{aid}/observar', json={'comentario': 'x'}, headers=h['sup']).status_code == 409

    # historial: REGISTRADO, OBSERVADO, CERRADO
    hist = client.get(f'/asientos/{aid}/historial', headers=h['res']).get_json()['data']
    assert [x['estado_nuevo'] for x in hist] == ['REGISTRADO', 'OBSERVADO', 'CERRADO']

    # verificación pública
    v = client.get(f'/verificar/{token}')
    assert v.status_code == 200 and v.get_json()['data']['resultado'] == 'VÁLIDO'
    assert v.get_json()['data']['version_sellada']['numero_correlativo'] == 1
    assert client.get('/verificar/token-inexistente').get_json()['codigo'] == 'NO_ENCONTRADO'
    assert client.get('/verificar/token-inexistente').status_code == 404


def test_conformidad_por_contraparte(client, h):
    notif = registrar(client, h['res'], tipo='Notificación').get_json()['data']['id']
    instr = registrar(client, h['sup'], tipo='Instrucción').get_json()['data']['id']

    assert client.post(f'/asientos/{notif}/conformidad', json={}, headers=h['res']).status_code == 403
    assert client.post(f'/asientos/{instr}/conformidad', json={}, headers=h['sup']).status_code == 403
    assert client.post(f'/asientos/{notif}/conformidad', json={}, headers=h['admin']).status_code == 403

    r = client.post(f'/asientos/{notif}/conformidad', json={}, headers=h['sup'])
    assert r.status_code == 200 and r.get_json()['data']['tipo_cierre'] == 'CONFORMIDAD'
    r = client.post(f'/asientos/{instr}/conformidad', json={'comentario': 'Enterado'}, headers=h['res'])
    assert r.status_code == 200 and r.get_json()['data']['estado'] == 'CERRADO'
    # absolver una Instrucción REGISTRADA no es una transición válida
    otra = registrar(client, h['sup'], tipo='Instrucción').get_json()['data']['id']
    assert client.post(f'/asientos/{otra}/absolver', json={'descripcion': 'Respuesta formal'}, headers=h['sup']).status_code == 409


def test_alteracion_en_bd_se_detecta(client, h, app):
    aid = registrar(client, h['res'], tipo='Notificación').get_json()['data']['id']
    token = client.post(f'/asientos/{aid}/conformidad', json={}, headers=h['sup']).get_json()['data']['token_verificacion']
    assert client.get(f'/verificar/{token}').get_json()['data']['resultado'] == 'VÁLIDO'

    with app.app_context():   # alteración directa en la base de datos
        db.session.execute(text("UPDATE asientos_cuaderno SET descripcion = 'TEXTO ADULTERADO' WHERE id = :i"), {'i': aid})
        db.session.commit()
    v = client.get(f'/verificar/{token}').get_json()['data']
    assert v['resultado'] == 'ALTERADO' and v['hash_coincide'] is False

    # cambiar también el hash guardado no sirve: sin la clave no se puede recalcular el sello HMAC
    with app.app_context():
        asiento = db.session.get(AsientoCuaderno, aid)
        from services.sello_service import SelloService
        nuevo_hash = SelloService.calcular_hash(SelloService.serializar(SelloService.documento_canonico(asiento)))
        db.session.execute(text("UPDATE asientos_cuaderno SET hash_contenido = :h, documento_sellado = '{}' WHERE id = :i"),
                           {'h': nuevo_hash, 'i': aid})
        db.session.commit()
    v = client.get(f'/verificar/{token}').get_json()['data']
    assert v['resultado'] == 'ALTERADO' and v['sello_coincide'] is False


def test_alterar_una_foto_u_otra_tabla_tambien_se_detecta(client, h, app):
    aid = registrar(client, h['res']).get_json()['data']['id']
    data = {'tipo': 'Vicio oculto', 'descripcion': 'Grieta en la losa del eje B', 'fotos': (io.BytesIO(png_bytes()), 'f.png')}
    assert client.post(f'/asientos/{aid}/incidencias', data=data, headers=h['res'],
                       content_type='multipart/form-data').status_code == 201
    token = client.post(f'/asientos/{aid}/absolver', json={'descripcion': 'Absuelto con sustento'}, headers=h['sup']).get_json()['data']['token_verificacion']
    assert client.get(f'/verificar/{token}').get_json()['data']['resultado'] == 'VÁLIDO'
    with app.app_context():
        db.session.execute(text("UPDATE evidencias SET hash_sha256 = 'f' || substr(hash_sha256, 2)"))
        db.session.commit()
    assert client.get(f'/verificar/{token}').get_json()['data']['resultado'] == 'ALTERADO'


# --------------------------------------------------------------------- incidencias
def test_incidencias_foto_idempotencia_y_estados(client, h, app):
    aid = registrar(client, h['res']).get_json()['data']['id']
    uid = str(uuid.uuid4())
    form = lambda: {'tipo': 'Vicio oculto', 'descripcion': 'Napa freática en la zanja', 'uuid_operacion': uid,
                    'impacto_contractual': 'Bombeo', 'fotos': (io.BytesIO(png_bytes()), 'foto.png')}
    r = client.post(f'/asientos/{aid}/incidencias', data=form(), headers=h['res'], content_type='multipart/form-data')
    assert r.status_code == 201, r.get_json()
    inc = r.get_json()['data']
    assert inc['estado'] == 'ABIERTA' and len(inc['evidencias']) == 1
    import hashlib
    assert inc['evidencias'][0]['hash_sha256'] == hashlib.sha256(png_bytes()).hexdigest()

    # reintento idempotente
    r2 = client.post(f'/asientos/{aid}/incidencias', data=form(), headers=h['res'], content_type='multipart/form-data')
    assert r2.status_code == 200 and r2.get_json()['data']['id'] == inc['id']

    # validaciones
    assert client.post(f'/asientos/{aid}/incidencias', json={'tipo': 'Inventado', 'descripcion': 'Descripción válida'}, headers=h['res']).status_code == 422
    assert client.post(f'/asientos/{aid}/incidencias', json={'tipo': 'Otro', 'descripcion': ''}, headers=h['res']).status_code == 422
    falsa = {'tipo': 'Otro', 'descripcion': 'Foto falsa de prueba', 'fotos': (io.BytesIO(b'no soy una imagen'), 'x.png')}
    assert client.post(f'/asientos/{aid}/incidencias', data=falsa, headers=h['res'], content_type='multipart/form-data').status_code == 422
    assert client.post(f'/asientos/{aid}/incidencias', json={'tipo': 'Otro', 'descripcion': 'x'}, headers=h['sup']).status_code == 403

    # ciclo propio de la incidencia (Supervisor)
    iid = inc['id']
    assert client.put(f'/incidencias/{iid}/estado', json={'estado': 'RESUELTA'}, headers=h['sup']).status_code == 409
    assert client.put(f'/incidencias/{iid}/estado', json={'estado': 'EN_ATENCION'}, headers=h['sup']).status_code == 200
    assert client.put(f'/incidencias/{iid}/estado', json={'estado': 'EN_ATENCION'}, headers=h['res']).status_code == 403
    assert client.put(f'/incidencias/{iid}/estado', json={'estado': 'RESUELTA'}, headers=h['sup']).status_code == 200
    assert client.put(f'/incidencias/{iid}/estado', json={'estado': 'ABIERTA'}, headers=h['sup']).status_code == 409
    assert len(client.get(f'/incidencias?id_asiento={aid}', headers=h['sup']).get_json()['data']) == 1
    assert client.get(f'/incidencias/evidencias/{inc["evidencias"][0]["id"]}/archivo', headers=h['res']).status_code == 200

    # no se admiten incidencias en un asiento CERRADO
    client.post(f'/asientos/{aid}/absolver', json={'descripcion': 'Absuelto con sustento'}, headers=h['sup'])
    r = client.post(f'/asientos/{aid}/incidencias', json={'tipo': 'Otro', 'descripcion': 'Incidencia reportada tarde'}, headers=h['res'])
    assert r.status_code == 409


# ------------------------------------------------------------ obras, ficha, kpis
def test_obras_frentes_asignacion_y_filtros(client, h):
    assert len(client.get('/obras/1/frentes', headers=h['res']).get_json()['data']) == 1
    assert client.get('/obras/1', headers=h['otro']).status_code == 403
    assert client.get('/obras/1', headers=h['admin']).status_code == 200
    assert client.put('/obras/1/asignacion', json={'id_residente': 4}, headers=h['res']).status_code == 403
    assert client.put('/obras/1/asignacion', json={'id_residente': 3}, headers=h['admin']).status_code == 422  # 3 es Supervisor
    assert client.put('/obras/1/asignacion', json={'id_residente': 4}, headers=h['admin']).status_code == 200
    # ya no es el residente asignado: ve su obra anterior en solo lectura, pero no registra en ella
    assert client.get('/obras/1/asientos', headers=h['res']).status_code == 200
    assert registrar(client, h['res']).status_code == 403

    client.put('/obras/1/asignacion', json={'id_residente': 2}, headers=h['admin'])
    registrar(client, h['res'])
    registrar(client, h['res'], tipo='Notificación')
    r = client.get('/obras/1/asientos?tipo=Consulta', headers=h['res']).get_json()
    assert len(r['data']) == 1
    assert client.get('/obras/1/asientos?estado=BORRADOR', headers=h['res']).status_code == 422
    assert client.get('/obras/1/asientos?plazo_vencido=true', headers=h['res']).get_json()['data'] == []
    resumen = client.get('/obras/1', headers=h['res']).get_json()['data']['resumen']
    assert resumen['registrados'] == 2 and resumen['consultas_sin_absolver'] == 1


def test_reporte_de_obra_para_supervisor_y_administrador(client, h):
    """Sección 4: el Administrador emite reportes. HTML imprimible con KPIs, frentes, asientos e incidencias."""
    assert client.get('/obras/1/reporte', headers=h['res']).status_code == 403
    assert client.get('/obras/999/reporte', headers=h['admin']).status_code == 404
    for rol in ('sup', 'admin'):
        r = client.get('/obras/1/reporte', headers=h[rol])
        assert r.status_code == 200 and r.mimetype == 'text/html'
        html = r.get_data(as_text=True)
        for texto in ('Reporte de obra', 'Indicadores', 'Frentes y geocercas',
                      'Registro cronológico de asientos', 'Historial de estados de la obra', 'Incidencias técnicas',
                      'hora del Perú'):
            assert texto in html
        assert '(UTC)' not in html                       # las horas van en hora oficial del Perú
        assert 'class="kpis"' in html and '<table class="kpis"' not in html   # tarjetas que no desbordan


def test_absolver_observado_sin_subsanacion_explica_el_motivo(client, h):
    a = registrar(client, h['res']).get_json()['data']
    client.post(f"/asientos/{a['id']}/observar", json={'comentario': 'Falta sustento'}, headers=h['sup'])
    r = client.post(f"/asientos/{a['id']}/absolver", json={'descripcion': 'Absuelta'}, headers=h['sup'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'SIN_SUBSANACION'
    assert 'todavía no registra la subsanación' in r.get_json()['message']


def test_supervisor_evalua_el_impacto_al_resolver_la_incidencia(client, h):
    a = registrar(client, h['res']).get_json()['data']
    inc = client.post(f"/asientos/{a['id']}/incidencias", data={'tipo_incidencia': 'Clima adverso',
                      'descripcion': 'Lluvia intensa'}, headers=h['res']).get_json()['data']
    assert inc['impacto_contractual'] == 'Por evaluar'
    client.put(f"/incidencias/{inc['id']}/estado", json={'estado': 'EN_ATENCION'}, headers=h['sup'])
    r = client.put(f"/incidencias/{inc['id']}/estado",
                   json={'estado': 'RESUELTA', 'impacto_contractual': 'Ampliación de plazo de 2 días'},
                   headers=h['sup'])
    assert r.status_code == 200
    data = r.get_json()['data']
    assert data['impacto_evaluado'] == 'Ampliación de plazo de 2 días'
    assert data['impacto_contractual'] == 'Por evaluar'      # lo reportado por el Residente no cambia


def test_reporte_incluye_historial_de_estados_en_hora_del_peru(client, h, app):
    client.put('/obras/1/estado', json={'estado': 'Paralizada', 'comentario': 'Lluvias intensas'}, headers=h['admin'])
    html = client.get('/obras/1/reporte', headers=h['admin']).get_data(as_text=True)
    assert 'Lluvias intensas' in html and 'Paralizada' in html
    from datetime import datetime
    from utils.tiempo import a_hora_peru
    assert a_hora_peru(datetime(2026, 11, 19, 16, 14)).strftime('%H:%M') == '11:14'    # UTC−5


def test_ficha_solo_para_cerrados_y_contiene_qr(client, h):
    aid = registrar(client, h['res'], tipo='Notificación').get_json()['data']['id']
    assert client.get(f'/asientos/{aid}/ficha', headers=h['res']).status_code == 409
    token = client.post(f'/asientos/{aid}/conformidad', json={}, headers=h['sup']).get_json()['data']['token_verificacion']
    r = client.get(f'/asientos/{aid}/ficha', headers=h['res'])
    assert r.status_code == 200 and r.mimetype == 'text/html'
    html = r.get_data(as_text=True)
    assert token in html and '<svg' in html and '/verificar/' in html
    assert '(UTC)' not in html and 'hora oficial del Perú' in html     # horas en hora del Perú
    assert 'name="viewport"' in html                                   # legible en el celular


def test_qr_de_la_ficha_usa_la_ip_de_la_red(client, h, app):
    """Con PANEL_BASE_URL en localhost, si la app entra por la IP de la PC (WiFi) el QR usa esa IP."""
    aid = registrar(client, h['res'], tipo='Notificación').get_json()['data']['id']
    token = client.post(f'/asientos/{aid}/conformidad', json={}, headers=h['sup']).get_json()['data']['token_verificacion']
    app.config['PANEL_BASE_URL'] = 'http://localhost:8080'
    html = client.get(f'/asientos/{aid}/ficha', headers=h['res'],
                      base_url='http://192.168.1.50:5000').get_data(as_text=True)
    assert f'http://192.168.1.50:8080/verificar/{token}' in html
    html = client.get(f'/asientos/{aid}/ficha', headers=h['res']).get_data(as_text=True)   # por USB: localhost
    assert f'http://localhost:8080/verificar/{token}' in html
    app.config['PANEL_BASE_URL'] = 'https://sitelog.ejemplo.pe'                         # URL pública: se respeta
    html = client.get(f'/asientos/{aid}/ficha', headers=h['res'],
                      base_url='http://192.168.1.50:5000').get_data(as_text=True)
    assert f'https://sitelog.ejemplo.pe/verificar/{token}' in html


def test_kpis_y_roles(client, h):
    registrar(client, h['res'])
    assert client.get('/supervision/kpis-contractuales', headers=h['res']).status_code == 403
    k = client.get('/supervision/kpis-contractuales', headers=h['sup']).get_json()['data']
    assert k['asientos_registrados'] == 1 and k['consultas_sin_absolver'] == 1
    assert 'fcm_token' not in client.get('/usuarios/residentes', headers=h['sup']).get_json()['data'][0]
    # Supervisores disponibles para la asignación de obras: solo el Administrador.
    assert client.get('/usuarios/supervisores', headers=h['sup']).status_code == 403
    sups = client.get('/usuarios/supervisores', headers=h['admin']).get_json()['data']
    assert sups and all(s['rol'] == 'Supervisor' for s in sups) and all('fcm_token' not in s for s in sups)


def test_avisos_de_plazo_automaticos_sin_repetir(app):
    """Módulo 8: aviso FCM de plazo vencido o por vencer; no se repite el mismo aviso el mismo día."""
    from scripts.seed import sembrar_datos
    from services.notificacion_service import enviar_avisos_de_plazo, EVENTO_PLAZO_VENCIDO
    with app.app_context():
        sembrar_datos()                                  # incluye asientos con plazo vencido
        assert enviar_avisos_de_plazo() >= 1
        assert NotificacionLog.query.filter_by(tipo=EVENTO_PLAZO_VENCIDO).count() >= 1
        assert enviar_avisos_de_plazo() == 0             # mismo día: no se duplica


def test_semilla_de_demostracion(app):
    from scripts.seed import sembrar_datos
    from services.sello_service import SelloService
    with app.app_context():
        assert Usuario.query.count() == 4          # 4 de la fixture
        assert sembrar_datos() is True
        assert sembrar_datos() is False            # idempotente
        assert FrenteObra.query.filter(FrenteObra.id > 1).count() == 8
        tipos = {a.tipo for a in AsientoCuaderno.query.all()}
        assert tipos == {'Consulta', 'Notificación', 'Instrucción', 'Solicitud de modificación'}
        estados = {a.estado for a in AsientoCuaderno.query.all()}
        assert estados == {'REGISTRADO', 'OBSERVADO', 'CERRADO'}
        assert any(a.plazo_vencido for a in AsientoCuaderno.query.all())
        cerrados = AsientoCuaderno.query.filter_by(estado='CERRADO').all()
        assert len(cerrados) >= 2
        for a in cerrados:
            assert SelloService.verificar(a)['resultado'] == 'VÁLIDO'
        assert AsientoCuaderno.query.filter(AsientoCuaderno.id_asiento_referencia.isnot(None)).count() == 1


def test_errores_http_en_json(client, h):
    r = client.get('/no-existe')
    assert r.status_code == 404 and r.get_json()['status'] is False
    assert client.delete('/asientos').status_code == 405
    assert client.get('/api/health').get_json()['data']['version'] == '2.0.0'


def test_coordenadas_son_double_en_mysql():
    """
    Regresión: con FLOAT (precisión simple) MySQL devuelve 6 cifras significativas
    (-79.84047 → -79.8405); el documento reconstruido no coincide con el sellado y todo asiento
    cerrado se verifica como ALTERADO. Las coordenadas, precisión y radio deben ser DOUBLE.
    """
    from sqlalchemy.dialects import mysql
    from sqlalchemy.schema import CreateTable
    columnas = {
        AsientoCuaderno: ('lat_registro', 'lon_registro', 'precision_m'),
        FrenteObra: ('latitud', 'longitud', 'radio_metros'),
        Obra: ('lat_referencia', 'lon_referencia'),
    }
    for modelo, nombres in columnas.items():
        ddl = str(CreateTable(modelo.__table__).compile(dialect=mysql.dialect()))
        for nombre in nombres:
            linea = next(l for l in ddl.splitlines() if l.strip().startswith(nombre + ' '))
            assert 'DOUBLE' in linea, f'{modelo.__tablename__}.{nombre} debe ser DOUBLE: {linea.strip()}'



# ------------------------------------------------------------ formato único de respuesta
CLAVES_EXITO = {'status', 'message', 'data'}
CLAVES_ERROR = {'status', 'message', 'codigo', 'data'}


def test_login_no_repite_datos(client):
    """Regresión: el token y los datos del usuario aparecen una sola vez."""
    body = client.post('/auth/login', json={'correo': 'sup@t.pe', 'password': 'x'}).get_json()
    assert set(body) == CLAVES_EXITO
    assert set(body['data']) == {'token', 'usuario'}
    assert 'token' not in body['data']['usuario']
    assert set(body['data']['usuario']) == {'id', 'nombre', 'correo', 'rol', 'colegiatura'}


def test_todas_las_respuestas_tienen_el_mismo_formato(app, client, h):
    """Toda respuesta JSON tiene exactamente status, message y data (+ codigo si es error)."""
    aid = registrar(client, h['res']).get_json()['data']['id']
    token = client.post(f'/asientos/{aid}/absolver', json={'descripcion': 'Absuelto con sustento'},
                        headers=h['sup']).get_json()['data']['token_verificacion']
    exitos = [
        client.get('/', headers={}),
        client.get('/api/health'),
        client.get('/obras', headers=h['sup']),
        client.get('/obras/1', headers=h['sup']),
        client.get('/obras/1/frentes', headers=h['sup']),
        client.get('/obras/1/asientos', headers=h['sup']),
        client.get(f'/asientos/{aid}', headers=h['sup']),
        client.get(f'/asientos/{aid}/historial', headers=h['sup']),
        client.get('/incidencias', headers=h['sup']),
        client.get('/supervision/kpis-contractuales', headers=h['sup']),
        client.get('/usuarios/residentes', headers=h['sup']),
        client.get(f'/verificar/{token}'),
        client.post('/auth/fcm-token', json={'fcm_token': 'abc'}, headers=h['sup']),
        client.delete('/auth/fcm-token', headers=h['sup']),
    ]
    for r in exitos:
        body = r.get_json()
        assert r.status_code < 300 and set(body) == CLAVES_EXITO, (r.request.path, body)
        assert body['status'] is True and isinstance(body['message'], str) and body['message']

    errores = [
        client.post('/auth/login', json={'correo': 'sup@t.pe', 'password': 'mal'}),       # 401
        client.get('/obras'),                                                              # 401 sin token
        client.get('/supervision/kpis-contractuales', headers=h['res']),                   # 403
        client.get('/asientos/9999', headers=h['sup']),                                    # 404
        client.post(f'/asientos/{aid}/observar', json={'comentario': 'x'}, headers=h['sup']),  # 409
        client.post('/auth/fcm-token', json={}, headers=h['sup']),                         # 422
        client.get('/verificar/no-existe'),                                                # 404 NO_ENCONTRADO
        client.get('/no-existe'),                                                          # 404
    ]
    for r in errores:
        body = r.get_json()
        assert r.status_code >= 400 and set(body) == CLAVES_ERROR, (r.request.path, body)
        assert body['status'] is False and body['data'] is None and body['codigo']


def test_codigos_de_error_especificos(client, h):
    assert client.get('/obras').get_json()['codigo'] == 'TOKEN_FALTANTE'
    assert client.get('/obras', headers={'Authorization': 'Bearer basura'}).get_json()['codigo'] == 'TOKEN_INVALIDO'
    assert client.get('/supervision/kpis-contractuales', headers=h['res']).get_json()['codigo'] == 'PROHIBIDO'
    lejos = registrar(client, h['res'], lat_registro=offset_lat(500))
    assert lejos.status_code == 422 and lejos.get_json()['codigo'] == 'FUERA_DE_GEOCERCA'


# ------------------------------------- obras: alta, frentes y una obra a la vez por persona
def _nueva_obra(**kw):
    base = {'codigo_contrato': 'OBRA-T-02', 'nombre': 'Obra nueva', 'lat_referencia': LAT0, 'lon_referencia': LON0,
            'plazo_absolucion_dias': 5, 'estado': 'En ejecución'}
    base.update(kw)
    return base


def _supervisor_libre(app):
    with app.app_context():
        s2 = Usuario(nombre='Supervisor 2', correo='sup2@t.pe', rol='Supervisor'); s2.set_password('x')
        db.session.add(s2); db.session.commit()
        return s2.id


def test_admin_crea_obra_con_responsables_y_solo_la_ve_su_residente(app, client, h):
    sup2 = _supervisor_libre(app)
    r = client.post('/obras', json=_nueva_obra(id_residente=4, id_supervisor=sup2), headers=h['admin'])
    assert r.status_code == 201, r.get_json()
    obra = r.get_json()['data']
    assert obra['codigo_contrato'] == 'OBRA-T-02' and obra['residente_nombre'] == 'Otro Residente'
    assert obra['administrador_nombre'] == 'Admin' and obra['ultimo_correlativo'] == 0

    # «otro» solo ve su obra nueva; «res» sigue viendo solo la suya
    ve_otro = client.get('/obras', headers=h['otro']).get_json()['data']
    assert [o['codigo_contrato'] for o in ve_otro] == ['OBRA-T-02'] and ve_otro[0]['asignacion_vigente'] is True
    assert [o['codigo_contrato'] for o in client.get('/obras', headers=h['res']).get_json()['data']] == ['T-01']

    # solo el Administrador registra obras; el código no se repite
    assert client.post('/obras', json=_nueva_obra(codigo_contrato='T-03'), headers=h['sup']).status_code == 403
    dup = client.post('/obras', json=_nueva_obra(), headers=h['admin'])
    assert dup.status_code == 409 and dup.get_json()['codigo'] == 'CODIGO_DUPLICADO'
    assert client.post('/obras', json=_nueva_obra(codigo_contrato='T-04', lat_referencia=200),
                       headers=h['admin']).status_code == 422


def test_residente_y_supervisor_solo_en_una_obra_a_la_vez(app, client, h):
    # res y sup ya están a cargo de T-01 (En ejecución)
    r = client.post('/obras', json=_nueva_obra(id_residente=2), headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'USUARIO_OCUPADO'
    assert 'T-01' in r.get_json()['message']
    r = client.post('/obras', json=_nueva_obra(id_supervisor=3), headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'USUARIO_OCUPADO'

    # sin responsables se puede registrar y asignarlos después
    nueva = client.post('/obras', json=_nueva_obra(), headers=h['admin']).get_json()['data']
    r = client.put(f"/obras/{nueva['id']}/asignacion", json={'id_residente': 2}, headers=h['admin'])
    assert r.status_code == 409

    # reasignar a la misma obra no es «otra obra»
    assert client.put('/obras/1/asignacion', json={'id_residente': 2}, headers=h['admin']).status_code == 200

    # una obra Concluida libera a sus responsables
    with app.app_context():
        db.session.get(Obra, 1).estado = 'Concluida'; db.session.commit()
    assert client.put(f"/obras/{nueva['id']}/asignacion", json={'id_residente': 2},
                      headers=h['admin']).status_code == 200

    # los listados avisan quién está ocupado
    residentes = client.get('/usuarios/residentes', headers=h['admin']).get_json()['data']
    assert {r['correo']: r['obra_actual'] for r in residentes} == {'res@t.pe': 'OBRA-T-02', 'otro@t.pe': None}


def test_obra_nueva_solo_nace_en_ejecucion(client, h):
    for estado in ('Concluida', 'Paralizada', 'Con observaciones'):
        r = client.post('/obras', json=_nueva_obra(estado=estado), headers=h['admin'])
        assert r.status_code == 422, estado
    datos = _nueva_obra(); datos.pop('estado')
    r = client.post('/obras', json=datos, headers=h['admin'])
    assert r.status_code == 201 and r.get_json()['data']['estado'] == 'En ejecución'


def test_cambiar_estado_paralizar_y_concluir(client, h):
    assert client.put('/obras/1/estado', json={'estado': 'Paralizada', 'comentario': 'Lluvias'},
                      headers=h['sup']).status_code == 403
    for malo in ({'estado': 'Paralizada'},                                   # sin motivo
                 {'estado': 'Con observaciones', 'comentario': 'Se calcula sola'},
                 {'estado': 'Cerrada', 'comentario': 'Estado que no existe'}):
        assert client.put('/obras/1/estado', json=malo, headers=h['admin']).status_code == 422, malo
    r = client.put('/obras/1/estado', json={'estado': 'Paralizada', 'comentario': 'Lluvias intensas'},
                   headers=h['admin'])
    assert r.status_code == 200 and r.get_json()['data']['estado'] == 'Paralizada'
    r = client.put('/obras/1/estado', json={'estado': 'Paralizada', 'comentario': 'Otra vez'}, headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'MISMO_ESTADO'

    # Paralizada sigue aceptando asientos: la paralización se registra en el cuaderno
    a = registrar(client, h['res']).get_json()['data']
    assert a['numero_correlativo'] == 1

    # no se concluye con asientos pendientes
    r = client.put('/obras/1/estado', json={'estado': 'Concluida', 'comentario': 'Recepción conforme'},
                   headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'OBRA_CON_PENDIENTES'
    client.post(f"/asientos/{a['id']}/absolver", json={'descripcion': 'Absuelta con sustento'}, headers=h['sup'])
    r = client.put('/obras/1/estado', json={'estado': 'Concluida', 'comentario': 'Recepción conforme'},
                   headers=h['admin'])
    assert r.status_code == 200 and r.get_json()['data']['estado'] == 'Concluida'

    # historial con motivo, de lo más reciente a lo más antiguo
    hist = client.get('/obras/1', headers=h['admin']).get_json()['data']['historial_estados']
    assert [(x['estado_anterior'], x['estado_nuevo'], x['comentario']) for x in hist] == [
        ('Paralizada', 'Concluida', 'Recepción conforme'), ('En ejecución', 'Paralizada', 'Lluvias intensas')]

    # Concluida: solo lectura y final
    r = registrar(client, h['res'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'OBRA_CONCLUIDA'
    for metodo, url, cuerpo in (('put', '/obras/1/estado', {'estado': 'En ejecución', 'comentario': 'Reabrir'}),
                                ('put', '/obras/1/asignacion', {'id_residente': 4}),
                                ('post', '/obras/1/frentes', {'nombre_sector': 'Nuevo', 'latitud': LAT0,
                                                              'longitud': LON0, 'radio_metros': 50})):
        r = getattr(client, metodo)(url, json=cuerpo, headers=h['admin'])
        assert r.status_code == 409 and r.get_json()['codigo'] == 'OBRA_CONCLUIDA', url
    assert client.get('/obras/1/asientos', headers=h['res']).status_code == 200    # se sigue consultando
    # y sus responsables quedan libres para otra obra
    libres = {u['correo']: u['obra_actual'] for u in client.get('/usuarios/residentes', headers=h['admin']).get_json()['data']}
    assert libres['res@t.pe'] is None


def test_con_observaciones_se_calcula_con_los_asientos_observados(client, h):
    a = registrar(client, h['res']).get_json()['data']
    assert client.get('/obras/1', headers=h['admin']).get_json()['data']['estado'] == 'En ejecución'
    client.post(f"/asientos/{a['id']}/observar", json={'comentario': 'Falta sustento'}, headers=h['sup'])
    assert client.get('/obras/1', headers=h['admin']).get_json()['data']['estado'] == 'Con observaciones'
    lista = client.get('/obras?estado=Con observaciones', headers=h['admin']).get_json()['data']
    assert [o['id'] for o in lista] == [1]
    assert client.get('/obras?estado=En ejecución', headers=h['admin']).get_json()['data'] == []
    kpis = client.get('/supervision/kpis-contractuales', headers=h['admin']).get_json()['data']
    assert kpis['obras_con_observaciones'] == 1 and kpis['obras_en_ejecucion'] == 0
    # al absolverse vuelve a «En ejecución»
    sub = registrar(client, h['res'], id_asiento_referencia=a['id'], titulo='Subsanación').get_json()['data']
    assert sub['estado'] == 'REGISTRADO'
    client.post(f"/asientos/{a['id']}/absolver", json={'descripcion': 'Subsanado'}, headers=h['sup'])
    assert client.get('/obras/1', headers=h['admin']).get_json()['data']['estado'] == 'En ejecución'


def test_obra_anterior_se_ve_en_solo_lectura(app, client, h):
    aid = registrar(client, h['res']).get_json()['data']['id']
    # el Administrador releva a «res» por «otro» en T-01
    assert client.put('/obras/1/asignacion', json={'id_residente': 4}, headers=h['admin']).status_code == 200

    obras = client.get('/obras', headers=h['res']).get_json()['data']
    assert len(obras) == 1 and obras[0]['asignacion_vigente'] is False and obras[0]['asignacion_fin']
    assert client.get('/obras/1', headers=h['res']).status_code == 200
    assert client.get('/obras/1/asientos', headers=h['res']).status_code == 200
    assert client.get(f'/asientos/{aid}', headers=h['res']).status_code == 200
    assert client.get(f'/asientos/{aid}/historial', headers=h['res']).status_code == 200
    # ya no puede registrar en esa obra
    assert registrar(client, h['res'], titulo='Después del relevo').status_code == 403

    # el nuevo residente sí, y el detalle guarda el historial de responsables
    assert registrar(client, h['otro'], titulo='Nuevo residente').status_code == 201
    hist = client.get('/obras/1', headers=h['admin']).get_json()['data']['historial_asignaciones']
    residentes = [(a['usuario_nombre'], a['vigente']) for a in hist if a['rol'] == 'Residente']
    assert residentes == [('Residente', False), ('Otro Residente', True)]


def test_admin_agrega_frente_con_geocerca(client, h):
    datos = {'nombre_sector': 'Frente 2', 'latitud': LAT0, 'longitud': LON0 + 0.001, 'radio_metros': 60}
    r = client.post('/obras/1/frentes', json=datos, headers=h['admin'])
    assert r.status_code == 201 and r.get_json()['data']['radio_metros'] == 60
    assert len(client.get('/obras/1/frentes', headers=h['res']).get_json()['data']) == 2
    assert client.post('/obras/1/frentes', json={**datos, 'radio_metros': 5}, headers=h['admin']).status_code == 422
    assert client.post('/obras/1/frentes', json={**datos, 'nombre_sector': ''}, headers=h['admin']).status_code == 422
    assert client.post('/obras/1/frentes', json=datos, headers=h['res']).status_code == 403
    assert client.post('/obras/99/frentes', json=datos, headers=h['admin']).status_code == 404


# ------------------------------------------------- usuarios: el Administrador los gestiona desde la app
def _nuevo_usuario(**kw):
    base = {'nombre': 'Ing. Nueva Residente', 'correo': 'Nueva@T.pe', 'rol': 'Residente',
            'colegiatura': 'CIP-100001', 'password': 'clave1234'}
    base.update(kw)
    return base


def test_admin_crea_usuario_y_este_puede_iniciar_sesion(client, h):
    r = client.post('/usuarios', json=_nuevo_usuario(), headers=h['admin'])
    assert r.status_code == 201, r.get_json()
    u = r.get_json()['data']
    assert u['correo'] == 'nueva@t.pe' and u['rol'] == 'Residente' and u['activo'] is True
    assert 'password' not in u and 'password_hash' not in u
    login = client.post('/auth/login', json={'correo': 'nueva@t.pe', 'password': 'clave1234'})
    assert login.status_code == 200
    # aparece en el listado del Administrador y queda disponible para asignarse a una obra
    lista = client.get('/usuarios', headers=h['admin']).get_json()['data']
    assert any(x['correo'] == 'nueva@t.pe' and x['obra_actual'] is None for x in lista)


def test_validaciones_al_crear_usuario(client, h):
    assert client.post('/usuarios', json=_nuevo_usuario(), headers=h['sup']).status_code == 403
    assert client.get('/usuarios', headers=h['res']).status_code == 403
    dup = client.post('/usuarios', json=_nuevo_usuario(correo='RES@t.pe'), headers=h['admin'])
    assert dup.status_code == 409 and dup.get_json()['codigo'] == 'CORREO_DUPLICADO'
    for malo in ({'rol': 'Jefe'}, {'password': 'corta'}, {'correo': 'sin-arroba'}, {'nombre': ' '}):
        assert client.post('/usuarios', json=_nuevo_usuario(**malo), headers=h['admin']).status_code == 422, malo


def test_desactivar_usuario_cierra_su_sesion(client, h):
    nuevo = client.post('/usuarios', json=_nuevo_usuario(), headers=h['admin']).get_json()['data']
    tok = {'Authorization': 'Bearer ' + client.post(
        '/auth/login', json={'correo': 'nueva@t.pe', 'password': 'clave1234'}).get_json()['data']['token']}
    assert client.get('/obras', headers=tok).status_code == 200

    r = client.put(f"/usuarios/{nuevo['id']}/estado", json={'activo': False}, headers=h['admin'])
    assert r.status_code == 200 and r.get_json()['data']['activo'] is False
    r = client.get('/obras', headers=tok)
    assert r.status_code == 401 and r.get_json()['codigo'] == 'USUARIO_INACTIVO'
    assert client.post('/auth/login', json={'correo': 'nueva@t.pe', 'password': 'clave1234'}).status_code == 403

    assert client.put(f"/usuarios/{nuevo['id']}/estado", json={'activo': True}, headers=h['admin']).status_code == 200
    assert client.post('/auth/login', json={'correo': 'nueva@t.pe', 'password': 'clave1234'}).status_code == 200


def test_no_se_desactiva_a_si_mismo_ni_a_quien_tiene_obra(client, h):
    r = client.put('/usuarios/1/estado', json={'activo': False}, headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'PROPIA_CUENTA'
    r = client.put('/usuarios/2/estado', json={'activo': False}, headers=h['admin'])   # residente de T-01
    assert r.status_code == 409 and r.get_json()['codigo'] == 'USUARIO_CON_OBRA'
    assert client.put('/usuarios/2/estado', json={'activo': 'no'}, headers=h['admin']).status_code == 422
    assert client.put('/usuarios/99/estado', json={'activo': False}, headers=h['admin']).status_code == 404


def test_admin_edita_datos_rol_y_contrasena(client, h):
    nuevo = client.post('/usuarios', json=_nuevo_usuario(), headers=h['admin']).get_json()['data']
    assert nuevo['tiene_registros'] is False
    r = client.put(f"/usuarios/{nuevo['id']}", headers=h['admin'], json={
        'nombre': 'Ing. Nueva Supervisora', 'colegiatura': 'cip-100002', 'correo': 'Editada@T.pe',
        'rol': 'Supervisor', 'password': 'otraclave99'})
    assert r.status_code == 200, r.get_json()
    u = r.get_json()['data']
    assert (u['nombre'], u['colegiatura'], u['correo'], u['rol']) == \
        ('Ing. Nueva Supervisora', 'CIP-100002', 'editada@t.pe', 'Supervisor')
    assert client.post('/auth/login', json={'correo': 'editada@t.pe', 'password': 'clave1234'}).status_code == 401
    assert client.post('/auth/login', json={'correo': 'editada@t.pe', 'password': 'otraclave99'}).status_code == 200
    # sin «password» la contraseña no cambia
    assert client.put(f"/usuarios/{nuevo['id']}", json={'nombre': 'Ing. N. S.'}, headers=h['admin']).status_code == 200
    assert client.post('/auth/login', json={'correo': 'editada@t.pe', 'password': 'otraclave99'}).status_code == 200


def test_colegiatura_de_6_a_10_caracteres_en_mayusculas(client, h):
    r = client.post('/usuarios', json=_nuevo_usuario(colegiatura='cip-245890'), headers=h['admin'])
    assert r.status_code == 201 and r.get_json()['data']['colegiatura'] == 'CIP-245890'
    for mala in ('CIP-1', 'CIP-12345678', 'CIP 24589', 'CIP_245890'):     # corta, larga, espacio, guion bajo
        assert client.post('/usuarios', json=_nuevo_usuario(correo='otra@t.pe', colegiatura=mala),
                           headers=h['admin']).status_code == 422, mala
        assert client.put('/usuarios/4', json={'colegiatura': mala}, headers=h['admin']).status_code == 422, mala
    assert client.post('/usuarios', json=_nuevo_usuario(correo='sin@t.pe', colegiatura=''),
                       headers=h['admin']).status_code == 201                # sigue siendo opcional
    assert client.put('/usuarios/4', json={'colegiatura': '245890'}, headers=h['admin']).status_code == 200


def test_reglas_al_editar_usuario(client, h):
    assert client.put('/usuarios/4', json={'nombre': 'X'}, headers=h['sup']).status_code == 403
    assert client.put('/usuarios/99', json={'nombre': 'X'}, headers=h['admin']).status_code == 404
    dup = client.put('/usuarios/4', json={'correo': 'res@t.pe'}, headers=h['admin'])
    assert dup.status_code == 409 and dup.get_json()['codigo'] == 'CORREO_DUPLICADO'
    for malo in ({'rol': 'Jefe'}, {'password': 'corta'}, {'correo': 'sin-arroba'}, {'nombre': ' '}):
        assert client.put('/usuarios/4', json=malo, headers=h['admin']).status_code == 422, malo
    # el Residente de T-01 tiene obra: su rol no cambia; sus datos personales sí
    r = client.put('/usuarios/2', json={'rol': 'Supervisor'}, headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'USUARIO_CON_REGISTROS'
    assert client.put('/usuarios/2', json={'colegiatura': 'CIP-100009'}, headers=h['admin']).status_code == 200
    r = client.put('/usuarios/1', json={'rol': 'Residente'}, headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'PROPIA_CUENTA'


def test_eliminar_solo_cuentas_sin_registros(client, h):
    nuevo = client.post('/usuarios', json=_nuevo_usuario(), headers=h['admin']).get_json()['data']
    tok = {'Authorization': 'Bearer ' + client.post(
        '/auth/login', json={'correo': 'nueva@t.pe', 'password': 'clave1234'}).get_json()['data']['token']}
    assert client.delete(f"/usuarios/{nuevo['id']}", headers=h['sup']).status_code == 403
    r = client.delete(f"/usuarios/{nuevo['id']}", headers=h['admin'])
    assert r.status_code == 200 and r.get_json()['data']['id'] == nuevo['id']
    assert all(x['id'] != nuevo['id'] for x in client.get('/usuarios', headers=h['admin']).get_json()['data'])
    assert client.get('/obras', headers=tok).status_code == 401          # su sesión deja de servir
    assert client.delete(f"/usuarios/{nuevo['id']}", headers=h['admin']).status_code == 404

    r = client.delete('/usuarios/2', headers=h['admin'])                 # Residente con obra
    assert r.status_code == 409 and r.get_json()['codigo'] == 'USUARIO_CON_REGISTROS'
    r = client.delete('/usuarios/1', headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'PROPIA_CUENTA'
    lista = {x['id']: x for x in client.get('/usuarios', headers=h['admin']).get_json()['data']}
    assert lista[2]['tiene_registros'] is True and lista[4]['tiene_registros'] is False


# ------------------------------------------- estados que dibuja la app
# La app distingue cuatro estados: cargando, con datos, lista vacía y error. Estas pruebas aseguran
# que la API le entregue a cada uno una respuesta reconocible: una lista vacía es un éxito con data = []
# (no un error) y una falla interna o de la base de datos es un 500 en el formato único, nunca HTML.

def test_lista_vacia_es_exito_con_data_vacia(client, h):
    """Un Residente sin obra a su cargo recibe 200 con [] para que la app muestre «No tienes obras asignadas»."""
    r = client.get('/obras', headers=h['otro'])
    body = r.get_json()
    assert r.status_code == 200 and body['status'] is True
    assert body['data'] == []

    r = client.get('/obras/1/asientos', headers=h['sup'])   # obra sin asientos registrados
    assert r.status_code == 200 and r.get_json()['status'] is True and r.get_json()['data'] == []

    r = client.get('/incidencias', headers=h['sup'])        # sin incidencias reportadas
    assert r.status_code == 200 and r.get_json()['data'] == []


def test_lista_con_datos_tras_registrar(client, h):
    """Después de registrar un asiento, la misma consulta deja de estar vacía (estado «con datos»)."""
    assert client.get('/obras/1/asientos', headers=h['sup']).get_json()['data'] == []
    registrar(client, h['res'])
    datos = client.get('/obras/1/asientos', headers=h['sup']).get_json()['data']
    assert len(datos) == 1


def _forzar_falla(app, monkeypatch, excepcion):
    """Hace que GET /obras falle como lo haría con un error de programación o con MySQL caído."""
    from services.obra_service import ObraService

    def fallar(*_args, **_kwargs):
        raise excepcion

    # En modo testing Flask relanza las excepciones; en producción las convierte en 500.
    app.config['PROPAGATE_EXCEPTIONS'] = False
    monkeypatch.setattr(ObraService, 'listar_obras', staticmethod(fallar))


def test_error_interno_responde_500_en_formato_json(app, client, h, monkeypatch):
    _forzar_falla(app, monkeypatch, RuntimeError('falla inesperada'))
    r = client.get('/obras', headers=h['res'])
    assert r.status_code == 500 and r.is_json
    body = r.get_json()
    assert body['status'] is False and body['data'] is None and body['message']
    assert 'falla inesperada' not in body['message']   # no expone detalles internos al usuario


def test_base_de_datos_caida_responde_500_en_formato_json(app, client, h, monkeypatch):
    from sqlalchemy.exc import OperationalError
    _forzar_falla(app, monkeypatch, OperationalError('SELECT 1', {}, Exception('MySQL no responde')))
    r = client.get('/obras', headers=h['res'])
    assert r.status_code == 500 and r.is_json
    assert r.get_json()['status'] is False
    assert 'MySQL' not in r.get_json()['message']


# ------------------------------------------------------------ reglas de validación de los campos
def test_reglas_de_usuario_nombre_y_contrasena(client, h):
    base = {'nombre': 'Ing. Lucía Vargas (Residente)', 'correo': 'lucia@t.pe', 'rol': 'Residente',
            'password': 'Clave2026'}
    for malo, campo in ((('nombre', '123'), 'nombre'), (('nombre', 'Lu'), 'nombre'),
                        (('nombre', 'Ana_Torres'), 'nombre'), (('password', 'soloLetras'), 'password'),
                        (('password', '12345678'), 'password')):
        r = client.post('/usuarios', json={**base, malo[0]: malo[1]}, headers=h['admin'])
        assert r.status_code == 422, (campo, malo)
    assert client.post('/usuarios', json=base, headers=h['admin']).status_code == 201


def test_reglas_de_obra_y_frente(client, h):
    base = {'codigo_contrato': 'OBRA-2026-GRAU-01', 'nombre': 'Veredas Av. Grau', 'lat_referencia': LAT0,
            'lon_referencia': LON0, 'plazo_absolucion_dias': 3}
    for malo in ({'codigo_contrato': 'AB'}, {'codigo_contrato': 'OBRA 2026'}, {'codigo_contrato': 'OBRA_01'},
                 {'nombre': 'Obra'}):
        assert client.post('/obras', json={**base, **malo}, headers=h['admin']).status_code == 422, malo
    assert client.post('/obras', json=base, headers=h['admin']).status_code == 201
    frente = {'nombre_sector': 'Cuadra 1 – Vereda norte', 'latitud': LAT0, 'longitud': LON0, 'radio_metros': 80}
    assert client.post('/obras/1/frentes', json={**frente, 'nombre_sector': 'AB'}, headers=h['admin']).status_code == 422
    assert client.post('/obras/1/frentes', json=frente, headers=h['admin']).status_code == 201
    r = client.post('/obras/1/frentes', json={**frente, 'nombre_sector': 'cuadra 1 – vereda NORTE'}, headers=h['admin'])
    assert r.status_code == 409 and r.get_json()['codigo'] == 'FRENTE_DUPLICADO'


def test_reglas_de_asiento_incidencia_y_respuestas(client, h):
    assert registrar(client, h['res'], titulo='Hola').status_code == 422               # título < 5
    assert registrar(client, h['res'], descripcion='Corta').status_code == 422         # descripción < 10
    assert registrar(client, h['res'], descripcion='x' * 2001).status_code == 422      # descripción > 2000
    a = registrar(client, h['res']).get_json()['data']
    r = client.post(f"/asientos/{a['id']}/incidencias", json={'tipo': 'Otro', 'descripcion': 'Corta'}, headers=h['res'])
    assert r.status_code == 422                                                           # incidencia < 10
    assert client.post(f"/asientos/{a['id']}/observar", json={'comentario': 'Mal'}, headers=h['sup']).status_code == 422
    assert client.post(f"/asientos/{a['id']}/absolver", json={'descripcion': 'Sí'}, headers=h['sup']).status_code == 422
    n = registrar(client, h['res'], tipo='Notificación').get_json()['data']
    assert client.post(f"/asientos/{n['id']}/conformidad", json={'comentario': 'x' * 1001},
                       headers=h['sup']).status_code == 422                                 # conformidad > 1000
    assert client.post(f"/asientos/{n['id']}/conformidad", json={}, headers=h['sup']).status_code == 200  # opcional
