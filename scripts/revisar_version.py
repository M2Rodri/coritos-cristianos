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


def lista_general(datos):
    """Los ids en el orden de la lista general, como los pone la app (Cancionero.kt)."""
    libros = [libro for c in datos["colecciones"] for libro in c.get("albumes", [c])]
    ids = [cancion["id"] for libro in libros for cancion in libro.get("canciones", [])]
    lugar = {id_: i for i, id_ in enumerate(datos.get("orden", []))}
    return sorted(ids, key=lambda id_: lugar.get(id_, len(lugar)))


general = lista_general(ahora)
for i, id_ in enumerate(lista_general(antes)):
    if general[i] != id_:
        sys.exit(f"En la lista general, el número {i + 1} era {id_} y ahora es {general[i]}. Pon en «orden» los ids en el "
                 "orden que ya conoce la gente, con los nuevos al final. Si es a propósito, quita esta revisión.")
