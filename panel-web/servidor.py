"""
Servidor del panel web de SiteLog (reto R5).

Sirve los archivos estáticos del panel y devuelve index.html para cualquier ruta de la aplicación
(/obras/3, /verificar/<token>…), de modo que el código QR pueda apuntar a /verificar/{token}.
No accede a la base de datos: el navegador consume la API REST de SiteLog con JWT.

Uso:
    python servidor.py                 # http://0.0.0.0:8080, API en <mismo host>:5000
    python servidor.py --puerto 8081
    set SITELOG_API_URL=http://192.168.1.20:5000 && python servidor.py
"""
import argparse
import json
import mimetypes
import os
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

RAIZ = Path(__file__).resolve().parent / "public"

# Windows a veces registra .js como text/plain, y los módulos ES exigen un tipo JavaScript.
mimetypes.add_type("text/javascript", ".js")
mimetypes.add_type("text/css", ".css")
mimetypes.add_type("font/woff2", ".woff2")


class PanelHandler(SimpleHTTPRequestHandler):

    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(RAIZ), **kwargs)

    def do_GET(self):
        ruta = self.path.split("?", 1)[0].split("#", 1)[0]
        if ruta == "/config.js":
            return self._config()
        archivo = (RAIZ / ruta.lstrip("/")).resolve()
        dentro = RAIZ in archivo.parents or archivo == RAIZ
        if not dentro or not archivo.is_file():
            # Ruta de la aplicación (o inexistente): la resuelve el enrutador del navegador.
            self.path = "/index.html"
        return super().do_GET()

    def _config(self):
        """Configuración en tiempo de ejecución: la URL de la API sale de una variable de entorno."""
        api = os.getenv("SITELOG_API_URL", "").strip().rstrip("/")
        cuerpo = ("window.SITELOG_CONFIG = " + json.dumps({"apiUrl": api or None}) + ";\n").encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/javascript; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(cuerpo)))
        self.end_headers()
        self.wfile.write(cuerpo)

    def end_headers(self):
        # Cabeceras de seguridad básicas para un panel que maneja un JWT.
        self.send_header("X-Content-Type-Options", "nosniff")
        # Hacia otros sitios solo viaja el origen (lo exige OpenStreetMap); la ruta y el token nunca salen.
        self.send_header("Referrer-Policy", "strict-origin-when-cross-origin")
        self.send_header("X-Frame-Options", "DENY")
        if self.path.endswith(".html") or self.path == "/index.html":
            self.send_header("Cache-Control", "no-store")
        elif self.path.split("?", 1)[0].endswith((".js", ".css")):
            # Revalidar siempre: tras actualizar el panel, el navegador no usa una versión vieja del código.
            self.send_header("Cache-Control", "no-cache")
        super().end_headers()


def main():
    p = argparse.ArgumentParser(description="Panel web de SiteLog")
    p.add_argument("--host", default=os.getenv("PANEL_HOST", "0.0.0.0"))
    p.add_argument("--puerto", type=int, default=int(os.getenv("PANEL_PUERTO", "8080")))
    a = p.parse_args()
    servidor = ThreadingHTTPServer((a.host, a.puerto), PanelHandler)
    api = os.getenv("SITELOG_API_URL") or "http://<mismo host>:5000"
    print(f"Panel SiteLog en http://localhost:{a.puerto}  (API: {api})  — Ctrl+C para detener")
    try:
        servidor.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        servidor.server_close()


if __name__ == "__main__":
    main()
