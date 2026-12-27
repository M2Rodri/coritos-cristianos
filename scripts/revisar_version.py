"""Falla si cambió contenido/coritos.json respecto de la rama principal sin subir "version", o si cambió algún id.

La app solo toma las canciones publicadas cuando su número de versión es mayor que el que ya tiene.
Los favoritos y el marcador se guardan por id: si uno se pierde o pasa a otra canción, la gente los pierde.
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


def canciones(datos):
    listas = [lista for c in datos["colecciones"] for lista in [c, *c.get("albumes", [])]]
    return {cancion["id"]: cancion for lista in listas for cancion in lista.get("canciones", [])}


nuevas = canciones(ahora)
for id_, cancion in canciones(antes).items():
    nueva = nuevas.get(id_)
    if nueva is None:
        sys.exit(f"Falta la canción {id_} ({cancion['titulo']}): los ids no se pueden cambiar ni quitar.")
    if nueva["titulo"] != cancion["titulo"] and nueva["letra"] != cancion["letra"]:
        sys.exit(f"El id {id_} era de «{cancion['titulo']}» y ahora es de «{nueva['titulo']}».")
