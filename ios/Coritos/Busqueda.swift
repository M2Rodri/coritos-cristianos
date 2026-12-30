import Foundation

// Lo mismo que Busqueda.kt en Android.

/// Texto ya preparado para buscar, en bytes: así comparar es inmediato aunque haya cientos de canciones.
private typealias Bytes = [UInt8]

private extension Array where Element == UInt8 {
    func contiene(_ otro: [UInt8]) -> Bool {
        guard !otro.isEmpty else { return true }
        return withUnsafeBytes { a in otro.withUnsafeBytes { b in memmem(a.baseAddress!, a.count, b.baseAddress!, b.count) != nil } }
    }

    /// `palabra` entera, no como parte de otra. Los textos empiezan con un espacio.
    func tienePalabra(_ palabra: [UInt8]) -> Bool {
        let conEspacio = [espacio] + palabra
        return contiene(conEspacio + [espacio]) || ends(with: conEspacio)
    }

    func ends(with otro: [UInt8]) -> Bool { count >= otro.count && suffix(otro.count).elementsEqual(otro) }
}

private let espacio = UInt8(ascii: " ")

/// El texto de una canción, preparado una sola vez. Lo comparten las copias de la canción en distintas listas.
final class IndiceCancion: @unchecked Sendable {
    fileprivate struct Preparado {
        let grupo: String?
        let titulo: Bytes
        let comienzo: Bytes
        let todo: Bytes
        let pegado: Bytes
        /// Cómo suena cada palabra, para encontrarla aunque esté mal escrita.
        let sonidos: [Bytes]
    }

    private let candado = NSLock()
    private var guardado: Preparado?
    private let armar: () -> Preparado

    init(titulo: String, primeraLinea: String, letra: [String], grupo: String?) {
        armar = {
            // Empiezan con un espacio para buscar " palabra" y encontrar solo comienzos de palabra.
            let enTitulo = " " + paraBuscar(titulo)
            let todo = enTitulo + " " + paraBuscar(letra.map(textoPlano).joined(separator: " "))
            let palabras = Set(todo.split(separator: " "))
            return Preparado(
                grupo: grupo.map(paraBuscar),
                titulo: Bytes(enTitulo.utf8),
                comienzo: Bytes((" " + paraBuscar(primeraLinea)).utf8),
                todo: Bytes(todo.utf8),
                pegado: Bytes(todo.utf8.filter { $0 != espacio }),
                sonidos: Array(Set(palabras.map { sonido(Bytes($0.utf8)) }))
            )
        }
    }

    fileprivate var datos: Preparado {
        candado.lock()
        defer { candado.unlock() }
        if let guardado { return guardado }
        let nuevo = armar()
        guardado = nuevo
        return nuevo
    }

    /// Conviene hacerlo antes de que se escriba la primera letra, y fuera de la pantalla.
    func preparar() { _ = datos }
}

/// `parecidas` es `true` si nada coincide de verdad y solo se encontraron canciones con palabras similares;
/// `deOtros`, si en la lista no había nada y son de otros libros.
struct Hallazgo {
    var canciones: [Cancion]
    var parecidas = false
    var deOtros = false
}

/// Lo que la persona escribió, ya entendido: un número de canción o palabras en cualquier orden.
struct Consulta {
    let terminos: [String]
    private let numero: String?
    private let frase: Bytes
    private let enBytes: [Bytes]

    var vacia: Bool { terminos.isEmpty }

    init(_ texto: String) {
        // "salmo23" es "salmo 23", "1ra corintios" es "1 corintios" y "n° 35" es "35".
        let frase = paraBuscar(texto)
            .cambiando("\\b([1-3])(ra|er|ro|da|do|a|o)\\b", por: "$1")
            .cambiando("(?<=\\p{L})(?=\\d)|(?<=\\d)(?=\\p{L})", por: " ")
            .cambiando("^(n|no|nro|num|numero|corito|coro|ano) (?=\\d+$)", por: "")
        terminos = frase.split(separator: " ").map(String.init)
        if !frase.isEmpty, frase.allSatisfy(\.isNumber) {
            let sinCeros = frase.drop { $0 == "0" }
            numero = sinCeros.isEmpty ? "0" : String(sinCeros)
        } else {
            numero = nil
        }
        self.frase = Bytes(frase.utf8)
        enBytes = terminos.map { Bytes($0.utf8) }
    }

    /// Las canciones encontradas, primero las que mejor coinciden. En `otras` busca solo si en `canciones` no hay.
    func buscar(en canciones: [Cancion], otras: [Cancion] = []) -> Hallazgo {
        if vacia { return Hallazgo(canciones: canciones) }
        let sonidos = enBytes.map(sonido)
        for parecidas in [false, true] {
            if parecidas && numero != nil { break }
            for (donde, deOtros) in [(canciones, false), (otras, true)] {
                let halladas = ordenar(donde) { parecidas ? parecido($0, sonidos) : puntaje($0) }
                if !halladas.isEmpty { return Hallazgo(canciones: halladas, parecidas: parecidas, deOtros: deOtros) }
            }
        }
        return Hallazgo(canciones: [])
    }

    private func ordenar(_ canciones: [Cancion], _ puntaje: (Cancion) -> Int?) -> [Cancion] {
        canciones.enumerated()
            .compactMap { i, cancion in puntaje(cancion).map { (puntos: $0, i: i, cancion: cancion) } }
            .sorted { ($0.puntos, $0.i) < ($1.puntos, $1.i) }
            .map(\.cancion)
    }

    /// Menos es mejor; `nil` si no coincide.
    private func puntaje(_ cancion: Cancion) -> Int? {
        if let numero { return puntajeNumero(cancion, numero) }
        return puntajePalabras(cancion)
    }

    private func puntajeNumero(_ cancion: Cancion, _ numero: String) -> Int? {
        let propio = cancion.numero.map(String.init)
        if propio == numero { return 0 }
        if cancion.numeroEnLibro.map(String.init) == numero { return 1 }
        if propio?.hasPrefix(numero) == true { return 2 }
        let i = cancion.indice.datos
        if i.grupo == numero { return 3 }
        if i.titulo.tienePalabra(Bytes(numero.utf8)) { return 4 }
        if i.todo.tienePalabra(Bytes(numero.utf8)) { return 5 }
        return nil
    }

    private func puntajePalabras(_ cancion: Cancion) -> Int? {
        let i = cancion.indice.datos
        let inicio = [espacio] + frase
        let propio = cancion.numero.map { Bytes(String($0).utf8) }
        let puntos: Int
        if i.titulo.starts(with: inicio) {
            puntos = 0
        } else if i.comienzo.starts(with: inicio) {
            puntos = 1
        } else if i.titulo.contiene(inicio) {
            puntos = 2
        } else if enBytes.allSatisfy({ i.titulo.contiene([espacio] + $0) }) {
            puntos = 3
        } else if frase.count == 1 {
            // Con una sola letra, casi todas las canciones tienen alguna palabra que empieza así.
            return nil
        } else if i.todo.contiene(inicio) {
            puntos = 4
        } else if enBytes.allSatisfy({ i.todo.contiene([espacio] + $0) || $0 == propio }) {
            puntos = 5
        } else if frase.count >= 3, i.pegado.contiene(frase.filter { $0 != espacio }) {
            // En medio de una palabra, o con los espacios puestos de otra manera.
            puntos = 6
        } else {
            return nil
        }
        // Entre dos que coinciden igual, va antes la que tiene las palabras completas: "salmos 2" antes que "salmos 23".
        return puntos * 2 + (enBytes.allSatisfy { i.todo.tienePalabra($0) } ? 0 : 1)
    }

    private func parecido(_ cancion: Cancion, _ buscados: [Bytes]) -> Int? {
        let sonidos = cancion.indice.datos.sonidos
        var total = 0
        for buscado in buscados {
            let esNumero = buscado.first.map { (48...57).contains($0) } ?? true
            let permitidas = buscado.count < 4 || esNumero ? 0 : buscado.count < 8 ? 1 : 2
            var mejor = permitidas + 1
            for palabra in sonidos where mejor > 0 {
                mejor = min(mejor, diferencias(buscado, palabra, maximo: permitidas))
            }
            if mejor > permitidas { return nil }
            total += mejor
        }
        return total
    }

    /// Si `palabra`, tal como está en la canción, es una de las buscadas.
    func incluye(_ palabra: String) -> Bool {
        let preparada = paraBuscar(palabra)
        return terminos.contains { preparada.hasPrefix($0) }
    }

    /// La línea que conviene mostrar en la lista: la que tiene lo que se buscó o, si está en el título, la primera.
    func linea(de cancion: Cancion) -> String {
        let enTitulo = cancion.indice.datos.titulo
        if vacia || numero != nil || enBytes.allSatisfy({ enTitulo.contiene([espacio] + $0) }) { return cancion.primeraLinea }
        var mejor: (puntos: Int, linea: String) = (0, cancion.primeraLinea)
        for original in cancion.letra {
            let linea = textoPlano(sinMarca(original)).recortado
            let preparada = Bytes((" " + paraBuscar(linea)).utf8)
            let puntos = enBytes.filter { preparada.contiene([espacio] + $0) }.count * 2
                + (preparada.contiene([espacio] + frase) ? 1 : 0)
            if puntos > mejor.puntos { mejor = (puntos, linea) }
        }
        return mejor.linea
    }

    /// Dónde están en `texto` las palabras buscadas, para verlas en color.
    func resaltar(_ texto: String) -> [Range<String.Index>] {
        if vacia { return [] }
        let todo = NSRange(texto.startIndex..., in: texto)
        return PALABRA.matches(in: texto, range: todo).compactMap { Range($0.range, in: texto) }
            .filter { incluye(String(texto[$0])) }
    }
}

/// Una palabra con sus apóstrofos y tildes.
private let PALABRA = try! NSRegularExpression(pattern: "[\\p{L}\\p{Nd}\\p{Mn}'’‘´`ʼªº°]+")

private let APOSTROFOS_Y_ORDINALES = Set("'’‘´`ʼªº°".unicodeScalars)

/// Quita mayúsculas, tildes, apóstrofos y signos, para que se encuentre aunque se escriba distinto.
func paraBuscar(_ texto: String) -> String {
    var sinApostrofos = String.UnicodeScalarView()
    for c in texto.unicodeScalars where !APOSTROFOS_Y_ORDINALES.contains(c) { sinApostrofos.append(c) }
    var salida = String.UnicodeScalarView()
    var separar = false
    for c in String(sinApostrofos).decomposedStringWithCanonicalMapping.unicodeScalars {
        switch c.properties.generalCategory {
        case .nonspacingMark:
            continue
        case .uppercaseLetter, .lowercaseLetter, .titlecaseLetter, .modifierLetter, .otherLetter, .decimalNumber:
            if separar && !salida.isEmpty { salida.append(" ") }
            separar = false
            salida.append(contentsOf: c.properties.lowercaseMapping.unicodeScalars)
        default:
            separar = true
        }
    }
    return String(salida)
}

/// Iguala las letras que se confunden al escribir: "b" y "v", "s", "c" y "z", "ll" e "y", la "h"...
private func sonido(_ palabra: Bytes) -> Bytes {
    var p = palabra
    func cambiar(_ de: String, _ por: String, antesDeEI: Bool = false) {
        let de = Bytes(de.utf8)
        var salida = Bytes()
        var i = 0
        while i < p.count {
            let fin = i + de.count
            let sigue = !antesDeEI || (fin < p.count && (p[fin] == UInt8(ascii: "e") || p[fin] == UInt8(ascii: "i")))
            if sigue, fin <= p.count, p[i..<fin].elementsEqual(de) {
                salida += Bytes(por.utf8)
                i = fin
            } else {
                salida.append(p[i])
                i += 1
            }
        }
        p = salida
    }
    cambiar("ch", "x")
    cambiar("hu", "w")
    cambiar("h", "")
    cambiar("ll", "y")
    cambiar("c", "s", antesDeEI: true)
    cambiar("g", "j", antesDeEI: true)
    cambiar("qu", "k", antesDeEI: true)
    cambiar("c", "k")
    cambiar("q", "k")
    cambiar("v", "b")
    cambiar("z", "s")
    // Las letras repetidas quedan en una.
    var salida = Bytes()
    for letra in p where salida.last != letra { salida.append(letra) }
    return salida
}

/// Cuántas letras hay que cambiar, poner o quitar en `buscado` para que `palabra` empiece así.
private func diferencias(_ buscado: Bytes, _ palabra: Bytes, maximo: Int) -> Int {
    if palabra.starts(with: buscado) { return 0 }
    if maximo == 0 || palabra.count < buscado.count - maximo { return maximo + 1 }
    var fila = Array(0...palabra.count)
    for i in 1...buscado.count {
        var nueva = fila
        nueva[0] = i
        var menor = i
        for j in 0..<palabra.count {
            let cambio = fila[j] + (buscado[i - 1] == palabra[j] ? 0 : 1)
            nueva[j + 1] = min(cambio, fila[j + 1] + 1, nueva[j] + 1)
            menor = min(menor, nueva[j + 1])
        }
        fila = nueva
        if menor > maximo { return maximo + 1 }
    }
    return fila.min()!
}

private extension String {
    func cambiando(_ expresion: String, por nuevo: String) -> String {
        replacingOccurrences(of: expresion, with: nuevo, options: .regularExpression)
    }
}
