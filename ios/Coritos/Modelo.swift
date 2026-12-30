import CryptoKit
import SwiftUI

enum Tema: String, CaseIterable, Identifiable {
    case claro = "CLARO"
    case oscuro = "OSCURO"
    case automatico = "AUTOMATICO"

    var id: String { rawValue }

    var nombre: String {
        switch self {
        case .claro: return "Blanco"
        case .oscuro: return "Oscuro"
        case .automatico: return "Automático"
        }
    }

    var estilo: UIUserInterfaceStyle {
        switch self {
        case .claro: return .light
        case .oscuro: return .dark
        case .automatico: return .unspecified
        }
    }
}

@MainActor
final class Modelo: ObservableObject {
    static let tamanos = 70...250
    static let pasoTamano = 10
    /// Cada cuánto se buscan coritos nuevos con la app a la vista, y cuánto se espera como mínimo al volver a entrar.
    /// GitHub limita las consultas por conexión, y en una asamblea muchos celulares comparten la misma.
    private static let pausa: UInt64 = 15 * 60
    private static let minimoEntreConsultas: TimeInterval = 5 * 60

    /// `nil` mientras se cargan las canciones.
    @Published private(set) var cancionero: Cancionero?
    @Published private(set) var favoritos: Set<String>
    /// Dónde se quedó la persona: "<lista>/<canción>".
    @Published private(set) var marcador: String?
    /// Tamaño de la letra, en porcentaje.
    @Published private(set) var tamano: Int
    @Published var tema: Tema { didSet { preferencias.set(tema.rawValue, forKey: "tema") } }
    /// Canciones recién llegadas de internet que todavía no se avisaron, por libro.
    @Published var novedades: [Coleccion] = []
    /// Respuesta corta a quien pidió buscar coritos nuevos.
    @Published var mensaje: String?
    @Published private(set) var refrescando = false
    @Published private var bienvenidaVista: String?

    private let preferencias: UserDefaults
    private let repositorio: Repositorio
    private var trabajo: Task<Resultado, Never>?

    init() {
        let argumentos = ProcessInfo.processInfo.arguments
        // Las pruebas de pantalla empiezan siempre de cero.
        if argumentos.contains("-de-cero"), let id = Bundle.main.bundleIdentifier {
            UserDefaults.standard.removePersistentDomain(forName: id)
        }
        let p = UserDefaults.standard
        preferencias = p
        favoritos = Set(p.stringArray(forKey: "favoritos") ?? [])
        marcador = p.string(forKey: "marcador")
        tamano = p.object(forKey: "tamano") as? Int ?? 100
        tema = Tema(rawValue: p.string(forKey: "tema") ?? "") ?? .claro
        bienvenidaVista = p.string(forKey: "bienvenida")

        // Van dentro de la app: si faltaran, no habría nada que mostrar.
        let pem = try! String(contentsOf: Bundle.main.url(forResource: "llave-coritos", withExtension: "pem")!, encoding: .utf8)
        repositorio = Repositorio(
            carpeta: FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0],
            fuente: Fuente(llave: try! P256.Signing.PublicKey(pemRepresentation: pem)),
            incluido: { try Data(contentsOf: Bundle.main.url(forResource: "coritos", withExtension: "json")!) }
        )
    }

    var bienvenida: Bienvenida? { cancionero?.bienvenida.flatMap { $0.id == bienvenidaVista ? nil : $0 } }

    func cerrarBienvenida(_ vista: Bienvenida) {
        bienvenidaVista = vista.id
        preferencias.set(vista.id, forKey: "bienvenida")
    }

    /// Carga las canciones y busca nuevas cada tanto, mientras la app está a la vista.
    func mantenerAlDia() async {
        await cargar()
        while !Task.isCancelled {
            let hace = Date().timeIntervalSince1970 - preferencias.double(forKey: "consulta")
            if !(0..<Self.minimoEntreConsultas).contains(hace) { _ = await buscar(alInstante: false) }
            try? await Task.sleep(nanoseconds: Self.pausa * 1_000_000_000)
        }
    }

    /// Busca canciones nuevas porque la persona lo pidió, y le dice qué pasó.
    func refrescar() async {
        guard !refrescando else { return }
        refrescando = true
        defer { refrescando = false }
        _ = await trabajo?.value
        // La búsqueda automática pudo encontrarlas un instante antes: por eso se miran las novedades.
        let resultado = await buscar(alInstante: true)
        switch resultado {
        case _ where !novedades.isEmpty: mensaje = "Llegaron coritos nuevos"
        case .nuevo: mensaje = "Coritos actualizados"
        case .sinCambios: mensaje = "Los coritos están actualizados"
        case .sinInternet: mensaje = "Sin conexión a internet"
        }
    }

    private func cargar() async {
        guard cancionero == nil else { return }
        let repositorio = self.repositorio
        let leido = await Task.detached(priority: .userInitiated) { try? repositorio.cargar() }.value
        if let leido, cancionero == nil { mostrar(leido) }
    }

    private func buscar(alInstante: Bool) async -> Resultado {
        await cargar()
        guard let actual = cancionero else { return .sinInternet }
        let repositorio = self.repositorio
        // Va aparte para que no se corte si se suelta la pantalla o se cambia de sección.
        let tarea = Task.detached { await repositorio.buscarActualizacion(actual: actual.version, alInstante: alInstante) }
        trabajo = tarea
        let resultado = await tarea.value
        if case .sinInternet = resultado { return resultado }
        preferencias.set(Date().timeIntervalSince1970, forKey: "consulta")
        if case .nuevo(let nuevo) = resultado, nuevo.version > (cancionero?.version ?? 0) {
            novedades += nuevo.nuevasDesde(actual)
            mostrar(nuevo)
        }
        return resultado
    }

    private func mostrar(_ nuevo: Cancionero) {
        cancionero = nuevo
        Task.detached(priority: .utility) { nuevo.todas.forEach { $0.indice.preparar() } }
    }

    func alternarFavorito(_ id: String) {
        if favoritos.remove(id) == nil { favoritos.insert(id) }
        preferencias.set(favoritos.sorted(), forKey: "favoritos")
    }

    func marcar(lista: String, cancion: String) {
        let nuevo = "\(lista)/\(cancion)"
        guard nuevo != marcador else { return }
        marcador = nuevo
        preferencias.set(nuevo, forKey: "marcador")
    }

    /// El id de la canción en la que se quedó la persona.
    var marcada: String? { marcador?.split(separator: "/", maxSplits: 1).last.map(String.init) }

    func cambiarTamano(_ diferencia: Int) {
        tamano = min(max(tamano + diferencia, Self.tamanos.lowerBound), Self.tamanos.upperBound)
        preferencias.set(tamano, forKey: "tamano")
    }

    // MARK: Listas

    static let idFavoritos = "favoritos"

    var favoritas: Coleccion {
        Coleccion(id: Self.idFavoritos, nombre: "Favoritos",
                  canciones: cancionero?.todas.filter { favoritos.contains($0.id) } ?? [])
    }

    func coleccion(_ id: String) -> Coleccion? {
        id == Self.idFavoritos ? favoritas : cancionero?.listas.first { $0.id == id }
    }
}
