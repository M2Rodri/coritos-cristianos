import CryptoKit
import XCTest
@testable import Coritos

private let publicado = try! Data(contentsOf: Bundle.main.url(forResource: "coritos", withExtension: "json")!)
private let cancionero = try! leerCancionero(publicado)

final class CancioneroPruebas: XCTestCase {
    func testLeeLoPublicado() throws {
        let cruda = try XCTUnwrap(JSONSerialization.jsonObject(with: publicado) as? [String: Any])
        let colecciones = try XCTUnwrap(cruda["colecciones"] as? [[String: Any]])
        let libros = colecciones.flatMap { $0["albumes"] as? [[String: Any]] ?? [$0] }
        let ids = libros.flatMap { ($0["canciones"] as? [[String: Any]] ?? []).compactMap { $0["id"] as? String } }
        XCTAssertGreaterThan(ids.count, 800)
        XCTAssertEqual(Set(cancionero.todas.map(\.id)), Set(ids))
        XCTAssertEqual(cancionero.todas.count, ids.count)
        XCTAssertEqual(cancionero.general.canciones.compactMap(\.numero), Array(1...cancionero.general.canciones.count))
        XCTAssertNotNil(cancionero.bienvenida)
        for cancion in cancionero.todas { XCTAssertFalse(cancion.primeraLinea.isEmpty, cancion.id) }
    }

    /// Ninguna letra puede perder ni cambiar nada al mostrarse: se comparan todas con el archivo.
    func testLasLetrasQuedanTalCual() throws {
        for cancion in cancionero.todas {
            for linea in cancion.letra {
                var esperado = linea
                for etiqueta in ["<b>", "</b>", "<i>", "</i>"] { esperado = esperado.replacingOccurrences(of: etiqueta, with: "") }
                esperado = esperado.replacingOccurrences(of: "&lt;", with: "<").replacingOccurrences(of: "&amp;", with: "&")
                XCTAssertEqual(textoPlano(linea), esperado, cancion.id)
            }
            XCTAssertEqual(cancion.letra.suffix(cancion.soloLetra.count), cancion.soloLetra[...], cancion.id)
        }
    }

    func testTonoYAutor() throws {
        let himno = try XCTUnwrap(cancionero.todas.first { $0.id == "himno-quechua-001" })
        XCTAssertEqual(himno.tonos, ["Tono: H. E. mi bemol Eb"])
        XCTAssertEqual(himno.autor, "G. A.")
        XCTAssertEqual(himno.soloLetra.first, "\tCristo Diospa Churin")
        XCTAssertTrue(himno.comoHimnario && himno.tipoDeLibro)
    }

    func testEstanLosTiposDeLetraYLosDibujos() {
        for nombre in ["Tinos-Regular", "Tinos-Bold", "Tinos-Italic", "Tinos-BoldItalic"] {
            XCTAssertNotNil(UIFont(name: nombre, size: 18), nombre)
        }
        for icono in [Dibujo.libro, Dibujo.album, Dibujo.quechua, Dibujo.corazon] + cancionero.secciones.compactMap(\.icono) {
            XCTAssertNotNil(trazo(icono.dibujo))
            XCTAssertNotNil(trazo(icono.lleno))
        }
        XCTAssertFalse(Dibujo.hojas.isEmpty)
        XCTAssertNil(trazo("hola"))
    }

    func testUnArchivoDanadoNoSirve() {
        XCTAssertThrowsError(try leerCancionero(Data("{}".utf8)))
        XCTAssertThrowsError(try leerCancionero(publicado.prefix(1000)))
    }
}

/// Las mismas búsquedas que se prueban en Android (BusquedaTest.kt).
final class BusquedaPruebas: XCTestCase {
    private let coritos = cancionero.libros.first { $0.id == "libro-coritos" }!.canciones

    private func buscar(_ texto: String) -> Hallazgo { Consulta(texto).buscar(en: coritos) }
    private func titulos(_ texto: String) -> [String] { buscar(texto).canciones.map(\.titulo) }

    func testPorNumero() {
        for texto in ["35", "035", "#35", "n° 35", "corito 35"] {
            XCTAssertEqual(buscar(texto).canciones.first?.numero, 35, texto)
        }
        XCTAssertEqual(buscar("23").canciones.prefix(3).map(\.numero), [23, 230, 231])
        XCTAssertTrue(titulos("23").contains("Salmos 23:1 a 6 (#1)"))
        XCTAssertTrue(buscar("999").canciones.isEmpty)
    }

    func testPorAnio() {
        let album = cancionero.listas.first { $0.id == "sucre-2026" }!.canciones
        for texto in ["2013", "año 2013"] {
            XCTAssertEqual(Consulta(texto).buscar(en: album).canciones, album.filter { $0.grupo == "2013" }, texto)
        }
    }

    func testEnOtrosLibros() {
        let libro = cancionero.libros[0]
        let otras = cancionero.general.canciones.filter { $0.libro != libro.nombre }
        let enOtro = Consulta("salvawanna").buscar(en: libro.canciones, otras: otras)
        XCTAssertTrue(enOtro.deOtros)
        XCTAssertEqual(enOtro.canciones.first?.origen, "Cantando y alabando al Señor, n.º 21")
        XCTAssertFalse(Consulta("salmo 23").buscar(en: libro.canciones, otras: otras).deOtros)
    }

    func testSinTildesNiApostrofos() {
        XCTAssertEqual(titulos("JAP'INANKUPAJ").first, "1ª Timoteo 1:15 (#2)")
        XCTAssertEqual(titulos("exodo").first, "Éxodo 3:2 a 5")
        XCTAssertEqual(titulos("1ra corintios 13").first, "1ª Corintios 13:1 a 8")
        XCTAssertEqual(titulos("salmo23").first, "Salmos 23:1 a 6 (#1)")
        XCTAssertEqual(titulos("juan 3:16").first, "San Juan 3:16 (#1)")
        XCTAssertEqual(Array(titulos("g").prefix(2)), ["Génesis 1:1", "Gálatas 2:20"])
    }

    func testPalabrasYParecidos() {
        XCTAssertTrue(titulos("nada pastor jehova").contains("Salmos 23:1 a 6 (#1)"))
        XCTAssertEqual(titulos("zarza ardia").first, "Éxodo 3:2 a 5")
        let hallazgo = buscar("jeoba es mi pastor")
        XCTAssertTrue(hallazgo.parecidas)
        XCTAssertEqual(hallazgo.canciones.first?.titulo, "Salmos 23:1 a 6 (#1)")
        XCTAssertFalse(buscar("jehova").parecidas)
        XCTAssertTrue(buscar("xyzw").canciones.isEmpty)
        XCTAssertEqual(buscar("  ").canciones, coritos)
        let consulta = Consulta("oro afinado")
        XCTAssertTrue(consulta.linea(de: consulta.buscar(en: coritos).canciones[0]).contains("oro afinado"))
    }
}

/// Responde en lugar de internet.
private final class Servidor: URLProtocol {
    static var respuestas: [String: (Int, Data)] = [:]

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        guard let (codigo, datos) = Self.respuestas[request.url!.host!] else {
            client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet))
            return
        }
        let respuesta = HTTPURLResponse(url: request.url!, statusCode: codigo, httpVersion: nil, headerFields: ["ETag": "e"])!
        client?.urlProtocol(self, didReceive: respuesta, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: datos)
        client?.urlProtocolDidFinishLoading(self)
    }
}

final class RepositorioPruebas: XCTestCase {
    private let llave = P256.Signing.PrivateKey()
    private var carpeta: URL!
    private var repositorio: Repositorio!

    override func setUp() {
        carpeta = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let ajustes = URLSessionConfiguration.ephemeral
        ajustes.protocolClasses = [Servidor.self]
        let fuente = Fuente(
            ramas: URL(string: "https://ramas/")!, archivo: { URL(string: "https://archivo/\($0)")! },
            respaldo: URL(string: "https://respaldo/")!, llave: llave.publicKey
        )
        repositorio = Repositorio(carpeta: carpeta, fuente: fuente, incluido: { publicado }, sesion: URLSession(configuration: ajustes))
        Servidor.respuestas = [:]
    }

    /// El archivo con otra versión y sin su último corito... o firmado por otro.
    private func archivo(version: Int, firmaCon otra: P256.Signing.PrivateKey? = nil) throws -> Data {
        var texto = String(decoding: publicado, as: UTF8.self)
            .replacingOccurrences(of: "(?m)^ *\"firma\": \"[^\"]*\",\n", with: "", options: .regularExpression)
        texto = texto.replacingOccurrences(of: "\"version\": \(cancionero.version)", with: "\"version\": \(version)")
        let firma = try (otra ?? llave).signature(for: Data(texto.utf8)).derRepresentation.map { String(format: "%02x", $0) }.joined()
        return Data(("{\n \"firma\": \"\(firma)\",\n" + texto.dropFirst(2)).utf8)
    }

    private func buscar() async throws -> Resultado {
        await repositorio.buscarActualizacion(actual: try repositorio.cargar().version, alInstante: false)
    }

    /// El archivo que va en la app tiene que valer con la llave de verdad.
    func testLaFirmaDeLoPublicado() throws {
        let pem = try String(contentsOf: Bundle.main.url(forResource: "llave-coritos", withExtension: "pem")!, encoding: .utf8)
        let verdadera = try P256.Signing.PublicKey(pemRepresentation: pem)
        XCTAssertTrue(firmaValida(publicado, llave: verdadera))
        XCTAssertFalse(firmaValida(publicado + Data(" ".utf8), llave: verdadera))
        XCTAssertFalse(firmaValida(publicado, llave: llave.publicKey))
    }

    func testBajaYGuardaLoNuevo() async throws {
        Servidor.respuestas["archivo"] = (200, try archivo(version: 9000))
        guard case .nuevo(let nuevo) = try await buscar() else { return XCTFail("No llegó") }
        XCTAssertEqual(nuevo.version, 9000)
        XCTAssertEqual(try repositorio.cargar().version, 9000)
        Servidor.respuestas["archivo"] = (304, Data())
        guard case .sinCambios = try await buscar() else { return XCTFail("Tenía que decir que no hay cambios") }
    }

    func testIgnoraLoQueNoSirve() async throws {
        for malo in [try archivo(version: 9000, firmaCon: P256.Signing.PrivateKey()), try archivo(version: 1), Data("hola".utf8)] {
            Servidor.respuestas["archivo"] = (200, malo)
            guard case .sinCambios = try await buscar() else { return XCTFail("Tenía que ignorarlo") }
            XCTAssertEqual(try repositorio.cargar().version, cancionero.version)
        }
    }

    func testRespaldoYSinInternet() async throws {
        guard case .sinInternet = try await buscar() else { return XCTFail("No había internet") }
        Servidor.respuestas["archivo"] = (503, Data())
        Servidor.respuestas["respaldo"] = (200, try archivo(version: 9000))
        guard case .nuevo = try await buscar() else { return XCTFail("Tenía que llegar del respaldo") }
    }
}
