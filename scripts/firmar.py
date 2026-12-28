"""Firma contenido/coritos.json: python3 scripts/firmar.py ruta/a/la/llave.pem

Es lo último que se hace antes de publicar: cualquier cambio posterior, aunque sea un espacio, anula la firma.
Las apps instaladas ignoran el archivo si no está firmado con la pareja de scripts/llave-coritos.pem.
La llave que firma no se sube nunca al repositorio. Necesita openssl.
"""
import re
import subprocess
import sys
from pathlib import Path

CORITOS = Path("contenido/coritos.json")


def firmar(texto, llave):
    """Devuelve [texto] con su firma en la segunda línea, en lugar de la que tuviera."""
    texto = re.sub(r'(?m)^ *"firma": "[^"]*",\n', "", texto, count=1)
    if not texto.startswith("{\n"):
        sys.exit("El archivo tiene que empezar con una llave sola en la primera línea.")
    firma = subprocess.run(["openssl", "dgst", "-sha256", "-sign", str(llave)], input=texto.encode(),
                           check=True, capture_output=True).stdout
    return texto.replace("{\n", f'{{\n "firma": "{firma.hex()}",\n', 1)


if __name__ == "__main__":
    CORITOS.write_text(firmar(CORITOS.read_text(encoding="utf-8"), sys.argv[1]), encoding="utf-8")
    print("Firmado")
