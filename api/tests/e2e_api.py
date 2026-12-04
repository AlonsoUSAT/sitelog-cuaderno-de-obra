"""
Prueba de punta a punta contra la API EN EJECUCIÓN (no usa la base de pruebas de pytest).

Recorre los flujos principales como lo harían el Residente, la Supervisora y el Administrador:
login, obras, geocerca, correlativo e idempotencia, ciclo de estados con subsanación, sello y
verificación (VÁLIDO / ALTERADO), ficha y reporte, incidencias con foto y SHA-256, KPIs y asignación.

Crea registros nuevos marcados con «[PRUEBA AUTOMÁTICA]»; no borra ni modifica los datos de demostración
(la alteración intencional del R5 se hace sobre un asiento creado por esta prueba).

Uso (con la API encendida):   python tests/e2e_api.py [--base http://127.0.0.1:5000]
"""
import argparse
import hashlib
import io
import json
import struct
import subprocess
import sys
import uuid
import zlib
from datetime import datetime, timedelta, timezone
from pathlib import Path
from urllib import request as urlreq
from urllib.error import HTTPError

RAIZ_API = Path(__file__).resolve().parents[1]
ETIQUETA = "[PRUEBA AUTOMÁTICA]"
resultados = []


# ------------------------------------------------------------------ utilidades HTTP
class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def llamar(self, metodo, ruta, token=None, cuerpo=None, multipart=None, crudo=False):
        datos, cabeceras = None, {}
        if cuerpo is not None:
            datos = json.dumps(cuerpo).encode()
            cabeceras["Content-Type"] = "application/json"
        if multipart is not None:
            limite = uuid.uuid4().hex
            partes = []
            for nombre, valor in multipart:
                if isinstance(valor, tuple):
                    archivo, contenido, mime = valor
                    partes.append(f'--{limite}\r\nContent-Disposition: form-data; name="{nombre}"; '
                                  f'filename="{archivo}"\r\nContent-Type: {mime}\r\n\r\n'.encode() + contenido + b"\r\n")
                else:
                    partes.append(f'--{limite}\r\nContent-Disposition: form-data; name="{nombre}"\r\n\r\n{valor}\r\n'.encode())
            datos = b"".join(partes) + f"--{limite}--\r\n".encode()
            cabeceras["Content-Type"] = f"multipart/form-data; boundary={limite}"
        if token:
            cabeceras["Authorization"] = f"Bearer {token}"
        req = urlreq.Request(self.base + ruta, data=datos, method=metodo, headers=cabeceras)
        try:
            with urlreq.urlopen(req, timeout=20) as r:
                return r.status, r.read() if crudo else _json(r.read()), r.headers.get("Content-Type", "")
        except HTTPError as e:
            return e.code, e.read() if crudo else _json(e.read()), e.headers.get("Content-Type", "")


def _json(b):
    try:
        return json.loads(b)
    except ValueError:
        return b


def ok(nombre, condicion, detalle=""):
    resultados.append((nombre, bool(condicion), detalle))
    print(f"  {'✔' if condicion else '✘'} {nombre}" + (f"  — {detalle}" if detalle and not condicion else ""))
    return condicion


def formato(cuerpo, exito):
    """Formato único: {data, message, status} (+ codigo solo en errores)."""
    if not isinstance(cuerpo, dict):
        return False
    claves = sorted(cuerpo)
    if exito:
        return claves == ["data", "message", "status"] and cuerpo["status"] is True
    return claves == ["codigo", "data", "message", "status"] and cuerpo["status"] is False and cuerpo["data"] is None


def ahora_iso(desfase_s=0):
    return (datetime.now(timezone.utc) - timedelta(seconds=desfase_s)).strftime("%Y-%m-%dT%H:%M:%SZ")


def png(ancho=8, alto=8, color=(0, 107, 187)):
    fila = b"\x00" + bytes(color) * ancho
    crudo = fila * alto
    def trozo(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    return (b"\x89PNG\r\n\x1a\n" + trozo(b"IHDR", struct.pack(">IIBBBBB", ancho, alto, 8, 2, 0, 0, 0))
            + trozo(b"IDAT", zlib.compress(crudo)) + trozo(b"IEND", b""))


# ------------------------------------------------------------------ prueba
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://127.0.0.1:5000")
    api = Api(ap.parse_args().base)

    print("\n1. Disponibilidad y formato único")
    c, b, _ = api.llamar("GET", "/api/health")
    ok("GET /api/health responde 200 con {data, message, status}", c == 200 and formato(b, True))
    c, b, _ = api.llamar("GET", "/ruta-que-no-existe")
    ok("Ruta inexistente: 404 con codigo NO_ENCONTRADO", c == 404 and formato(b, False) and b["codigo"] == "NO_ENCONTRADO")
    c, b, _ = api.llamar("DELETE", "/")
    ok("Método no permitido: 405 en JSON", c == 405 and formato(b, False))

    print("\n2. Módulo 1 — Autenticación y roles")
    c, b, _ = api.llamar("POST", "/auth/login", cuerpo={"correo": "supervisor@sitelog.pe", "password": "mala"})
    ok("Credenciales inválidas: 401 NO_AUTORIZADO", c == 401 and formato(b, False))
    tok = {}
    for rol, correo, clave in (("res", "residente@sitelog.pe", "residente123"),
                               ("sup", "supervisor@sitelog.pe", "supervisor123"),
                               ("adm", "admin@sitelog.pe", "admin123")):
        c, b, _ = api.llamar("POST", "/auth/login", cuerpo={"correo": correo, "password": clave})
        datos = b.get("data") if isinstance(b, dict) else None
        ok(f"Login {correo}: token y usuario sin datos repetidos",
           c == 200 and formato(b, True) and sorted(datos) == ["token", "usuario"] and "token" not in datos["usuario"])
        tok[rol] = datos["token"]
        tok[rol + "_id"] = datos["usuario"]["id"]
    c, b, _ = api.llamar("GET", "/obras")
    ok("Sin token: 401 TOKEN_FALTANTE", c == 401 and b.get("codigo") == "TOKEN_FALTANTE")
    c, b, _ = api.llamar("GET", "/obras", token="abc.def.ghi")
    ok("Token inválido: 401 TOKEN_INVALIDO", c == 401 and b.get("codigo") == "TOKEN_INVALIDO")

    print("\n3. Módulo 2 — Obras, frentes y asientos")
    c, obras_adm, _ = api.llamar("GET", "/obras", tok["adm"])
    c2, obras_res, _ = api.llamar("GET", "/obras", tok["res"])
    ok("Administrador ve todas las obras; residente solo las asignadas",
       c == 200 and c2 == 200 and len(obras_adm["data"]) >= len(obras_res["data"]) >= 1)
    vigentes = [o for o in obras_res["data"] if o.get("asignacion_vigente", True)]
    obra = next(o for o in vigentes if any("Demo" in f["nombre_sector"] for f in o["frentes"])) \
        if any(any("Demo" in f["nombre_sector"] for f in o["frentes"]) for o in vigentes) else vigentes[0]
    id_obra = obra["id"]
    c, b, _ = api.llamar("GET", f"/obras/{id_obra}", tok["res"])
    ok("Detalle de obra con resumen de asientos por estado", c == 200 and "resumen" in b["data"])
    c, frentes, _ = api.llamar("GET", f"/obras/{id_obra}/frentes", tok["res"])
    ok("Frentes con latitud, longitud y radio", c == 200 and all({"latitud", "longitud", "radio_metros"} <= set(f) for f in frentes["data"]))
    frente = next((f for f in frentes["data"] if "Demo" in f["nombre_sector"]), frentes["data"][0])
    for filtro in ("tipo=Consulta", "estado=REGISTRADO", "plazo_vencido=true", "fecha_inicio=2026-01-01&fecha_fin=2026-12-31"):
        c, b, _ = api.llamar("GET", f"/obras/{id_obra}/asientos?{filtro}", tok["sup"])
        ok(f"Filtro de asientos ({filtro.split('=')[0]})", c == 200 and isinstance(b["data"], list))
    c, b, _ = api.llamar("GET", f"/obras/{id_obra}/asientos", tok["sup"])
    correlativo_previo = max([a["numero_correlativo"] for a in b["data"]] + [0])

    def cuerpo_asiento(tipo, titulo, lat=None, lon=None, precision=5, mock=False, edad=0, ref=None, uid=None):
        return {"uuid_operacion": uid or str(uuid.uuid4()), "id_obra": id_obra, "id_frente": frente["id"],
                "tipo": tipo, "titulo": f"{ETIQUETA} {titulo}", "descripcion": f"{ETIQUETA} {titulo}: generado por e2e_api.py.",
                "id_asiento_referencia": ref, "lat_registro": frente["latitud"] if lat is None else lat,
                "lon_registro": frente["longitud"] if lon is None else lon, "precision_m": precision,
                "fecha_captura": ahora_iso(), "timestamp_ubicacion": ahora_iso(edad), "es_mock": mock}

    print("\n4. Módulo 3 + R1 — Registro, correlativo e idempotencia")
    uid = str(uuid.uuid4())
    c, b, _ = api.llamar("POST", "/asientos", tok["res"], cuerpo_asiento("Consulta", "Consulta", uid=uid))
    ok("Registrar Consulta dentro de la geocerca: 201 REGISTRADO", c == 201 and b["data"]["estado"] == "REGISTRADO", str(b)[:150])
    consulta = b["data"]
    ok("El servidor asigna el correlativo siguiente", consulta["numero_correlativo"] == correlativo_previo + 1,
       f"{consulta['numero_correlativo']} vs {correlativo_previo + 1}")
    ok("Consulta abre plazo de absolución", consulta.get("fecha_limite_absolucion") is not None)
    c, b, _ = api.llamar("POST", "/asientos", tok["res"], cuerpo_asiento("Consulta", "Consulta", uid=uid))
    ok("Reintento con el mismo uuid_operacion: 200 y mismo asiento (sin duplicar)",
       c == 200 and b["data"]["id"] == consulta["id"] and b["data"]["numero_correlativo"] == consulta["numero_correlativo"])
    c, b, _ = api.llamar("POST", "/asientos", tok["res"], cuerpo_asiento("Instrucción", "Instrucción indebida"))
    ok("El Residente no puede redactar una Instrucción: 403", c == 403 and formato(b, False))

    print("\n5. R2 — Geocerca d + a ≤ r en el servidor")
    casos = [("Fuera de la geocerca (~1 km)", dict(lat=frente["latitud"] + 0.01), "FUERA_DE_GEOCERCA"),
             ("Precisión mayor que el radio", dict(precision=frente["radio_metros"] + 10), "PRECISION_INSUFICIENTE"),
             ("Ubicación simulada (mock)", dict(mock=True), "UBICACION_SIMULADA"),
             ("Lectura GPS de más de 60 s", dict(edad=120), "LECTURA_ANTIGUA")]
    for nombre, kw, codigo in casos:
        c, b, _ = api.llamar("POST", "/asientos", tok["res"], cuerpo_asiento("Consulta", "Geocerca", **kw))
        ok(f"{nombre}: 422 {codigo}", c == 422 and b.get("codigo") == codigo, f"{c} {b.get('codigo') if isinstance(b, dict) else b}")
    c, b, _ = api.llamar("GET", f"/obras/{id_obra}/asientos", tok["sup"])
    ok("Los rechazos no consumen número correlativo",
       max(a["numero_correlativo"] for a in b["data"]) == consulta["numero_correlativo"])

    print("\n6. Ciclo de estados: observar → subsanar → absolver")
    c, b, _ = api.llamar("POST", f"/asientos/{consulta['id']}/observar", tok["res"], {"comentario": "x"})
    ok("El Residente no puede observar: 403", c == 403)
    c, b, _ = api.llamar("POST", f"/asientos/{consulta['id']}/observar", tok["sup"], {"comentario": ""})
    ok("Observar sin comentario: 422", c == 422)
    c, b, _ = api.llamar("POST", f"/asientos/{consulta['id']}/observar", tok["sup"], {"comentario": f"{ETIQUETA} Falta el plano."})
    ok("Supervisora observa: OBSERVADO", c == 200 and b["data"]["estado"] == "OBSERVADO")
    c, b, _ = api.llamar("POST", f"/asientos/{consulta['id']}/absolver", tok["sup"], {"descripcion": "Absuelto"})
    ok("No se absuelve un OBSERVADO sin subsanación", c in (409, 422), str(c))
    c, b, _ = api.llamar("POST", "/asientos", tok["res"], cuerpo_asiento("Consulta", "Subsanación", ref=consulta["id"]))
    ok("Residente registra el asiento de subsanación vinculado", c == 201 and b["data"]["id_asiento_referencia"] == consulta["id"])
    subsanacion = b["data"]
    c, b, _ = api.llamar("POST", f"/asientos/{consulta['id']}/absolver", tok["sup"], {"descripcion": f"{ETIQUETA} Absuelto tras la subsanación."})
    ok("Absolver el observado: CERRADO con sello y token", c == 200 and b["data"]["estado"] == "CERRADO"
       and b["data"].get("token_verificacion") and b["data"].get("hash_contenido"))
    cerrado = b["data"]
    c, b, _ = api.llamar("POST", f"/asientos/{consulta['id']}/observar", tok["sup"], {"comentario": "otra vez"})
    ok("Transición no permitida sobre CERRADO: 409 CONFLICTO", c == 409 and b.get("codigo") == "CONFLICTO")
    c, b, _ = api.llamar("GET", f"/asientos/{consulta['id']}/historial", tok["sup"])
    estados = [h["estado_nuevo"] for h in b["data"]]
    ok("Historial con las transiciones REGISTRADO → OBSERVADO → CERRADO", estados[:3] == ["REGISTRADO", "OBSERVADO", "CERRADO"], str(estados))
    c, b, _ = api.llamar("GET", f"/asientos/{consulta['id']}", tok["res"])
    ok("Detalle con respuestas y asiento vinculado", c == 200 and len(b["data"]["respuestas"]) >= 2
       and any(v["id"] == subsanacion["id"] for v in b["data"]["asientos_vinculados"]))

    print("\n7. Conformidad (Instrucción del Supervisor → Residente)")
    c, b, _ = api.llamar("POST", "/asientos", tok["sup"], cuerpo_asiento("Instrucción", "Instrucción"))
    ok("Supervisora registra una Instrucción", c == 201)
    instr = b["data"]
    c, b, _ = api.llamar("POST", f"/asientos/{instr['id']}/conformidad", tok["sup"], {"comentario": "x"})
    ok("La Supervisora no da conformidad a su propia Instrucción: 403", c == 403, str(c))
    c, b, _ = api.llamar("POST", f"/asientos/{instr['id']}/conformidad", tok["res"], {"comentario": f"{ETIQUETA} Conforme."})
    ok("El Residente da conformidad: CERRADO", c == 200 and b["data"]["estado"] == "CERRADO" and b["data"]["tipo_cierre"] == "CONFORMIDAD")

    print("\n8. Sección 9 + R5 — Ficha, QR y verificación")
    token_v = cerrado["token_verificacion"]
    c, b, tipo = api.llamar("GET", f"/asientos/{consulta['id']}/ficha", tok["sup"], crudo=True)
    html = b.decode("utf8", "ignore")
    ok("Ficha HTML con QR y URL /verificar/{token}", c == 200 and "text/html" in tipo and "<svg" in html and f"/verificar/{token_v}" in html)
    c, b, _ = api.llamar("GET", f"/asientos/{subsanacion['id']}/ficha", tok["sup"], crudo=True)
    ok("Sin ficha para un asiento no cerrado: 409", c == 409)
    c, b, _ = api.llamar("GET", f"/verificar/{token_v}")
    ok("Verificación pública: VÁLIDO", c == 200 and b["data"]["resultado"] == "VÁLIDO" and b["data"]["hash_coincide"] and b["data"]["sello_coincide"])
    c, b, _ = api.llamar("GET", "/verificar/TokenQueNoExiste123")
    ok("Token inexistente: 404 NO_ENCONTRADO", c == 404 and b.get("codigo") == "NO_ENCONTRADO")
    salida = subprocess.run([sys.executable, "-m", "flask", "--app", "app.py", "demo-alterar", token_v],
                            cwd=RAIZ_API, capture_output=True, text=True, encoding="utf8", errors="ignore", timeout=90)
    ok("flask demo-alterar sobre el asiento de prueba", salida.returncode == 0, salida.stderr[-200:])
    c, b, _ = api.llamar("GET", f"/verificar/{token_v}")
    ok("Tras alterar la BD: ALTERADO (hash distinto)", c == 200 and b["data"]["resultado"] == "ALTERADO" and not b["data"]["hash_coincide"])

    print("\n9. Módulo 4 + R3 — Incidencias con foto y SHA-256")
    foto = png()
    c, b, _ = api.llamar("POST", f"/asientos/{subsanacion['id']}/incidencias", tok["res"], multipart=[
        ("uuid_operacion", str(uuid.uuid4())), ("tipo_incidencia", "Vicio oculto"),
        ("descripcion", f"{ETIQUETA} Tubería no indicada en planos."), ("impacto_contractual", "Por evaluar"),
        ("fotos", ("evidencia.png", foto, "image/png"))])
    ok("Incidencia con foto (multipart): 201", c == 201, str(b)[:160])
    inc = b["data"] if c == 201 else {}
    ev = (inc.get("evidencias") or [{}])[0]
    ok("El servidor calcula el SHA-256 de la foto", ev.get("hash_sha256") == hashlib.sha256(foto).hexdigest())
    c, b, _ = api.llamar("GET", f"/incidencias/evidencias/{ev.get('id')}/archivo", tok["sup"], crudo=True)
    ok("La foto descargada es idéntica a la enviada", c == 200 and hashlib.sha256(b).hexdigest() == ev.get("hash_sha256"))
    c, b, _ = api.llamar("POST", f"/asientos/{consulta['id']}/incidencias", tok["res"], multipart=[
        ("uuid_operacion", str(uuid.uuid4())), ("tipo_incidencia", "Otro"), ("descripcion", "x"), ("impacto_contractual", "x")])
    ok("No se admiten incidencias sobre un asiento CERRADO: 409", c == 409)
    for estado in ("EN_ATENCION", "RESUELTA"):
        c, b, _ = api.llamar("PUT", f"/incidencias/{inc.get('id')}/estado", tok["sup"], {"estado": estado})
        ok(f"Supervisora pasa la incidencia a {estado}", c == 200 and b["data"]["estado"] == estado)
    c, b, _ = api.llamar("PUT", f"/incidencias/{inc.get('id')}/estado", tok["sup"], {"estado": "ABIERTA"})
    ok("Transición de incidencia no permitida: 409", c == 409)
    c, b, _ = api.llamar("GET", f"/incidencias?id_obra={id_obra}", tok["adm"])
    ok("El Administrador consulta las incidencias por obra", c == 200 and any(i["id"] == inc.get("id") for i in b["data"]))

    print("\n10. Módulo 8 — KPIs, usuarios, asignación y reporte")
    c, b, _ = api.llamar("GET", "/supervision/kpis-contractuales", tok["sup"])
    ok("KPIs contractuales para la Supervisora", c == 200 and {"consultas_sin_absolver", "plazos_vencidos", "incidencias_abiertas"} <= set(b["data"]))
    c, b, _ = api.llamar("GET", "/supervision/kpis-contractuales", tok["res"])
    ok("El Residente no ve los KPIs: 403", c == 403)
    c, b, _ = api.llamar("GET", "/usuarios/supervisores", tok["adm"])
    ok("Supervisores disponibles (Administrador)", c == 200 and all(u["rol"] == "Supervisor" for u in b["data"]))
    c, b, _ = api.llamar("PUT", f"/obras/{id_obra}/asignacion", tok["adm"],
                         {"id_residente": obra["id_residente"], "id_supervisor": obra["id_supervisor"]})
    ok("Asignación de responsables (sin cambiar los actuales): 200", c == 200)
    c, b, _ = api.llamar("PUT", f"/obras/{id_obra}/asignacion", tok["sup"], {"id_residente": obra["id_residente"]})
    ok("Solo el Administrador asigna: 403 para la Supervisora", c == 403)
    c, b, tipo = api.llamar("GET", f"/obras/{id_obra}/reporte", tok["adm"], crudo=True)
    ok("Reporte de la obra (HTML) con los asientos de esta prueba", c == 200 and "text/html" in tipo and ETIQUETA in b.decode("utf8", "ignore"))
    c, b, _ = api.llamar("GET", f"/obras/{id_obra}/reporte", tok["res"])
    ok("El Residente no emite reportes: 403", c == 403)
    c, b, _ = api.llamar("POST", "/auth/fcm-token", tok["adm"], {"fcm_token": "token-de-prueba-e2e"})
    c2, b2, _ = api.llamar("DELETE", "/auth/fcm-token", tok["adm"])
    ok("Registrar y desasociar token FCM", c == 200 and c2 == 200)
    salida = subprocess.run([sys.executable, "-m", "flask", "--app", "app.py", "notificar-plazos"],
                            cwd=RAIZ_API, capture_output=True, text=True, encoding="utf8", errors="ignore", timeout=90)
    ok("Avisos de plazo (flask notificar-plazos)", salida.returncode == 0 and "notificaciones de plazo" in salida.stdout, salida.stderr[-200:])

    print("\n11. Administración — alta de obras y frentes, una obra por persona, obras anteriores")
    # Solo comprobaciones que el servidor RECHAZA: no dejan obras ni frentes de prueba en la base.
    c, b, _ = api.llamar("POST", "/obras", tok["adm"], {
        "codigo_contrato": "E2E-NO-SE-CREA", "nombre": "Obra que no debe crearse", "lat_referencia": -6.77,
        "lon_referencia": -79.84, "id_residente": tok["res_id"]})
    ok("Nueva obra con un Residente que ya tiene obra: 409 USUARIO_OCUPADO",
       c == 409 and formato(b, False) and b.get("codigo") == "USUARIO_OCUPADO")
    c, b, _ = api.llamar("POST", "/obras", tok["adm"], {"codigo_contrato": obra["codigo_contrato"], "nombre": "Duplicada",
                                                         "lat_referencia": -6.77, "lon_referencia": -79.84})
    ok("Código de contrato repetido: 409 CODIGO_DUPLICADO", c == 409 and b.get("codigo") == "CODIGO_DUPLICADO")
    c, b, _ = api.llamar("POST", "/obras", tok["sup"], {"codigo_contrato": "E2E-X", "nombre": "X",
                                                         "lat_referencia": 0, "lon_referencia": 0})
    ok("Solo el Administrador registra obras: 403", c == 403)
    c, b, _ = api.llamar("POST", f"/obras/{id_obra}/frentes", tok["adm"],
                         {"nombre_sector": "E2E", "latitud": -6.77, "longitud": -79.84, "radio_metros": 2})
    ok("Frente con radio fuera de 10–500 m: 422", c == 422)
    c, b, _ = api.llamar("GET", "/usuarios/residentes", tok["adm"])
    ok("Residentes con su obra actual (para no ofrecer a los ocupados)",
       c == 200 and all("obra_actual" in u for u in b["data"]))
    anteriores = [o for o in obras_res["data"] if o.get("asignacion_vigente") is False]
    if anteriores:
        ant = anteriores[0]
        c, b, _ = api.llamar("GET", f"/obras/{ant['id']}/asientos", tok["res"])
        ok(f"Obra anterior {ant['codigo_contrato']}: el Residente la consulta (200)", c == 200)
        cuerpo = cuerpo_asiento("Consulta", "No debe registrarse")
        cuerpo.update({"id_obra": ant["id"], "id_frente": ant["frentes"][0]["id"],
                       "lat_registro": ant["frentes"][0]["latitud"], "lon_registro": ant["frentes"][0]["longitud"]})
        c, b, _ = api.llamar("POST", "/asientos", tok["res"], cuerpo)
        ok("…pero ya no registra asientos en ella (403)", c == 403)

    print("\n12. Administración de usuarios desde la app")
    c, b, _ = api.llamar("GET", "/usuarios", tok["adm"])
    ok("El Administrador lista todas las cuentas con su obra actual",
       c == 200 and all({"rol", "activo", "obra_actual"} <= set(u) for u in b["data"]))
    c, b, _ = api.llamar("GET", "/usuarios", tok["sup"])
    ok("La Supervisora no administra usuarios: 403", c == 403)
    c, b, _ = api.llamar("POST", "/usuarios", tok["adm"], {"nombre": "Duplicado", "correo": "residente@sitelog.pe",
                                                          "rol": "Residente", "password": "clave1234"})
    ok("Correo ya registrado: 409 CORREO_DUPLICADO", c == 409 and b.get("codigo") == "CORREO_DUPLICADO")
    c, b, _ = api.llamar("POST", "/usuarios", tok["adm"], {"nombre": "X", "correo": "x@sitelog.pe",
                                                          "rol": "Residente", "password": "corta"})
    ok("Contraseña de menos de 8 caracteres: 422", c == 422)
    c, b, _ = api.llamar("PUT", f"/usuarios/{tok['adm_id']}/estado", tok["adm"], {"activo": False})
    ok("El Administrador no puede desactivar su propia cuenta: 409", c == 409 and b.get("codigo") == "PROPIA_CUENTA")
    c, b, _ = api.llamar("PUT", f"/usuarios/{tok['res_id']}/estado", tok["adm"], {"activo": False})
    ok("No se desactiva a quien tiene una obra a su cargo: 409", c == 409 and b.get("codigo") == "USUARIO_CON_OBRA")

    total, bien = len(resultados), sum(1 for _, r, _ in resultados if r)
    print(f"\nResultado: {bien}/{total} comprobaciones correctas")
    for nombre, r, detalle in resultados:
        if not r:
            print(f"  FALLÓ: {nombre} {detalle}")
    return 0 if bien == total else 1


if __name__ == "__main__":
    sys.exit(main())
