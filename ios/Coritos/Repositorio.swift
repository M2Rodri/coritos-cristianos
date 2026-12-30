import CryptoKit
import Foundation

/// De dónde se bajan las canciones. Son las mismas direcciones que usa la app de Android.
struct Fuente {
    /// Lista de ramas del repositorio. GitHub la responde siempre al día.
    var ramas = URL(string: "https://github.com/m2rodri/coritos-cristianos.git/info/refs?service=git-upload-pack")!
    /// El archivo de canciones de una rama o de una versión del repositorio.
    var archivo: (String) -> URL = {
        URL(string: "https://raw.githubusercontent.com/m2rodri/coritos-cristianos/\($0)/contenido/coritos.json")!
    }
    /// Una copia en otro servicio, por si GitHub no atiende. Puede estar atrasada unas horas.
    var respaldo = URL(string: "https://cdn.jsdelivr.net/gh/m2rodri/coritos-cristianos@main/contenido/coritos.json")!
    /// Comprueba la firma del archivo, venga de donde venga.
    var llave: P256.Signing.PublicKey
}

/// Comprueba que el archivo lo publicó el dueño de la app, y no alguien que entró a la cuenta de GitHub.
/// La firma va en su propia línea y cubre todo lo demás, letra por letra: ver scripts/firmar.py.
func firmaValida(_ datos: Data, llave: P256.Signing.PublicKey) -> Bool {
    guard let texto = String(data: datos, encoding: .utf8) else { return false }
    let todo = NSRange(location: 0, length: (texto as NSString).length)
    guard let hallada = LINEA_FIRMA.firstMatch(in: texto, range: todo) else { return false }
    let firma = deHexadecimal((texto as NSString).substring(with: hallada.range(at: 1)))
    let resto = (texto as NSString).replacingCharacters(in: hallada.range, with: "")
    guard let leida = try? P256.Signing.ECDSASignature(derRepresentation: firma) else { return false }
    return llave.isValidSignature(leida, for: Data(resto.utf8))
}

private let LINEA_FIRMA = try! NSRegularExpression(
    pattern: "^ *\"firma\": \"((?:[0-9a-f]{2})+)\",\\n", options: .anchorsMatchLines
)

private func deHexadecimal(_ texto: String) -> Data {
    let cifras = texto.utf8.map { $0 < 58 ? $0 - 48 : $0 - 87 }
    return Data(stride(from: 0, to: cifras.count - 1, by: 2).map { cifras[$0] << 4 | cifras[$0 + 1] })
}

enum Resultado {
    case nuevo(Cancionero)
    case sinCambios
    case sinInternet
}

/// Decide qué canciones mostrar: las que vinieron con la app o unas más nuevas ya descargadas,
/// y busca en internet si hay otras todavía más nuevas.
struct Repositorio {
    let carpeta: URL
    let fuente: Fuente
    let incluido: () throws -> Data
    var sesion = Repositorio.sesionNormal

    /// Lo último que se revisó, para no volver a bajarlo.
    private struct Marca: Codable {
        var commit: String
        var etag: String
        var version: Int
    }

    private struct Bajado {
        let datos: Data
        let etag: String
    }

    private var descargado: URL { carpeta.appendingPathComponent("coritos.json") }
    private var archivoMarca: URL { carpeta.appendingPathComponent("marca.json") }

    /// Unas diez veces lo que pesan hoy los coritos: nadie puede llenar el celular con un archivo sin fin.
    private static let maximo = 5 * 1024 * 1024

    static let sesionNormal: URLSession = {
        let ajustes = URLSessionConfiguration.ephemeral
        ajustes.timeoutIntervalForRequest = 15
        ajustes.timeoutIntervalForResource = 60
        ajustes.requestCachePolicy = .reloadIgnoringLocalCacheData
        ajustes.urlCache = nil
        return URLSession(configuration: ajustes)
    }()

    func cargar() throws -> Cancionero {
        let deLaApp = try leerCancionero(incluido())
        if let datos = try? Data(contentsOf: descargado), let guardado = try? leerCancionero(datos),
           guardado.version > deLaApp.version { return guardado }
        return deLaApp
    }

    /// Con `alInstante` se entera de lo recién publicado; si no, puede tardar unos 5 minutos.
    /// A cambio, la consulta normal es muy liviana para GitHub, y pueden hacerla miles de celulares.
    func buscarActualizacion(actual: Int, alInstante: Bool) async -> Resultado {
        do {
            // Si se perdió lo descargado, la marca ya no vale y hay que bajarlo de nuevo.
            var marca = (try? Data(contentsOf: archivoMarca)).flatMap { try? JSONDecoder().decode(Marca.self, from: $0) }
            if let leida = marca, leida.version > actual { marca = nil }
            let commit = alInstante ? await ultimoCommit() : nil
            if let commit, commit == marca?.commit { return .sinCambios }
            guard let bajado = try await bajar(commit: commit, etag: marca?.etag) else {
                if var marca, let commit {
                    marca.commit = commit
                    guardarMarca(marca)
                }
                return .sinCambios
            }
            // Un archivo dañado o sin firma se ignora y se vuelve a pedir la próxima vez.
            guard firmaValida(bajado.datos, llave: fuente.llave), let nuevo = try? leerCancionero(bajado.datos),
                  // La caché de GitHub y el respaldo pueden dar uno anterior al que ya se tiene.
                  nuevo.version >= actual else { return .sinCambios }
            let hayCambios = nuevo.version > actual
            if hayCambios {
                try FileManager.default.createDirectory(at: carpeta, withIntermediateDirectories: true)
                try bajado.datos.write(to: descargado, options: .atomic)
            }
            guardarMarca(Marca(commit: commit ?? "", etag: bajado.etag, version: nuevo.version))
            return hayCambios ? .nuevo(nuevo) : .sinCambios
        } catch {
            return .sinInternet // Se sigue con lo que ya hay.
        }
    }

    /// La última versión del repositorio. Con ella se pide el archivo exacto: el de la rama lo guarda
    /// GitHub en caché unos 5 minutos. Es `nil` si no se pudo saber, y entonces se usa el de la rama.
    private func ultimoCommit() async -> String? {
        guard let (datos, respuesta) = try? await sesion.data(from: fuente.ramas),
              (respuesta as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        let texto = String(decoding: datos, as: UTF8.self)
        guard let rango = texto.range(of: "[0-9a-f]{40} refs/heads/main\n", options: .regularExpression) else { return nil }
        return String(texto[rango].prefix(40))
    }

    /// Baja el archivo de GitHub o, si no atiende, del respaldo. Es `nil` si no cambió desde `etag`.
    private func bajar(commit: String?, etag: String?) async throws -> Bajado? {
        do {
            return try await bajar(de: fuente.archivo(commit ?? "main"), etag: etag)
        } catch {
            // La etiqueta es de GitHub: no sirve para el respaldo, ni la del respaldo para GitHub.
            return try await bajar(de: fuente.respaldo, etag: nil).map { Bajado(datos: $0.datos, etag: "") }
        }
    }

    private func bajar(de url: URL, etag: String?) async throws -> Bajado? {
        var pedido = URLRequest(url: url)
        // Con la etiqueta, GitHub responde "sin cambios" y no se gastan datos.
        if let etag, !etag.isEmpty { pedido.setValue(etag, forHTTPHeaderField: "If-None-Match") }
        let (datos, respuesta) = try await sesion.data(for: pedido)
        guard let http = respuesta as? HTTPURLResponse else { throw URLError(.badServerResponse) }
        if http.statusCode == 304 { return nil }
        guard http.statusCode == 200, datos.count <= Self.maximo else { throw URLError(.badServerResponse) }
        return Bajado(datos: datos, etag: http.value(forHTTPHeaderField: "ETag") ?? "")
    }

    private func guardarMarca(_ marca: Marca) {
        try? FileManager.default.createDirectory(at: carpeta, withIntermediateDirectories: true)
        try? JSONEncoder().encode(marca).write(to: archivoMarca, options: .atomic)
    }
}
