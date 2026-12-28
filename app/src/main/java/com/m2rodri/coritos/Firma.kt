package com.m2rodri.coritos

import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Comprueba que el archivo de coritos lo publicó el dueño de la app, y no alguien que entró a la cuenta de GitHub
 * o a la dirección de respaldo. La llave que firma no está en el repositorio; aquí solo está la que comprueba.
 *
 * La firma va en su propia línea del archivo y cubre todo lo demás, letra por letra: ver scripts/firmar.py.
 */
fun firmaValida(texto: String, llave: PublicKey): Boolean {
    val linea = LINEA_FIRMA.find(texto) ?: return false
    return try {
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(llave)
            update(texto.removeRange(linea.range).toByteArray())
            verify(deHexadecimal(linea.groupValues[1]))
        }
    } catch (_: GeneralSecurityException) {
        false
    }
}

fun leerLlave(hexadecimal: String): PublicKey =
    KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(deHexadecimal(hexadecimal)))

private val LINEA_FIRMA = Regex("^ *\"firma\": \"((?:[0-9a-f]{2})+)\",\n", RegexOption.MULTILINE)

private fun deHexadecimal(texto: String) = texto.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
