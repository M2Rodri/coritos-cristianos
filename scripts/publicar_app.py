"""Prepara la publicación de la app: python3 scripts/publicar_app.py ruta/al/firmado.apk

Sirve para una versión nueva y también, con el mismo versionCode, para que el instalador ya traiga los últimos coritos.

Copia el APK a apk/, junto al publicado antes, y lo anota en contenido/coritos.json. Al llegar a main, las apps instaladas lo bajan solas.
Necesita aapt (viene con el SDK de Android).
"""
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

URL = "https://raw.githubusercontent.com/m2rodri/coritos-cristianos/main/apk"
CORITOS = Path("contenido/coritos.json")

apk = Path(sys.argv[1]).read_bytes()
ficha = subprocess.run(["aapt", "dump", "badging", sys.argv[1]], check=True, capture_output=True, text=True).stdout
paquete, codigo, nombre = re.search(r"name='(.+?)' versionCode='(\d+)' versionName='(.+?)'", ficha).groups()
if paquete != "com.m2rodri.coritos":
    sys.exit(f"Ese APK no es el definitivo: {paquete}")
datos = json.loads(CORITOS.read_text(encoding="utf-8"))
datos.pop("firma", None)  # Ya no vale: hay que firmar de nuevo.
if int(codigo) < datos.get("app", {}).get("codigo", 0):
    sys.exit("Ya se publicó una versión más nueva: sube versionCode en app/build.gradle.kts.")

carpeta = Path("apk")
carpeta.mkdir(exist_ok=True)
# Queda también el que estaba publicado: hay celulares que tardan en enterarse del nuevo y todavía lo están bajando.
publicado = datos.get("app", {}).get("url", "").rsplit("/", 1)[-1]
for anterior in carpeta.glob("*.apk"):
    if anterior.name != publicado:
        anterior.unlink()
# El nombre cambia en cada versión para que nadie reciba uno viejo de la caché de GitHub.
# Con el mismo versionCode solo cambian los coritos que trae adentro: es para quien instala por primera vez, y a los demás no les avisa.
mismo = int(codigo) == datos.get("app", {}).get("codigo", 0)
archivo = carpeta / (f"coritos-{codigo}-{datos['version']}.apk" if mismo else f"coritos-{codigo}.apk")
archivo.write_bytes(apk)

app = {"codigo": int(codigo), "nombre": nombre, "url": f"{URL}/{archivo.name}", "sha256": hashlib.sha256(apk).hexdigest()}
colecciones = datos.pop("colecciones")
datos |= {"version": datos["version"] + 1, "app": app, "colecciones": colecciones}
CORITOS.write_text(json.dumps(datos, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
print("Listo:", archivo, app)
print("Falta firmar los coritos: python3 scripts/firmar.py ruta/a/la/llave.pem")
