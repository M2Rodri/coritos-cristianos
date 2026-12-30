import SwiftUI

@main
struct CoritosApp: App {
    @StateObject private var modelo = Modelo()

    var body: some Scene {
        WindowGroup {
            PantallaPrincipal()
                .environmentObject(modelo)
                .tint(.principal)
                .foregroundColor(.texto)
        }
    }
}

/// Las pantallas que se abren encima de una sección.
enum Ruta: Hashable {
    case lista(String)
    case cancion(lista: String, id: String)
    case ajustes
    case acerca
}

/// El menú de abajo y, en cada sección, sus pantallas.
struct PantallaPrincipal: View {
    @EnvironmentObject private var modelo: Modelo
    @Environment(\.scenePhase) private var fase
    @State private var seccion = ""
    @State private var rutas: [String: [Ruta]] = [:]

    var body: some View {
        Group {
            if let cancionero = modelo.cancionero {
                menu(cancionero)
            } else {
                Color.fondo.ignoresSafeArea()
            }
        }
        .overlay { avisos }
        .overlay(alignment: .bottom) { MensajeCorto() }
        .task(id: fase == .active) { if fase == .active { await modelo.mantenerAlDia() } }
        .onAppear(perform: aplicarTema)
        .onChange(of: modelo.tema) { _ in aplicarTema() }
    }

    private func menu(_ cancionero: Cancionero) -> some View {
        let secciones = cancionero.secciones + [modelo.favoritas]
        let elegida = secciones.contains { $0.id == seccion } ? seccion : secciones[0].id
        return TabView(selection: Binding(get: { elegida }, set: { nueva in
            // Al tocar la sección en la que ya se está, se vuelve a su lista.
            // Solo se cambia lo que es distinto: iOS también llama aquí mientras acomoda el menú, y volver a guardar
            // lo mismo lo haría acomodarse otra vez, sin fin.
            if nueva == elegida, rutas[nueva]?.isEmpty == false { rutas[nueva] = [] }
            if nueva != seccion { seccion = nueva }
        })) {
            ForEach(secciones) { opcion in
                NavigationStack(path: Binding(get: { rutas[opcion.id] ?? [] }, set: { if $0 != rutas[opcion.id] ?? [] { rutas[opcion.id] = $0 } })) {
                    PantallaSeccion(seccion: opcion, esInicio: opcion.id == secciones[0].id) { rutas[opcion.id, default: []].append($0) }
                        .navigationDestination(for: Ruta.self) { ruta in
                            destino(ruta) { rutas[opcion.id, default: []].append($0) }
                        }
                }
                .tabItem {
                    if let imagen = icono(opcion).imagen(elegida: opcion.id == elegida) { Image(uiImage: imagen) }
                    Text(opcion.nombre)
                }
                .tag(opcion.id)
            }
        }
    }

    private func icono(_ seccion: Coleccion) -> Icono {
        if let propio = seccion.icono, trazo(propio.dibujo) != nil, trazo(propio.lleno) != nil { return propio }
        if seccion.id == Modelo.idFavoritos { return Dibujo.corazon }
        if seccion.aparte { return Dibujo.quechua }
        return seccion.albumes != nil ? Dibujo.album : Dibujo.libro
    }

    @ViewBuilder
    private func destino(_ ruta: Ruta, abrir: @escaping (Ruta) -> Void) -> some View {
        switch ruta {
        case .lista(let id): PantallaLista(id: id, abrir: abrir)
        case .cancion(let lista, let id): PantallaCancion(lista: lista, inicial: id)
        case .ajustes: PantallaAjustes(abrir: abrir)
        case .acerca: PantallaAcerca()
        }
    }

    /// Los avisos esperan a que se salga de la letra, para no taparla mientras se canta.
    @ViewBuilder
    private var avisos: some View {
        let actual = seccion.isEmpty ? modelo.cancionero?.secciones.first?.id ?? "" : seccion
        if case .cancion = rutas[actual]?.last {
            EmptyView()
        } else if let bienvenida = modelo.bienvenida {
            AvisoBienvenida(bienvenida: bienvenida) { modelo.cerrarBienvenida(bienvenida) }
        } else if !modelo.novedades.isEmpty {
            AvisoNovedades(nuevas: modelo.novedades) { modelo.novedades = [] }
        }
    }

    private func aplicarTema() {
        for escena in UIApplication.shared.connectedScenes {
            (escena as? UIWindowScene)?.windows.forEach { $0.overrideUserInterfaceStyle = modelo.tema.estilo }
        }
    }
}

/// El título de la sección, los ajustes y su contenido.
private struct PantallaSeccion: View {
    @EnvironmentObject private var modelo: Modelo
    let seccion: Coleccion
    let esInicio: Bool
    let abrir: (Ruta) -> Void
    @State private var elegido = ""

    var body: some View {
        let libros = seccion.aparte ? seccion.albumes ?? [] : []
        let abierto = libros.first { $0.id == elegido } ?? libros.first
        VStack(spacing: 0) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(seccion.titulo)
                        .font(.system(size: medida(28), weight: .semibold, design: .serif))
                        .accessibilityAddTraits(.isHeader)
                    Text((abierto ?? seccion).cuantas).font(.app(14)).foregroundColor(.textoSuave)
                }
                Spacer()
                Button { abrir(.ajustes) } label: {
                    Image(systemName: "gearshape").font(.system(size: 22)).frame(width: 44, height: 44)
                }
                .foregroundColor(.principal)
                .accessibilityLabel("Ajustes")
            }
            .padding(.leading, 20).padding(.trailing, 10).padding(.top, 10).padding(.bottom, 4)

            if seccion.aparte {
                if libros.count > 1 { selector(libros, abierto) }
                if let abierto {
                    // Una sola lista a la vez: con dos encimadas, iOS 26 se queda acomodándolas sin parar y la app se cuelga.
                    ListaCanciones(coleccion: abierto, abrir: abrir).id(abierto.id)
                } else {
                    Aviso(texto: SIN_CORITOS)
                }
            } else if let albumes = seccion.albumes {
                ListaAlbumes(albumes: albumes, abrir: abrir)
            } else {
                ListaCanciones(
                    coleccion: seccion,
                    avisoVacio: seccion.id == Modelo.idFavoritos ? "Toca el corazón de un corito para guardarlo aquí." : SIN_CORITOS,
                    marcador: esInicio ? .deCualquierLibro : .ninguno,
                    abrir: abrir
                )
            }
        }
        .background(Color.fondo.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
    }

    private func selector(_ libros: [Coleccion], _ abierto: Coleccion?) -> some View {
        HStack(spacing: 0) {
            ForEach(libros) { libro in
                let activo = libro.id == abierto?.id
                Button { elegido = libro.id } label: {
                    Text(libro.clase)
                        .font(.app(16, .medium))
                        .frame(maxWidth: .infinity, minHeight: 40)
                        .background(activo ? Color.principal : .clear)
                        .foregroundColor(activo ? .sobrePrincipal : .texto)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(activo ? .isSelected : [])
                // El menú de abajo tiene otro botón que también dice "Coritos".
                .accessibilityIdentifier("libro " + libro.id)
            }
        }
        .clipShape(Capsule())
        .overlay(Capsule().strokeBorder(Color.textoSuave.opacity(0.6)))
        .padding(.horizontal, 16).padding(.vertical, 6)
    }
}

/// La respuesta a "Buscar coritos nuevos", que se va sola.
private struct MensajeCorto: View {
    @EnvironmentObject private var modelo: Modelo

    var body: some View {
        if let mensaje = modelo.mensaje {
            Text(mensaje)
                .font(.app(15, .medium))
                .foregroundColor(.fondo)
                .padding(.horizontal, 20).padding(.vertical, 12)
                .background(Capsule().fill(Color.texto))
                .padding(.bottom, 100)
                .allowsHitTesting(false)
                .task(id: mensaje) {
                    UIAccessibility.post(notification: .announcement, argument: mensaje)
                    try? await Task.sleep(nanoseconds: 2_500_000_000)
                    if !Task.isCancelled { modelo.mensaje = nil }
                }
        }
    }
}

/// Un recuadro en el medio, con lo demás oscurecido.
private struct Recuadro<Contenido: View>: View {
    let boton: String
    let alCerrar: () -> Void
    @ViewBuilder let contenido: Contenido

    var body: some View {
        ZStack {
            Color.black.opacity(0.45).ignoresSafeArea()
            VStack(spacing: 18) {
                contenido
                Button(action: alCerrar) {
                    Text(boton)
                        .font(.app(17, .semibold))
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .background(Capsule().fill(Color.principal))
                        .foregroundColor(.sobrePrincipal)
                }
            }
            .padding(24)
            .background(RoundedRectangle(cornerRadius: 28).fill(Color.tarjeta))
            .frame(maxWidth: 360)
            .padding(24)
        }
        .accessibilityAddTraits(.isModal)
    }
}

private struct AvisoBienvenida: View {
    let bienvenida: Bienvenida
    let alCerrar: () -> Void

    var body: some View {
        Recuadro(boton: bienvenida.boton, alCerrar: alCerrar) {
            IconoApp(lado: 76)
            Text(bienvenida.titulo).font(.app(23, .bold)).multilineTextAlignment(.center)
            VStack(spacing: 10) {
                ForEach(Array(bienvenida.texto.enumerated()), id: \.offset) { _, parrafo in
                    conEstilo(parrafo, medida(16)).lineSpacing(3).multilineTextAlignment(.center)
                }
            }
        }
    }
}

private struct AvisoNovedades: View {
    let nuevas: [Coleccion]
    let alCerrar: () -> Void

    var body: some View {
        let total = nuevas.reduce(0) { $0 + $1.canciones.count }
        Recuadro(boton: "Entendido", alCerrar: alCerrar) {
            Text(total == 1 ? "Se agregó 1 corito" : "Se agregaron \(total) coritos").font(.app(21, .bold))
            ScrollView {
                VStack(alignment: .leading, spacing: 4) {
                    ForEach(nuevas) { libro in
                        Text(libro.nombre).font(.app(16, .bold)).padding(.top, 8)
                        ForEach(libro.canciones) { Text("• \($0.titulo)").font(.app(16)) }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxHeight: 260)
        }
    }
}
