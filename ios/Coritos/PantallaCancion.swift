import AVFoundation
import Combine
import SwiftUI

/// Una letra, con las demás de su lista a los costados.
struct PantallaCancion: View {
    @EnvironmentObject private var modelo: Modelo
    @Environment(\.dismiss) private var volver
    let lista: String
    @State private var id: String
    @State private var tecladoAbierto = false
    @State private var grupoNuevo: String?
    @State private var favoritasAlEntrar: Coleccion?

    init(lista: String, inicial: String) {
        self.lista = lista
        _id = State(initialValue: inicial)
    }

    /// En Favoritos, la lista no cambia mientras se la recorre, aunque se quite un corazón.
    private var coleccion: Coleccion {
        if lista == Modelo.idFavoritos, let favoritasAlEntrar { return favoritasAlEntrar }
        return modelo.coleccion(lista) ?? modelo.cancionero?.listaDe(id) ?? Coleccion(id: lista, nombre: "")
    }

    var body: some View {
        let coleccion = self.coleccion
        let canciones = coleccion.canciones
        let posicion = canciones.firstIndex { $0.id == id }
        Group {
            if let posicion {
                let cancion = canciones[posicion]
                Paginas(canciones: canciones, posicion: posicion) { id = $0 }
                    .ignoresSafeArea(.container, edges: .bottom)
                    .safeAreaInset(edge: .bottom, spacing: 0) { barra(canciones, posicion) }
                    .overlay(alignment: .top) { avisoDeGrupo }
                    .toolbar {
                        ToolbarItem(placement: .principal) { titulo(cancion) }
                        ToolbarItemGroup(placement: .navigationBarTrailing) { acciones(coleccion, cancion) }
                    }
                    .onChange(of: cancion.seccion) { avisar($0, cancion) }
            } else {
                // Se quitó mientras se la veía.
                Aviso(texto: "Este corito ya no está en la lista.")
            }
        }
        .background(Color.fondo.ignoresSafeArea())
        .barraDeTitulo()
        .toolbar(.hidden, for: .tabBar)
        .onAppear {
            if lista == Modelo.idFavoritos, favoritasAlEntrar == nil { favoritasAlEntrar = modelo.favoritas }
            // Mientras se canta, la pantalla no se apaga.
            UIApplication.shared.isIdleTimerDisabled = true
            modelo.marcar(lista: lista, cancion: id)
        }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .onChange(of: id) { modelo.marcar(lista: lista, cancion: $0) }
        .sheet(isPresented: $tecladoAbierto) { TecladoNumerico(coleccion: coleccion) { id = $0.id } }
    }

    private func titulo(_ cancion: Cancion) -> some View {
        VStack(spacing: 1) {
            Text(cancion.tituloCompleto)
                // Los títulos largos van en dos renglones, más chicos.
                .font(.system(size: cancion.tituloCompleto.count > 18 ? 14 : 17, weight: .semibold))
                .lineLimit(cancion.grupo == nil ? 2 : 1)
                .minimumScaleFactor(0.8)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            if let grupo = cancion.grupo {
                Text(nombreGrupo(grupo)).font(.app(13, .bold)).foregroundColor(.principal)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }

    @ViewBuilder
    private func acciones(_ coleccion: Coleccion, _ cancion: Cancion) -> some View {
        if coleccion.numerada {
            Button { tecladoAbierto = true } label: { Image(systemName: "circle.grid.3x3.fill") }
                .accessibilityLabel("Ir a un número")
        }
        let esFavorita = modelo.favoritos.contains(cancion.id)
        Button { modelo.alternarFavorito(cancion.id) } label: { Image(systemName: esFavorita ? "heart.fill" : "heart") }
            .accessibilityLabel(esFavorita ? "Quitar de favoritos" : "Agregar a favoritos")
    }

    private func barra(_ canciones: [Cancion], _ posicion: Int) -> some View {
        VStack(spacing: 0) {
            HStack {
                flecha("chevron.left", "Anterior", posicion > 0) { id = canciones[posicion - 1].id }
                Spacer()
                Button { volver() } label: {
                    Label("\(posicion + 1) de \(canciones.count)", systemImage: "list.bullet").font(.app(15, .medium))
                }
                .accessibilityHint("Volver a la lista")
                Spacer()
                flecha("chevron.right", "Siguiente", posicion < canciones.count - 1) { id = canciones[posicion + 1].id }
            }
            .foregroundColor(.principal)
            .padding(.horizontal, 8).padding(.vertical, 4)
            Color.borde.frame(height: 1)
            ControlTamano().padding(.vertical, 8)
        }
        .background(Color.barra.ignoresSafeArea(edges: .bottom))
    }

    private func flecha(_ icono: String, _ nombre: String, _ activa: Bool, _ tocar: @escaping () -> Void) -> some View {
        Button(action: tocar) { Image(systemName: icono).font(.system(size: 20, weight: .semibold)).frame(width: 56, height: 44) }
            .disabled(!activa)
            .opacity(activa ? 1 : 0.3)
            .accessibilityLabel(nombre)
    }

    /// Avisa un momento cuando se pasa a otro año.
    @ViewBuilder
    private var avisoDeGrupo: some View {
        if let grupoNuevo {
            Text(grupoNuevo)
                .font(.app(17, .bold))
                .foregroundColor(.sobrePrincipal)
                .padding(.horizontal, 20).padding(.vertical, 10)
                .background(Capsule().fill(Color.principal))
                .padding(12)
                .allowsHitTesting(false)
                .task(id: grupoNuevo) {
                    try? await Task.sleep(nanoseconds: 2_500_000_000)
                    if !Task.isCancelled { self.grupoNuevo = nil }
                }
        }
    }

    private func avisar(_ seccion: String?, _ cancion: Cancion) {
        guard let seccion else { return grupoNuevo = nil }
        // En el mismo libro basta con decir el año.
        grupoNuevo = cancion.grupo.map(nombreGrupo).flatMap { seccion.hasSuffix($0) ? $0 : nil } ?? seccion
    }
}

/// A−, el porcentaje y A+.
struct ControlTamano: View {
    @EnvironmentObject private var modelo: Modelo

    var body: some View {
        HStack(spacing: 36) {
            boton("A−", "Achicar la letra", -Modelo.pasoTamano, modelo.tamano > Modelo.tamanos.lowerBound)
            Text("\(modelo.tamano) %").font(.app(16)).frame(minWidth: 64)
            boton("A+", "Agrandar la letra", Modelo.pasoTamano, modelo.tamano < Modelo.tamanos.upperBound)
        }
    }

    private func boton(_ texto: String, _ nombre: String, _ diferencia: Int, _ activo: Bool) -> some View {
        Button { modelo.cambiarTamano(diferencia) } label: {
            Text(texto)
                .font(.system(size: 20, weight: .medium))
                .foregroundColor(.sobreDestacado)
                .frame(width: 50, height: 50)
                .background(Circle().fill(Color.destacado))
                .opacity(activo ? 1 : 0.4)
        }
        .buttonStyle(.plain)
        .disabled(!activo)
        .accessibilityLabel(nombre)
    }
}

/// Las letras una al lado de la otra, para pasar deslizando. Solo se arma la que se ve y sus vecinas.
private struct Paginas: UIViewControllerRepresentable {
    @EnvironmentObject private var modelo: Modelo
    let canciones: [Cancion]
    let posicion: Int
    let alPasar: (String) -> Void

    final class Pagina: UIHostingController<AnyView> {
        let cancion: Cancion

        init(_ cancion: Cancion, _ modelo: Modelo) {
            self.cancion = cancion
            super.init(rootView: AnyView(HojaCancion(cancion: cancion).environmentObject(modelo)))
            view.backgroundColor = .clear
        }

        @available(*, unavailable)
        required init?(coder: NSCoder) { fatalError() }
    }

    final class Coordinador: NSObject, UIPageViewControllerDataSource, UIPageViewControllerDelegate {
        var paginas: Paginas

        init(_ paginas: Paginas) { self.paginas = paginas }

        private func vecina(_ actual: UIViewController, _ salto: Int) -> UIViewController? {
            guard let actual = actual as? Pagina,
                  let i = paginas.canciones.firstIndex(where: { $0.id == actual.cancion.id }),
                  paginas.canciones.indices.contains(i + salto) else { return nil }
            return Pagina(paginas.canciones[i + salto], paginas.modelo)
        }

        func pageViewController(_ p: UIPageViewController, viewControllerBefore v: UIViewController) -> UIViewController? { vecina(v, -1) }
        func pageViewController(_ p: UIPageViewController, viewControllerAfter v: UIViewController) -> UIViewController? { vecina(v, 1) }

        func pageViewController(_ p: UIPageViewController, didFinishAnimating finished: Bool,
                                previousViewControllers: [UIViewController], transitionCompleted: Bool) {
            if transitionCompleted, let actual = p.viewControllers?.first as? Pagina { paginas.alPasar(actual.cancion.id) }
        }
    }

    func makeCoordinator() -> Coordinador { Coordinador(self) }

    func makeUIViewController(context: Context) -> UIPageViewController {
        let paginador = UIPageViewController(transitionStyle: .scroll, navigationOrientation: .horizontal)
        paginador.dataSource = context.coordinator
        paginador.delegate = context.coordinator
        paginador.view.backgroundColor = .clear
        paginador.setViewControllers([Pagina(canciones[posicion], modelo)], direction: .forward, animated: false)
        return paginador
    }

    func updateUIViewController(_ paginador: UIPageViewController, context: Context) {
        context.coordinator.paginas = self
        let cancion = canciones[posicion]
        guard let actual = paginador.viewControllers?.first as? Pagina, actual.cancion != cancion else { return }
        // Sin animación: al tocar rápido las flechas, una animación a medias dejaría otra página.
        paginador.setViewControllers([Pagina(cancion, modelo)], direction: .forward, animated: false)
    }
}

private struct HojaCancion: View {
    @EnvironmentObject private var modelo: Modelo
    let cancion: Cancion

    var body: some View {
        // El tipo del libro es más menudo: un poco más grande se lee igual que el otro.
        let puntos = medida(cancion.tipoDeLibro ? 20 : 18) * CGFloat(modelo.tamano) / 100
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                if let origen = cancion.origen {
                    Text(origen).font(.app(14)).foregroundColor(.textoSuave).padding(.leading, 8).padding(.bottom, 8)
                }
                if cancion.comoHimnario {
                    himnario(puntos)
                } else {
                    Letra(lineas: cancion.letra, puntos: puntos, delLibro: cancion.tipoDeLibro)
                        .padding(20)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(alignment: .topTrailing) {
                            Hojas().fill(Color.principal.opacity(0.08)).frame(width: 190, height: 190)
                        }
                        .background(Color.hoja)
                        .clipShape(RoundedRectangle(cornerRadius: 24))
                        .overlay(RoundedRectangle(cornerRadius: 24).strokeBorder(Color.borde))
                }
            }
            .foregroundColor(.texto)
            .padding(16)
        }
    }

    /// El audio y el tono arriba, la letra centrada y el autor abajo.
    @ViewBuilder
    private func himnario(_ puntos: CGFloat) -> some View {
        let chica = medida(cancion.tipoDeLibro ? 16 : 14)
        if let audio = cancion.audio { BarraAudio(url: audio).id(audio) }
        ForEach(cancion.tonos, id: \.self) { tono in
            Text(tono).font(.letra(chica, delLibro: cancion.tipoDeLibro)).foregroundColor(.textoSuave).padding(.top, 8)
        }
        Color.borde.frame(height: 1).padding(.top, 12).padding(.bottom, 16)
        Letra(lineas: cancion.soloLetra, puntos: puntos, delLibro: cancion.tipoDeLibro)
            .frame(maxWidth: .infinity)
        if let autor = cancion.autor {
            Text(autor)
                .font(.letra(chica, delLibro: cancion.tipoDeLibro, cursiva: true))
                .foregroundColor(.textoSuave)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.top, 24).padding(.bottom, 16)
        }
    }
}

/// Dibuja la letra con sus marcas ("*", "Coro:") en un margen aparte, como en el libro.
struct Letra: View {
    let lineas: [String]
    let puntos: CGFloat
    let delLibro: Bool

    var body: some View {
        let estrofas = lineas.split(separator: "", omittingEmptySubsequences: true).map(Array.init)
        VStack(alignment: .leading, spacing: puntos) {
            ForEach(Array(estrofas.enumerated()), id: \.offset) { _, estrofa in
                // El margen es tan ancho como la marca más larga de la estrofa.
                let ancho = estrofa.map { marcaDe($0).map { textoPlano($0).count } ?? 0 }.max() ?? 0
                VStack(alignment: .leading, spacing: puntos * 0.26) {
                    ForEach(Array(estrofa.enumerated()), id: \.offset) { _, linea in
                        renglon(linea, margen: puntos * (0.6 + 0.5 * CGFloat(max(ancho, 1))))
                    }
                }
            }
        }
        .lineSpacing(puntos * 0.26)
        .textSelection(.enabled)
    }

    private func marcaDe(_ linea: String) -> String? {
        linea.firstIndex(of: "\t").map { String(linea[..<$0]) }
    }

    @ViewBuilder
    private func renglon(_ linea: String, margen: CGFloat) -> some View {
        if let marca = marcaDe(linea) {
            let esCoro = marca.contains("Coro")
            HStack(alignment: .firstTextBaseline, spacing: puntos * 0.4) {
                // Como en el himnario impreso.
                conEstilo(marca, puntos, delLibro: delLibro, negrita: esCoro && delLibro, cursiva: esCoro && delLibro)
                    .lineLimit(1)
                    .fixedSize()
                    .frame(width: margen, alignment: esCoro ? .leading : .trailing)
                conEstilo(sinMarca(linea), puntos, delLibro: delLibro).fixedSize(horizontal: false, vertical: true)
            }
        } else {
            conEstilo(linea, puntos, delLibro: delLibro).fixedSize(horizontal: false, vertical: true)
        }
    }
}

/// Toca una grabación desde internet. Se detiene al pasar a otra canción o salir de la app.
private struct BarraAudio: View {
    @Environment(\.scenePhase) private var fase
    @StateObject private var reproductor: Reproductor

    init(url: URL) { _reproductor = StateObject(wrappedValue: Reproductor(url)) }

    var body: some View {
        Button(action: reproductor.alternar) {
            HStack(spacing: 14) {
                Image(systemName: reproductor.estado == .sonando ? "pause.fill" : "play.fill")
                    .foregroundColor(.sobrePrincipal)
                    .frame(width: 40, height: 40)
                    .background(Circle().fill(Color.principal))
                Text(texto).font(.app(16, .medium)).foregroundColor(.textoSuave)
            }
        }
        .onDisappear(perform: reproductor.parar)
        .onChange(of: fase) { if $0 == .background { reproductor.parar() } }
    }

    private var texto: String {
        switch reproductor.estado {
        case .parado: return "Escuchar"
        case .cargando: return "Cargando el audio…"
        case .sonando: return "Pausar"
        case .fallo: return "No se pudo reproducir. Revisa tu conexión a internet."
        }
    }
}

@MainActor
private final class Reproductor: ObservableObject {
    enum Estado { case parado, cargando, sonando, fallo }

    @Published private(set) var estado = Estado.parado
    private let url: URL
    private var tocador: AVPlayer?
    private var avisos: [Any] = []

    init(_ url: URL) { self.url = url }

    func alternar() {
        if estado == .sonando || estado == .cargando { return parar() }
        // Para que se oiga aunque el iPhone esté en silencio.
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        try? AVAudioSession.sharedInstance().setActive(true)
        if tocador == nil || estado == .fallo { preparar() }
        estado = .cargando
        tocador?.play()
    }

    func parar() {
        tocador?.pause()
        if estado != .fallo { estado = .parado }
    }

    private func preparar() {
        avisos = []
        let nuevo = AVPlayer(url: url)
        tocador = nuevo
        avisos.append(nuevo.observe(\.timeControlStatus) { [weak self] tocador, _ in
            let suena = tocador.timeControlStatus == .playing
            Task { @MainActor in if suena, self?.estado == .cargando { self?.estado = .sonando } }
        })
        if let pista = nuevo.currentItem {
            avisos.append(pista.observe(\.status) { [weak self] pista, _ in
                let fallo = pista.status == .failed
                Task { @MainActor in if fallo { self?.estado = .fallo } }
            })
            avisos.append(NotificationCenter.default.publisher(for: .AVPlayerItemDidPlayToEndTime, object: pista).sink { [weak self] _ in
                Task { @MainActor in
                    self?.estado = .parado
                    await self?.tocador?.seek(to: .zero)
                }
            })
        }
    }
}
