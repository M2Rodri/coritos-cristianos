"""Pone la lista general de contenido/coritos.json de la A a la Z: python3 scripts/ordenar.py

Se usa después de agregar o renombrar coritos y antes de firmar. Solo cambia `lista.orden`: los libros no se tocan.
"1ª Corintios" va en la C, y "Salmos 9" antes que "Salmos 23".
Los de una sección con `aparte`, como los de quechua, van al final y en su orden: la app los muestra aparte,
y en las compilaciones anteriores a la 10, que los mezclan, así los demás coritos conservan los mismos números.
"""
import json
import re
import unicodedata
from pathlib import Path

CORITOS = Path("contenido/coritos.json")


def clave(titulo):
    texto = "".join(c for c in unicodedata.normalize("NFD", titulo.lower().replace("ñ", "n~")) if not unicodedata.combining(c))
    texto = re.sub(r"^(\d)(?:ª|°|ra|da)\s+(\w+)", r"\2 \1", texto)
    return " ".join(palabra.zfill(5) if palabra.isdigit() else palabra for palabra in re.findall(r"\d+|[a-z~]+", texto))


datos = json.loads(CORITOS.read_text(encoding="utf-8"))


def canciones_de(secciones):
    return [c for seccion in secciones for libro in seccion.get("albumes", [seccion]) for c in libro.get("canciones", [])]


canciones = canciones_de(s for s in datos["colecciones"] if not s.get("aparte"))
aparte = canciones_de(s for s in datos["colecciones"] if s.get("aparte"))
orden = [c["id"] for c in sorted(canciones, key=lambda c: clave(c["titulo"])) + aparte]
colecciones = datos.pop("colecciones")
datos["lista"] = {"titulos": "ninguno", "libro": True, **datos.get("lista", {}), "orden": orden}
datos["colecciones"] = colecciones
CORITOS.write_text(json.dumps(datos, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
print(f"{len(orden)} coritos en orden. Falta firmar.")
