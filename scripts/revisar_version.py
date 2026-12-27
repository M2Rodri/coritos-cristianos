"""Falla si cambió contenido/coritos.json respecto de la rama principal sin subir "version".

La app solo toma las canciones publicadas cuando su número de versión es mayor que el que ya tiene.
"""
import json
import subprocess
import sys

ARCHIVO = "contenido/coritos.json"

previo = subprocess.run(["git", "show", f"origin/main:{ARCHIVO}"], capture_output=True)
if previo.returncode != 0:
    sys.exit(0)  # Todavía no se publicó ninguno.
antes = json.loads(previo.stdout)
with open(ARCHIVO, encoding="utf-8") as f:
    ahora = json.load(f)
if ahora != antes and ahora["version"] <= antes["version"]:
    sys.exit(f'Cambiaron los coritos: sube "version" a {antes["version"] + 1} en {ARCHIVO}.')
