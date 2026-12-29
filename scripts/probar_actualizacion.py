"""Comprueba en el emulador que la app se actualiza a sí misma.

Instala una versión y publica en un servidor local otras más nuevas: la primera se acepta tocando lo que pregunta
Android; la segunda y la tercera nunca se instalan sin permiso, y se puede elegir "Más tarde". Comprueba que no se pierda lo
guardado, y que un error que cierra la app quede en el registro.
"""
import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
import threading
import time
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from firmar import firmar

PAQUETE = "com.m2rodri.coritos.prueba"
PUERTO = 8123
SERVIDOR = f"http://127.0.0.1:{PUERTO}"
CORITO = "Salmos 23:1 a 6 (#1)"
# Lo que la versión instalada tenía guardado; los favoritos, igual que en la 1.0.
PREFERENCIAS = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <set name="favoritos"><string>sc-035</string></set>
    <string name="marcador">coritos/sc-035</string>
    <string name="bienvenida">1</string>
</map>
"""
# La primera versión que se repartió con actualizador: desde ella tiene que funcionar siempre.
COMMIT_VIEJO = "00089944350c0f7c3f744b25847554066cb72991"
SALIDA = Path("app/build/actualizacion")
# Botones de la app y de Android que llevan a instalar, en el orden en que conviene tocarlos.
# "Entendido" cierra el aviso de coritos nuevos, que sale antes que el de la versión nueva.
BOTONES = ["Entendido", "Instalar", "Instalar ahora", "Actualizar ahora", "Actualizar", "Settings", "Allow from this source", "Update", "Install", "Continue"]


def adb(*orden):
    return subprocess.run(["adb", *orden], capture_output=True, text=True).stdout


def compilar(nombre, carpeta=Path("."), **entorno):
    subprocess.run(["./gradlew", "assembleDebug", "-q"], check=True, cwd=carpeta,
                   env={**os.environ, "SERVIDOR_PRUEBA": SERVIDOR, **entorno})
    destino = SALIDA / nombre
    shutil.copy(carpeta / "app/build/outputs/apk/debug/app-debug.apk", destino)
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


def centro_de_boton(descripcion):
    """El centro del botón con ícono que se llama así."""
    adb("shell", "uiautomator", "dump", "/sdcard/pantalla.xml")
    raiz = ET.fromstring(adb("shell", "cat", "/sdcard/pantalla.xml"))
    nodo = next(n for n in raiz.iter("node") if n.get("content-desc") == descripcion)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", nodo.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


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
    print(adb("logcat", "-d", "-s", "Coritos", "PackageInstaller", "PackageInstallerSession", "PackageManager",
              "AndroidRuntime", "ActivityTaskManager"))
    print(adb("shell", "run-as", PAQUETE, "ls", "-lR", "files", "shared_prefs"))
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
    esperar(lambda: se_ve(f". {CORITO}"), 40, "abrir la versión nueva con el marcador")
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
    # Los coritos del servidor local se firman con una llave desechable.
    llave = Path(tempfile.mkdtemp()) / "llave.pem"
    publica = llave.with_name("publica.pem")
    subprocess.run(["openssl", "genpkey", "-algorithm", "EC", "-pkeyopt", "ec_paramgen_curve:P-256", "-out", llave], check=True)
    subprocess.run(["openssl", "pkey", "-in", llave, "-pubout", "-out", publica], check=True)
    nuevos = {c: compilar(f"{c}.apk", CODIGO_PRUEBA=str(c), LLAVE_PRUEBA=str(publica)).read_bytes() for c in (98, 99, 100)}
    copia = Path(tempfile.mkdtemp()) / "viejo"
    subprocess.run(["git", "fetch", "-q", "--depth=1", "origin", COMMIT_VIEJO], check=True)
    subprocess.run(["git", "worktree", "add", "-q", str(copia), COMMIT_VIEJO], check=True)
    viejo = compilar("viejo.apk", copia)
    respuestas = {}
    empezado, bajado = threading.Event(), threading.Event()
    demora = [0.5]
    # Cuántas veces se corta la conexión en medio de la descarga, y desde dónde se pidió seguir.
    cortes, seguidas = [0], []

    def publicar(codigo):
        datos = json.loads(Path("contenido/coritos.json").read_text(encoding="utf-8"))
        datos["version"] += codigo
        datos["app"] = {"codigo": codigo, "nombre": str(codigo), "url": f"{SERVIDOR}/app.apk",
                        "sha256": hashlib.sha256(nuevos[codigo]).hexdigest()}
        respuestas.update({"/archivo": firmar(json.dumps(datos, indent=1), llave).encode(), "/app.apk": nuevos[codigo],
                           "/ramas": f"003d{codigo:040x} refs/heads/main\n".encode()})
        empezado.clear()
        bajado.clear()

    class Servidor(BaseHTTPRequestHandler):
        def do_GET(self):
            cuerpo = respuestas.get(self.path) or respuestas["/archivo"]
            desde = int((re.match(r"bytes=(\d+)-", self.headers.get("Range") or "") or [0, 0])[1])
            if desde:
                seguidas.append(desde)
                self.send_response(206)
                self.send_header("Content-Range", f"bytes {desde}-{len(cuerpo) - 1}/{len(cuerpo)}")
                cuerpo = cuerpo[desde:]
            else:
                self.send_response(200)
            self.send_header("Content-Length", str(len(cuerpo)))
            self.end_headers()
            if self.path != "/app.apk":
                self.wfile.write(cuerpo)
                return
            # Despacio, para que dé tiempo a salir de la app en medio de la descarga.
            empezado.set()
            parte = len(cuerpo) // 20 + 1
            for i in range(0, len(cuerpo), parte):
                if cortes[0] and i >= parte * 5:
                    cortes[0] -= 1
                    self.close_connection = True
                    return
                self.wfile.write(cuerpo[i:i + parte])
                time.sleep(demora[0])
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
    time.sleep(3)
    actualizar_a_mano(98)
    comprobar_guardado()

    # La segunda se publica y se sale de la app en plena descarga: tiene que terminar igual.
    demora[0] = 2
    publicar(99)
    esperar(empezado.is_set, 60, "empezar a bajar la segunda versión")
    if int(adb("shell", "getprop", "ro.build.version.sdk")) >= 33:
        # Desde Android 13 hay que permitir las notificaciones.
        def permitir():
            vistos = textos()
            if "Allow" in vistos:
                captura("permiso-notificaciones")
                adb("shell", "input", "tap", *map(str, vistos["Allow"]))
            return "Allow" in vistos

        esperar(permitir, 15, "pedir permiso para notificar")
    esperar(lambda: any(re.search(r"Paso 1 de 2: bajando… \d+ %", visto) for visto in textos()), 15, "mostrar el porcentaje")
    captura("bajando")
    adb("shell", "input", "keyevent", "HOME")
    assert not bajado.is_set()
    esperar(bajado.is_set, 60, "terminar de bajar en segundo plano")
    # Nunca se instala sola: una notificación avisa que está lista, y al tocarla se actualiza.
    esperar(lambda: "99 está lista" in adb("shell", "dumpsys", "notification", "--noredact"), 20, "avisar que está lista")
    time.sleep(5)
    assert version_instalada() == 98, "Se instaló sin permiso"
    empezado.clear()
    adb("shell", "cmd", "statusbar", "expand-notifications")
    time.sleep(2)
    captura("notificacion")
    toque = next(centro for texto, centro in textos().items() if "99 está lista" in texto)
    adb("shell", "input", "tap", *map(str, toque))
    time.sleep(3)
    assert "Hay una versión nueva de la app" not in textos(), "Volvió a preguntar después de tocar la notificación"
    actualizar_a_mano(99)
    assert not empezado.is_set(), "Bajó dos veces la misma versión"
    comprobar_guardado()

    # Con la app abierta se instala tocando el botón. Si se cancela, lo dice y se puede tocar otra vez.
    # Mientras baja se corta internet dos veces: tiene que seguir desde donde quedó.
    demora[0] = 0.2
    cortes[0] = 2
    publicar(100)
    esperar(bajado.is_set, 60, "bajar la tercera versión")
    assert len(seguidas) == 2 and 0 < seguidas[0] < seguidas[1], f"No siguió desde donde quedó: {seguidas}"
    print("Siguió la descarga después de los cortes:", seguidas)

    # Con "Más tarde" no se instala al salir, no se vuelve a preguntar enseguida y el botón queda a mano.
    def mas_tarde():
        vistos = textos()
        if "Más tarde" in vistos:
            captura("tercera-pregunta")
            adb("shell", "input", "tap", *map(str, vistos["Más tarde"]))
            return True
        if "Entendido" in vistos:
            adb("shell", "input", "tap", *map(str, vistos["Entendido"]))
        return False

    esperar(mas_tarde, 60, "preguntar si actualizar ahora o más tarde")
    time.sleep(2)
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(10)
    assert version_instalada() == 99, "Se instaló sin permiso"
    adb("shell", "am", "force-stop", PAQUETE)
    abrir()
    esperar(lambda: "Actualizar" in textos(), 40, "dejar el botón para actualizar")
    # Más que lo que tarda en volver a consultar.
    time.sleep(25)
    assert "Más tarde" not in textos(), "Volvió a preguntar enseguida"
    captura("tercera-mas-tarde")
    print("Con \"Más tarde\" no se instaló ni insistió")

    def cancelar():
        vistos = {texto.lower(): centro for texto, centro in textos().items()}
        if any("se canceló la instalación" in texto for texto in vistos):
            return "bajarla con el navegador" in vistos
        for boton in ("cancel", "actualizar ahora", "actualizar"):
            if boton in vistos:
                captura(f"tercera-{boton}")
                adb("shell", "input", "tap", *map(str, vistos[boton]))
                time.sleep(2)
                break
        return False

    esperar(cancelar, 90, "decir que se canceló")
    captura("tercera-cancelada")
    assert version_instalada() == 99

    # Salir en medio, como cuando se abre la pantalla de Play Protect, no cancela la instalación.
    def pide_confirmar():
        vistos = {texto.lower(): centro for texto, centro in textos().items()}
        if "actualizar" in vistos and "cancel" not in vistos:
            adb("shell", "input", "tap", *map(str, vistos["actualizar"]))
            time.sleep(2)
        return "cancel" in vistos

    esperar(pide_confirmar, 40, "volver a pedir confirmación")
    for _ in range(2):
        adb("shell", "input", "keyevent", "HOME")
        time.sleep(3)
        abrir()
        time.sleep(3)
    captura("tercera-al-volver")
    esperar(lambda: any(t.lower() == "cancel" for t in textos()), 10, "seguir con la misma instalación al volver")
    actualizar_a_mano(100)
    # Android cerró la app para cambiarla: una notificación dice que ya se puede volver.
    esperar(lambda: "Ya está actualizada" in adb("shell", "dumpsys", "notification", "--noredact"), 20, "avisar que ya está actualizada")
    comprobar_guardado()

    # Un error que cierra la app queda anotado, sin mostrarle nada a la persona.
    adb("shell", "am", "crash", PAQUETE)
    time.sleep(3)
    abrir()
    esperar(lambda: "Favoritos" in textos(), 40, "abrir otra vez después de un error")
    time.sleep(3)
    captura("despues-de-un-error")
    assert not se_ve("error"), "Mostró un aviso del error"
    guardado = adb("shell", "run-as", PAQUETE, "cat", "files/registro.txt")
    print(guardado)
    assert "LA APP SE CERRÓ POR UN ERROR" in guardado and "at android." in guardado
    adb("shell", "input", "tap", *map(str, centro_de_boton("Ajustes")))
    for texto in ("Registro de la app", "Enviar registro"):
        esperar(lambda: texto in textos(), 20, f"mostrar {texto}")
        adb("shell", "input", "tap", *map(str, textos()[texto]))
    esperar(lambda: se_ve("registro-coritos.txt") or "Enviar registro" in textos() and "Registro de la app" not in textos(), 20, "elegir por dónde enviarlo")
    captura("error-enviar")

    for apk in SALIDA.glob("*.apk"):
        apk.unlink()


main()
