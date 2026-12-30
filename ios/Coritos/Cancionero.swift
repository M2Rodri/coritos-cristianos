import Foundation

// Lo mismo que Cancionero.kt en Android: lee contenido/coritos.json y arma las listas.

/// Una canción. Cada elemento de `letra` es una línea; una línea vacía separa estrofas.
/// Lo que va antes de un tabulador es la marca del margen ("*", "Coro:", "1."). El texto admite `<b>` e `<i>`.
struct Cancion: Identifiable, Equatable {
    let id: String
    var numero: Int?
    let titulo: String
    let letra: [String]
    let grupo: String?
    var libro: String?
    var numeroEnLibro: Int?
    /// El título de la parte de la lista en la que va, si tiene.
    var seccion: String?
    /// Si la lista muestra debajo el libro.
    var decirLibro = false
    /// Si se muestra con el audio y el tono arriba y el autor abajo.
    let comoHimnario: Bool
    let audio: URL?
    /// Si su letra se ve con el tipo de letra del himnario impreso.
    let tipoDeLibro: Bool

    let primeraLinea: String
    let autor: String?
    /// Con qué música se canta: "Tono: Mensajes 834". Alguna tiene dos.
    let tonos: [String]
    /// La letra sin el tono ni el autor.
    let soloLetra: [String]
    let indice: IndiceCancion

    init(id: String, numero: Int?, titulo: String, letra: [String], grupo: String?,
         comoHimnario: Bool, audio: URL?, tipoDeLibro: Bool) {
        self.id = id
        self.numero = numero
        self.titulo = titulo
        self.letra = letra
        self.grupo = grupo
        self.comoHimnario = comoHimnario
        self.audio = audio
        self.tipoDeLibro = tipoDeLibro
        seccion = grupo.map(nombreGrupo)

        // Las líneas sin tabulador son indicaciones, no letra: solo si no hay otra cosa.
        let ordenadas = letra.filter { $0.contains("\t") } + letra.filter { !$0.contains("\t") }
        primeraLinea = ordenadas.lazy.map { textoPlano(sinMarca($0)).recortado }.first { !$0.isEmpty } ?? ""

        // Las líneas en cursiva de arriba de la letra: el tono y el autor.
        let arriba = letra.prefix { !$0.isEmpty }
        let encabezado = arriba.allSatisfy { $0.hasPrefix("<i>") && $0.hasSuffix("</i>") }
            ? arriba.map { textoPlano($0).recortado } : []
        // Lo que tiene números es el tono, aunque no lo diga: "H. y C. 477".
        let ultima = encabezado.last
        let autor = ultima.flatMap { $0.hasPrefix("Tono") || $0.contains(where: \.isNumber) ? nil : $0 }
        self.autor = autor
        tonos = encabezado.filter { $0 != autor }
        soloLetra = Array(letra.dropFirst(encabezado.count).drop { $0.isEmpty })
        indice = IndiceCancion(titulo: titulo, primeraLinea: primeraLinea, letra: letra, grupo: grupo)
    }

    var tituloCompleto: String { numero.map { "\($0). \(titulo)" } ?? titulo }

    /// De dónde viene, con el número que tiene allí.
    var origen: String? {
        libro.map { nombre in numeroEnLibro.map { "\(nombre), n.º \($0)" } ?? nombre }
    }

    /// Con qué letra empieza el título, sin contar números ni signos: "1ª Corintios" va en la C.
    var inicial: String? {
        let limpio = titulo.replacingOccurrences(of: "^\\d(ª|°|ra|da)\\s", with: "", options: .regularExpression)
        return paraBuscar(limpio).first(where: \.isLetter).map { String($0).uppercased() }
    }

    static func == (a: Cancion, b: Cancion) -> Bool {
        a.id == b.id && a.numero == b.numero && a.titulo == b.titulo && a.letra == b.letra && a.grupo == b.grupo
            && a.libro == b.libro && a.numeroEnLibro == b.numeroEnLibro && a.seccion == b.seccion
            && a.decirLibro == b.decirLibro && a.comoHimnario == b.comoHimnario && a.audio == b.audio
            && a.tipoDeLibro == b.tipoDeLibro
    }
}

/// El nombre de un grupo para mostrar: si es un año, lo dice.
func nombreGrupo(_ grupo: String) -> String {
    grupo.count == 4 && grupo.allSatisfy(\.isNumber) ? "Año \(grupo)" : grupo
}

/// Un dibujo de 24 x 24, con sus trazos escritos como en un SVG. `lleno` se ve cuando se está en esa sección.
struct Icono: Equatable {
    let dibujo: String
    let lleno: String
}

/// Una lista de canciones, o una sección con álbumes si `albumes` no es `nil`.
struct Coleccion: Identifiable, Equatable {
    var id: String
    var nombre: String
    var canciones: [Cancion] = []
    var detalle: String?
    var albumes: [Coleccion]?
    /// El título del libro impreso, si la lista se llama de otra manera.
    var libro: String?
    /// Cómo se llama cada una de sus canciones.
    var cada = "corito"
    /// `true` en una sección con sus propios libros, como la de quechua, que no van en la lista general.
    var aparte = false
    var icono: Icono?

    var titulo: String { libro ?? nombre }
    /// "Himnos".
    var clase: String { cada.prefix(1).uppercased() + cada.dropFirst() + "s" }
    /// "1 corito", "188 himnos".
    var cuantas: String { total == 1 ? "1 \(cada)" : "\(total) \(cada)s" }
    var total: Int { canciones.count + (albumes ?? []).reduce(0) { $0 + $1.total } }

    /// Si se puede ir a una canción por su número.
    var numerada: Bool {
        !canciones.isEmpty && canciones.allSatisfy { $0.numero != nil } && Set(canciones.map(\.numero)).count == canciones.count
    }

    fileprivate func comoLibro() -> Coleccion {
        var copia = self
        copia.id = "libro-" + id
        copia.nombre = titulo
        return copia
    }
}

/// Una tarjeta de "Acerca de la app".
struct Ficha: Equatable {
    let titulo: String?
    let texto: [String]
    let centrada: Bool
}

/// El mensaje que sale al abrir la app, una sola vez. Con otro `id` vuelve a salir.
struct Bienvenida: Equatable {
    let id: String
    let titulo: String
    let texto: [String]
    let boton: String
}

/// Cómo se ve la lista general. Viene en el archivo de coritos: está explicado en el README.
struct FormaDeLista {
    enum Titulos: String { case ninguno, libro, letra }
    var orden: [String] = []
    var titulos = Titulos.libro
    var libro = false
    var numerosDelLibro = false
    var completa = false
}

struct Cancionero {
    let version: Int
    /// Lo que dice "Acerca de la app".
    let presentacion: [Ficha]
    let lista: FormaDeLista
    let bienvenida: Bienvenida?
    /// Cada libro con sus propias canciones y sus propios números. Ninguna canción está en dos.
    let libros: [Coleccion]
    /// Las canciones de todos los libros, menos los que van aparte, como dice `lista`.
    let general: Coleccion
    /// Las de la lista general y las de los libros que van aparte, que dicen de cuál son.
    let todas: [Cancion]
    /// Lo que se ve en el menú.
    let secciones: [Coleccion]
    private let aparte: [Coleccion]

    /// Todas las listas que se pueden abrir.
    var listas: [Coleccion] { secciones.flatMap { [$0] + ($0.albumes ?? []) } }

    init(version: Int, presentacion: [Ficha], lista: FormaDeLista, bienvenida: Bienvenida?, colecciones: [Coleccion]) throws {
        guard let primera = colecciones.first else { throw ErrorDeLectura.sinCanciones }
        let libros = colecciones.flatMap { $0.albumes ?? [$0.comoLibro()] }
        let aparte = colecciones.filter(\.aparte).flatMap { $0.albumes ?? [] }
        guard libros.contains(where: { !$0.canciones.isEmpty }) else { throw ErrorDeLectura.sinCanciones }

        let idsAparte = Set(aparte.map(\.id))
        let juntas = libros.filter { !idsAparte.contains($0.id) }.flatMap { libro in
            libro.canciones.map { original -> Cancion in
                var cancion = original
                switch lista.titulos {
                case .ninguno: cancion.seccion = nil
                case .libro: cancion.seccion = [libro.nombre, original.seccion].compactMap { $0 }.joined(separator: " · ")
                case .letra: cancion.seccion = original.inicial
                }
                cancion.libro = libro.nombre
                cancion.numeroEnLibro = original.numero
                cancion.decirLibro = lista.libro
                return cancion
            }
        }
        let lugar = Dictionary(lista.orden.enumerated().map { ($1, $0) }, uniquingKeysWith: { $1 })
        // Las que no están en el orden van al final, como vinieron.
        var ordenadas = juntas.enumerated().sorted {
            (lugar[$0.element.id] ?? Int.max, $0.offset) < (lugar[$1.element.id] ?? Int.max, $1.offset)
        }.map(\.element)
        if !lista.numerosDelLibro {
            for i in ordenadas.indices { ordenadas[i].numero = i + 1 }
        }
        let general = Coleccion(id: primera.id, nombre: primera.nombre, canciones: ordenadas, icono: primera.icono)

        let sueltos = colecciones.filter { $0.albumes == nil }.map { $0.comoLibro() }
        var conAlbumes = colecciones.filter { $0.albumes != nil }
        if !conAlbumes.isEmpty { conAlbumes[0].albumes = sueltos + (conAlbumes[0].albumes ?? []) }

        self.version = version
        self.presentacion = presentacion
        self.lista = lista
        self.bienvenida = bienvenida
        self.libros = libros
        self.aparte = aparte
        self.general = general
        todas = ordenadas + aparte.flatMap { libro in
            libro.canciones.map { original -> Cancion in
                var cancion = original
                cancion.libro = libro.nombre
                cancion.numeroEnLibro = original.numero
                cancion.decirLibro = true
                return cancion
            }
        }
        secciones = [general] + conAlbumes

        let ids = libros.flatMap { $0.canciones.map(\.id) } + listas.map { "lista " + $0.id }
        guard Set(ids).count == ids.count else { throw ErrorDeLectura.idsRepetidos }
    }

    /// La lista en la que está la canción: la general o la de su libro, si va aparte.
    func listaDe(_ id: String) -> Coleccion {
        aparte.first { $0.canciones.contains { $0.id == id } } ?? general
    }

    /// Los libros con canciones que no estaban en `anterior`, solo con esas canciones.
    func nuevasDesde(_ anterior: Cancionero) -> [Coleccion] {
        let conocidas = Set(anterior.libros.flatMap { $0.canciones.map(\.id) })
        return libros.compactMap { libro in
            var copia = libro
            copia.canciones = libro.canciones.filter { !conocidas.contains($0.id) }
            return copia.canciones.isEmpty ? nil : copia
        }
    }
}

// MARK: - Lectura

enum ErrorDeLectura: Error { case formatoDesconocido, sinCanciones, sinLetra, idsRepetidos }

/// Lee el archivo de canciones. Lanza un error si está dañado o es de un formato que esta app no conoce.
func leerCancionero(_ datos: Data) throws -> Cancionero {
    let archivo = try JSONDecoder().decode(ArchivoJSON.self, from: datos)
    guard archivo.formato == 1 else { throw ErrorDeLectura.formatoDesconocido }
    return try Cancionero(
        version: archivo.version,
        presentacion: archivo.presentacion ?? [Ficha(titulo: nil, texto: archivo.acerca, centrada: false)],
        lista: archivo.lista,
        bienvenida: archivo.bienvenida,
        colecciones: archivo.colecciones.map { try $0.coleccion(himnario: $0.aparte ?? false, tipoDeLibro: $0.aparte ?? false) }
    )
}

private struct ArchivoJSON: Decodable {
    let formato: Int
    let version: Int
    let acerca: [String]
    let colecciones: [ColeccionJSON]
    let presentacion: [Ficha]?
    let lista: FormaDeLista
    let bienvenida: Bienvenida?

    enum Claves: String, CodingKey { case formato, version, acerca, colecciones, presentacion, lista, bienvenida }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: Claves.self)
        formato = try c.decode(Int.self, forKey: .formato)
        version = try c.decode(Int.self, forKey: .version)
        acerca = try c.decode([String].self, forKey: .acerca)
        colecciones = try c.decode([ColeccionJSON].self, forKey: .colecciones)
        // Un error aquí no puede dejar a nadie sin coritos.
        let fichas = (try? c.decode([FichaJSON].self, forKey: .presentacion)) ?? []
        presentacion = fichas.isEmpty ? nil
            : fichas.map { Ficha(titulo: $0.titulo, texto: $0.texto, centrada: $0.centrada ?? false) }
        lista = (try? c.decode(ListaJSON.self, forKey: .lista))?.forma ?? FormaDeLista()
        bienvenida = (try? c.decode(BienvenidaJSON.self, forKey: .bienvenida))
            .map { Bienvenida(id: $0.id, titulo: $0.titulo, texto: $0.texto, boton: $0.boton ?? "Empezar") }
    }
}

private struct FichaJSON: Decodable {
    let titulo: String?
    let texto: [String]
    let centrada: Bool?
}

private struct BienvenidaJSON: Decodable {
    let id: String
    let titulo: String
    let texto: [String]
    let boton: String?
}

private struct ListaJSON: Decodable {
    let orden: [String]?
    let titulos: String?
    let libro: Bool?
    let numeros: String?
    let completa: Bool?

    var forma: FormaDeLista {
        FormaDeLista(
            orden: orden ?? [],
            titulos: FormaDeLista.Titulos(rawValue: titulos?.lowercased() ?? "") ?? .libro,
            libro: libro ?? false,
            numerosDelLibro: numeros == "libro",
            completa: completa ?? false
        )
    }
}

private struct ColeccionJSON: Decodable {
    struct IconoJSON: Decodable {
        let dibujo: String?
        let lleno: String?
    }

    let id: String
    let nombre: String
    let libro: String?
    let detalle: String?
    let cada: String?
    let aparte: Bool?
    let diseno: String?
    let tipoDeLetra: String?
    let icono: IconoJSON?
    let canciones: [CancionJSON]?
    let albumes: [ColeccionJSON]?

    /// `himnario` y `tipoDeLibro` son el diseño y el tipo de letra de la sección; cada libro puede decir otros.
    func coleccion(himnario: Bool, tipoDeLibro: Bool) throws -> Coleccion {
        let himnario = diseno.map { $0 == "himnario" } ?? himnario
        let tipoDeLibro = tipoDeLetra.map { $0 == "libro" } ?? tipoDeLibro
        var propio: Icono?
        if let dibujo = icono?.dibujo, let lleno = icono?.lleno { propio = Icono(dibujo: dibujo, lleno: lleno) }
        return Coleccion(
            id: id,
            nombre: nombre,
            canciones: try (canciones ?? []).map { try $0.cancion(himnario: himnario, tipoDeLibro: tipoDeLibro) },
            detalle: detalle,
            albumes: try albumes?.map { try $0.coleccion(himnario: himnario, tipoDeLibro: tipoDeLibro) },
            libro: libro,
            cada: cada ?? "corito",
            aparte: aparte ?? false,
            icono: propio
        )
    }
}

private struct CancionJSON: Decodable {
    let id: String
    let numero: Int?
    let titulo: String
    let letra: [String]
    let grupo: String?
    let audio: String?

    func cancion(himnario: Bool, tipoDeLibro: Bool) throws -> Cancion {
        guard letra.contains(where: { !$0.recortado.isEmpty }) else { throw ErrorDeLectura.sinLetra }
        return Cancion(
            id: id, numero: numero, titulo: titulo, letra: letra, grupo: grupo, comoHimnario: himnario,
            audio: audio.flatMap { $0.hasPrefix("https://") ? URL(string: $0) : nil }, tipoDeLibro: tipoDeLibro
        )
    }
}

// MARK: - Texto con estilo

/// Parte de una línea con un mismo estilo.
struct Tramo: Equatable {
    let texto: String
    let negrita: Bool
    let cursiva: Bool
}

func tramos(_ linea: String) -> [Tramo] {
    var resultado: [Tramo] = []
    var negrita = false
    var cursiva = false
    var pendiente = ""
    func agregar() {
        guard !pendiente.isEmpty else { return }
        let texto = pendiente.replacingOccurrences(of: "&lt;", with: "<").replacingOccurrences(of: "&amp;", with: "&")
        resultado.append(Tramo(texto: texto, negrita: negrita, cursiva: cursiva))
        pendiente = ""
    }
    var resto = Substring(linea)
    while let c = resto.first {
        if c == "<", let etiqueta = ["<b>", "</b>", "<i>", "</i>"].first(where: { resto.hasPrefix($0) }) {
            agregar()
            switch etiqueta {
            case "<b>": negrita = true
            case "</b>": negrita = false
            case "<i>": cursiva = true
            default: cursiva = false
            }
            resto = resto.dropFirst(etiqueta.count)
        } else {
            pendiente.append(c)
            resto = resto.dropFirst()
        }
    }
    agregar()
    return resultado
}

func textoPlano(_ linea: String) -> String {
    linea.contains("<") || linea.contains("&") ? tramos(linea).map(\.texto).joined() : linea
}

/// Lo que va después del tabulador; toda la línea, si no tiene.
func sinMarca(_ linea: String) -> String {
    linea.firstIndex(of: "\t").map { String(linea[linea.index(after: $0)...]) } ?? linea
}

extension String {
    var recortado: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
