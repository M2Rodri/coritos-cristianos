"""Arma en build/pagina la página para repartir la app, con el APK que está publicado en contenido/coritos.json.

Uso: python3 scripts/armar_pagina.py
"""
import hashlib
import json
import shutil
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
DIRECCION = "https://m2rodri.github.io/coritos-cristianos/"

app = json.loads((RAIZ / "contenido/coritos.json").read_text(encoding="utf-8"))["app"]
apk = RAIZ / "apk" / app["url"].rsplit("/", 1)[1]
if hashlib.sha256(apk.read_bytes()).hexdigest() != app["sha256"]:
    sys.exit(f"{apk.name} no es el APK que dice contenido/coritos.json.")

destino = RAIZ / "build/pagina"
shutil.rmtree(destino, ignore_errors=True)
shutil.copytree(RAIZ / "pagina", destino, ignore=shutil.ignore_patterns("*.svg"))
shutil.copyfile(apk, destino / "Coritos-Taquiycuna.apk")

pagina = destino / "index.html"
html = pagina.read_text(encoding="utf-8")
for marca, valor in {
    "{{DIRECCION}}": DIRECCION,
    "{{VERSION}}": app["nombre"],
    "{{TAMANO}}": f"{apk.stat().st_size / 1_000_000:.1f} MB".replace(".", ","),
}.items():
    html = html.replace(marca, valor)
pagina.write_text(html, encoding="utf-8")
print(f"Página lista en {destino}, con la versión {app['nombre']}.")
