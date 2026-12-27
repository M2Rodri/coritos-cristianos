"""Comprueba en el emulador que la app se actualiza a sí misma.

Instala una versión y publica en un servidor local otras más nuevas: la primera se acepta tocando lo que pregunta
Android; la segunda, desde Android 12, se tiene que instalar sola al salir. Comprueba que no se pierda lo guardado.
"""
import hashlib
import json
import os
import re
import shutil
import subprocess
import threading
import time
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

PAQUETE = "com.m2rodri.coritos.prueba"
PUERTO = 8123
SERVIDOR = f"http://127.0.0.1:{PUERTO}"
CORITO = "Salmos 23:1 a 6 (#1)"
# Lo que la versión instalada tenía guardado; los favoritos, igual que en la 1.0.
PREFERENCIAS = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <set name="favoritos"><string>sc-035</string></set>
    <string name="marcador">coritos/sc-035</string>
</map>
"""
SALIDA = Path("app/build/actualizacion")
# Botones de la app y de Android que llevan a instalar, en el orden en que conviene tocarlos.
BOTONES = ["Actualizar", "Settings", "Allow from this source", "Update", "Install", "Continue"]


def adb(*orden):
    return subprocess.run(["adb", *orden], capture_output=True, text=True).stdout


def compilar(nombre, **entorno):
    subprocess.run(["./gradlew", "assembleDebug", "-q"], check=True,
                   env={**os.environ, "SERVIDOR_PRUEBA": SERVIDOR, **entorno})
    destino = SALIDA / nombre
    shutil.copy("app/build/outputs/apk/debug/app-debug.apk", destino)
    return destino


def version_instalada():
    encontrada = re.search(r"versionCode=(\d+)", adb("shell", "dumpsys", "package", PAQUETE))
    return int(encontrada[1]) if encontrada else None


def captura(nombre):
    with open(SALIDA / f"{nombre}.png", "wb") as archivo:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=archivo)


def textos():
    """Los textos a la vista, con el centro de cada uno."""
    adb("shell", "uiautomator", "dump", "/sdcard/pantalla.xml")
    try:
        raiz = ET.fromstring(adb("shell", "cat", "/sdcard/pantalla.xml"))
    except ET.ParseError:
        return {}
    vistos = {}

    def recorrer(nodo, bordes):
        # Los textos del menú de abajo no dicen dónde están: se toma el botón que los contiene.
        propios = list(map(int, re.findall(r"\d+", nodo.get("bounds", ""))))
        if any(propios):
            bordes = propios
        if nodo.get("text"):
            x1, y1, x2, y2 = bordes
            vistos[nodo.get("text")] = ((x1 + x2) // 2, (y1 + y2) // 2)
        for hijo in nodo:
            recorrer(hijo, bordes)

    recorrer(raiz, [0, 0, 0, 0])
    return vistos


def abrir():
    adb("shell", "am", "start", "-W", "-n", f"{PAQUETE}/com.m2rodri.coritos.MainActivity")


def se_ve(texto):
    return any(texto in visto for visto in textos())


def esperar(condicion, segundos, que):
    limite = time.time() + segundos
    while time.time() < limite:
        if condicion():
            return
        time.sleep(1)
    captura("fallo")
    print(adb("logcat", "-d", "-s", "Actualizador", "PackageInstaller", "PackageInstallerSession", "PackageManager",
              "AndroidRuntime", "ActivityTaskManager"))
    print(adb("shell", "run-as", PAQUETE, "ls", "-lR", "cache/actualizacion", "shared_prefs"))
    raise SystemExit(f"No ocurrió: {que}")


def actualizar_a_mano(codigo):
    pasos = []

    def paso():
        if version_instalada() == codigo:
            return True
        vistos = textos()
        boton = next((b for v in BOTONES for b in vistos if b.lower() == v.lower()), None)
        if boton is None:
            # El permiso ya está dado, o Android cerró la app al darlo.
            abrir() if pasos else None
            return False
        if boton in pasos and boton.lower() == "allow from this source":
            # Unos Android vuelven solos al dar el permiso y otros no. Tocarlo otra vez lo quitaría.
            adb("shell", "input", "keyevent", "BACK")
            time.sleep(3)
            return False
        pasos.append(boton)
        captura(f"{len(pasos)}-{boton.replace(' ', '_')}")
        adb("shell", "input", "tap", *map(str, vistos[boton]))
        time.sleep(5 if boton.lower() == "allow from this source" else 2)
        return False

    esperar(paso, 180, "actualizarse tocando el aviso")
    print("Se tocó:", pasos)


def comprobar_guardado():
    abrir()
    esperar(lambda: se_ve(f"35. {CORITO}"), 40, "abrir la versión nueva con el marcador")
    captura("actualizada")

    def en_favoritos():
        vistos = textos()
        if "1 corito" in vistos:
            return any(CORITO in visto for visto in vistos)
        if "Favoritos" in vistos:
            adb("shell", "input", "tap", *map(str, vistos["Favoritos"]))
        return False

    esperar(en_favoritos, 20, "conservar los favoritos")
    captura("actualizada-favoritos")
    print("Siguen los favoritos y el marcador")


def main():
    shutil.rmtree(SALIDA, ignore_errors=True)
    SALIDA.mkdir(parents=True)
    nuevos = {c: compilar(f"{c}.apk", CODIGO_PRUEBA=str(c)).read_bytes() for c in (98, 99)}
    viejo = compilar("viejo.apk")
    respuestas = {}
    bajado = threading.Event()

    def publicar(codigo):
        datos = json.loads(Path("contenido/coritos.json").read_text(encoding="utf-8"))
        datos["version"] += codigo
        datos["app"] = {"codigo": codigo, "nombre": str(codigo), "url": f"{SERVIDOR}/app.apk",
                        "sha256": hashlib.sha256(nuevos[codigo]).hexdigest()}
        respuestas.update({"/archivo": json.dumps(datos).encode(), "/app.apk": nuevos[codigo],
                           "/ramas": f"003d{codigo:040x} refs/heads/main\n".encode()})
        bajado.clear()

    class Servidor(BaseHTTPRequestHandler):
        def do_GET(self):
            cuerpo = respuestas.get(self.path) or respuestas["/archivo"]
            self.send_response(200)
            self.send_header("Content-Length", str(len(cuerpo)))
            self.end_headers()
            self.wfile.write(cuerpo)
            if self.path == "/app.apk":
                bajado.set()

    publicar(98)
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", PUERTO), Servidor).serve_forever, daemon=True).start()
    adb("reverse", f"tcp:{PUERTO}", f"tcp:{PUERTO}")
    adb("uninstall", PAQUETE)
    subprocess.run(["adb", "install", str(viejo)], check=True)
    assert version_instalada() < 98
    subprocess.run(["adb", "shell", f"run-as {PAQUETE} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/coritos.xml'"],
                   input=PREFERENCIAS, text=True, check=True)

    # La primera vez, Android pide permiso y confirmación.
    abrir()
    esperar(bajado.is_set, 60, "bajar el APK nuevo")
    time.sleep(5)
    actualizar_a_mano(98)
    comprobar_guardado()

    # Las siguientes, desde Android 12, se instalan solas al salir.
    if int(adb("shell", "getprop", "ro.build.version.sdk")) >= 31:
        publicar(99)
        esperar(bajado.is_set, 60, "bajar la segunda versión")
        time.sleep(5)
        assert version_instalada() == 98, "Se instaló con la app a la vista"
        adb("shell", "input", "keyevent", "HOME")
        esperar(lambda: version_instalada() == 99, 120, "actualizarse sola al salir")
        print("Se actualizó sola, sin preguntar")
        comprobar_guardado()

    for apk in SALIDA.glob("*.apk"):
        apk.unlink()


main()
