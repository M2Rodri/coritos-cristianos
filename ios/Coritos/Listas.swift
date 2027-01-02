import SwiftUI

let SIN_CORITOS = "Todavía no hay coritos en esta sección. Cuando se agreguen, aparecerán aquí solos."

struct ListaAlbumes: View {
    @EnvironmentObject private var modelo: Modelo
    let albumes: [Coleccion]
    let abrir: (Ruta) -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                ForEach(albumes) { album in
                    Button { abrir(.lista(album.id)) } label: {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(album.nombre).font(.app(21))
                                if let detalle = album.detalle {
                                    Text(detalle).font(.app(15)).foregroundColor(.textoSuave)
                                }
                            }
                            Spacer(minLength: 0)
                            Text("\(album.total)").font(.app(21, .bold)).foregroundColor(.principal)
                        }
                        .multilineTextAlignment(.leading)
                        .padding(22)
                        .background(RoundedRectangle(cornerRadius: 20).fill(Color.barra))
                    }
                    .buttonStyle(.plain)
                }
                if albumes.isEmpty { Aviso(texto: "Todavía no hay álbumes. Cuando se agreguen, aparecerán aquí solos.") }
            }
            .padding(16)
        }
        .refreshable { await modelo.refrescar() }
    }
}

struct PantallaLista: View {
    @EnvironmentObject private var modelo: Modelo
    let id: String
    let abrir: (Ruta) -> Void

    var body: some View {
        let lista = modelo.coleccion(id) ?? Coleccion(id: id, nombre: "")
        ListaCanciones(coleccion: lista, marcador: .deEstaLista, abrir: abrir)
            .background(Color.fondo.ignoresSafeArea())
            .barraDeTitulo()
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text(lista.nombre).font(.app(18, .semibold)).lineLimit(2).minimumScaleFactor(0.7)
                }
            }
    }
}

extension View {
    func barraDeTitulo() -> some View {
        navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(Color.barra, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
    }
}

private extension View {
    @ViewBuilder
    func sinHuecosEntreSecciones() -> some View {
        if #available(iOS 17, *) { listSectionSpacing(0) } else { self }
    }
}

/// El buscador y, debajo, las canciones de `coleccion`.
struct ListaCanciones: View {
    /// Dónde se ofrece "Sigue donde te quedaste".
    enum Marcador { case ninguno, deEstaLista, deCualquierLibro }

    @EnvironmentObject private var modelo: Modelo
    let coleccion: Coleccion
    var avisoVacio = SIN_CORITOS
    var marcador = Marcador.ninguno
    let abrir: (Ruta) -> Void

    @State private var consulta = ""
    @State private var hallazgo: Hallazgo?
    @State private var tecladoAbierto = false
    @FocusState private var enBuscador: Bool

    /// Canciones seguidas con el mismo título de sección.
    private struct Grupo: Identifiable {
        let id: String
        let titulo: String?
        var canciones: [Cancion]
    }

    var body: some View {
        if coleccion.canciones.isEmpty {
            Aviso(texto: avisoVacio)
        } else {
            VStack(spacing: 0) {
                buscador
                contenido
            }
            .onChange(of: consulta) { _ in buscar() }
            .onChange(of: coleccion.canciones) { _ in buscar() }
            .sheet(isPresented: $tecladoAbierto) {
                TecladoNumerico(coleccion: coleccion) { abrirHallada($0) }
            }
        }
    }

    private func buscar() {
        let buscado = Consulta(consulta)
        guard !buscado.vacia else { return hallazgo = nil }
        let propias = Set(coleccion.canciones.map(\.id))
        let otras = modelo.cancionero?.todas.filter { !propias.contains($0.id) } ?? []
        hallazgo = buscado.buscar(en: coleccion.canciones, otras: otras)
    }

    /// Una canción que se encontró al buscar puede ser de otro libro.
    private func abrirHallada(_ cancion: Cancion) {
        enBuscador = false
        let esPropia = coleccion.canciones.contains { $0.id == cancion.id }
        let lista = esPropia ? coleccion.id : modelo.cancionero?.listaDe(cancion.id).id ?? coleccion.id
        abrir(.cancion(lista: lista, id: cancion.id))
    }

    private var buscador: some View {
        HStack(spacing: 10) {
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass").foregroundColor(.textoSuave)
                TextField("", text: $consulta, prompt: Text("Número o palabra").foregroundColor(.textoSuave))
                    .focused($enBuscador)
                    // Sin corrector: cambiaría las palabras en quechua.
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .submitLabel(.search)
                    .accessibilityLabel("Buscar por número o palabra")
                if !consulta.isEmpty {
                    Button { consulta = "" } label: { Image(systemName: "xmark.circle.fill").foregroundColor(.textoSuave) }
                        .accessibilityLabel("Borrar búsqueda")
                }
            }
            .font(.app(17))
            .padding(.horizontal, 18)
            .frame(minHeight: 50)
            .background(Capsule().fill(Color.campo))
            if coleccion.numerada {
                Button {
                    enBuscador = false
                    tecladoAbierto = true
                } label: {
                    Image(systemName: "circle.grid.3x3.fill")
                        .font(.system(size: 20))
                        .foregroundColor(.sobrePrincipal)
                        .frame(width: 50, height: 50)
                        .background(Circle().fill(Color.principal))
                }
                .accessibilityLabel("Ir a un número")
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 8)
    }

    @ViewBuilder
    private var contenido: some View {
        if let hallazgo, hallazgo.canciones.isEmpty {
            Aviso(texto: "No se encontró “\(consulta.recortado)”.")
        } else {
            let buscado = Consulta(hallazgo == nil ? "" : consulta)
            let marcada = modelo.marcada
            ScrollViewReader { lector in
                List {
                    if let hallazgo {
                        Section {
                            ForEach(hallazgo.canciones) { fila($0, buscado, marcada) }
                        } header: {
                            if let aviso = self.titulo(hallazgo) { TituloGrupo(texto: aviso) }
                        }
                    } else {
                        tarjetaMarcador
                        ForEach(grupos) { grupo in
                            Section {
                                ForEach(grupo.canciones) { fila($0, buscado, marcada) }
                            } header: {
                                if let titulo = grupo.titulo { TituloGrupo(texto: titulo) }
                            }
                        }
                    }
                }
                .listStyle(.plain)
                .sinHuecosEntreSecciones()
                .scrollContentBackground(.hidden)
                .environment(\.defaultMinListRowHeight, 10)
                .scrollDismissesKeyboard(.immediately)
                .refreshable { await modelo.refrescar() }
                // Con otra búsqueda, la lista vuelve a empezar desde arriba.
                .id(hallazgo == nil ? "" : consulta)
                // Al volver de una letra después de pasar a otras, la lista muestra la última.
                .onChange(of: marcada) { nueva in
                    if let nueva, hallazgo == nil, coleccion.canciones.contains(where: { $0.id == nueva }) {
                        lector.scrollTo(nueva, anchor: UnitPoint(x: 0.5, y: 0.35))
                    }
                }
            }
        }
    }

    private func titulo(_ hallazgo: Hallazgo) -> String? {
        if hallazgo.deOtros {
            return "No está en \(coleccion.titulo). "
                + (hallazgo.parecidas ? "Quizás buscabas, de otro libro:" : "Se encontró en otro libro:")
        }
        return hallazgo.parecidas ? "Quizás buscabas" : nil
    }

    private var grupos: [Grupo] {
        var grupos: [Grupo] = []
        for cancion in coleccion.canciones {
            if let ultimo = grupos.last, ultimo.titulo == cancion.seccion {
                grupos[grupos.count - 1].canciones.append(cancion)
            } else {
                grupos.append(Grupo(id: "grupo " + cancion.id, titulo: cancion.seccion, canciones: [cancion]))
            }
        }
        return grupos
    }

    private func fila(_ cancion: Cancion, _ buscado: Consulta, _ marcada: String?) -> some View {
        Fila(cancion: cancion, buscado: buscado, esFavorita: modelo.favoritos.contains(cancion.id),
             esMarcada: cancion.id == marcada, completa: modelo.cancionero?.lista.completa ?? false)
            .contentShape(Rectangle())
            .onTapGesture { abrirHallada(cancion) }
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isButton)
            .id(cancion.id)
            .listRowInsets(EdgeInsets())
            .listRowSeparator(.hidden)
            .listRowBackground(Color.fondo)
    }

    /// Lleva a la canción en la que se quedó la persona.
    @ViewBuilder
    private var tarjetaMarcador: some View {
        if let (lista, cancion) = dondeSeQuedo {
            Button { abrir(.cancion(lista: lista.id, id: cancion.id)) } label: {
                HStack(spacing: 12) {
                    Image(systemName: "bookmark.fill").foregroundColor(.principal)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Sigue donde te quedaste").font(.app(13))
                        Text(cancion.tituloCompleto).font(.app(17, .medium))
                        if marcador == .deCualquierLibro {
                            Text("De: \(cancion.libro ?? lista.titulo)").font(.app(13))
                        }
                    }
                    Spacer(minLength: 0)
                }
                .foregroundColor(.sobreDestacado)
                .padding(.horizontal, 16).padding(.vertical, 12)
                .background(RoundedRectangle(cornerRadius: 16).fill(Color.destacado))
            }
            .buttonStyle(.plain)
            .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
            .listRowSeparator(.hidden)
            .listRowBackground(Color.fondo)
        }
    }

    private var dondeSeQuedo: (Coleccion, Cancion)? {
        guard marcador != .ninguno, let id = modelo.marcada else { return nil }
        var lista = coleccion
        if marcador == .deCualquierLibro {
            // Se vuelve a la lista en la que estaba, si la canción sigue en ella.
            let origen = modelo.marcador?.split(separator: "/").first.flatMap { modelo.coleccion(String($0)) }
            if let origen, origen.canciones.contains(where: { $0.id == id }) {
                lista = origen
            } else {
                lista = modelo.cancionero?.listaDe(id) ?? coleccion
            }
        }
        return lista.canciones.first { $0.id == id }.map { (lista, $0) }
    }
}

private struct TituloGrupo: View {
    let texto: String

    var body: some View {
        Text(texto)
            .font(.app(17, .bold))
            .foregroundColor(.sobreDestacado)
            .textCase(nil)
            .padding(.horizontal, 20).padding(.vertical, 8)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.destacado)
            .listRowInsets(EdgeInsets())
    }
}

private struct Fila: View {
    let cancion: Cancion
    let buscado: Consulta
    let esFavorita: Bool
    let esMarcada: Bool
    let completa: Bool

    var body: some View {
        let buscando = !buscado.vacia
        // Los resultados van por cercanía, sin los títulos de cada grupo.
        let datos = [
            buscando || cancion.decirLibro ? cancion.origen : nil,
            buscando ? cancion.grupo.map(nombreGrupo) : nil,
        ].compactMap { $0 }
        HStack(spacing: 0) {
            Text(cancion.numero.map(String.init) ?? "♪")
                .font(.app(18, .bold))
                .foregroundColor(.principal)
                .lineLimit(1).minimumScaleFactor(0.6)
                .frame(width: 56)
            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 1) {
                    resaltado(cancion.titulo).font(.app(16, .medium)).foregroundColor(.texto)
                    // Sin buscar va un solo renglón: el libro o, dentro de un libro, el tono o el comienzo.
                    if buscando || datos.isEmpty || completa {
                        resaltado((buscando ? nil : cancion.tonos.first) ?? buscado.linea(de: cancion)).lineLimit(1)
                    }
                    if !datos.isEmpty { Text(datos.joined(separator: " · ")) }
                    if esMarcada {
                        Label("Estás aquí", systemImage: "bookmark.fill")
                            .labelStyle(.titleAndIcon)
                            .font(.app(13, .bold))
                            .foregroundColor(.principal)
                    }
                }
                .font(.app(13))
                .foregroundColor(.textoSuave)
                Spacer(minLength: 0)
                if esFavorita {
                    Image(systemName: "heart.fill").font(.system(size: 16)).foregroundColor(.principal)
                        .accessibilityLabel("Favorito")
                }
            }
            .padding(.vertical, 7).padding(.trailing, 16)
            .frame(minHeight: 48)
            .overlay(alignment: .bottom) { Color.borde.frame(height: 1) }
        }
        .background(esMarcada ? Color.principal.opacity(0.14) : .clear)
        .overlay(alignment: .leading) { if esMarcada { Color.principal.frame(width: 6) } }
    }

    /// El texto con las palabras buscadas en color.
    private func resaltado(_ texto: String) -> Text {
        var salida = AttributedString()
        var desde = texto.startIndex
        for rango in buscado.resaltar(texto) {
            salida += AttributedString(texto[desde..<rango.lowerBound])
            var parte = AttributedString(texto[rango])
            parte.foregroundColor = .principal
            parte.inlinePresentationIntent = .stronglyEmphasized
            salida += parte
            desde = rango.upperBound
        }
        return Text(salida + AttributedString(texto[desde...]))
    }
}

/// Para ir a una canción por su número, con teclas grandes.
struct TecladoNumerico: View {
    @Environment(\.dismiss) private var cerrar
    let coleccion: Coleccion
    let alElegir: (Cancion) -> Void
    @State private var numero = ""

    var body: some View {
        let elegida = coleccion.canciones.first { $0.numero.map(String.init) == numero }
        VStack(spacing: 14) {
            Text(numero.isEmpty ? "Número" : numero)
                .font(.app(34, .bold))
                .foregroundColor(numero.isEmpty ? .textoSuave : .principal)
            Text(elegida?.titulo ?? (numero.isEmpty ? "Escribe el número del \(coleccion.cada)" : "No existe ese número"))
                .font(.app(17))
                .lineLimit(2)
                .multilineTextAlignment(.center)
                .frame(minHeight: 46)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 3), spacing: 10) {
                ForEach(["1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "Ir"], id: \.self) { tecla in
                    let activa = tecla != "Ir" || elegida != nil
                    Button { tocar(tecla, elegida) } label: {
                        Text(tecla)
                            .font(.system(size: 24, weight: tecla == "Ir" ? .bold : .medium))
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(RoundedRectangle(cornerRadius: 16).fill(tecla == "Ir" ? Color.principal : .campo))
                            .foregroundColor(tecla == "Ir" ? .sobrePrincipal : .texto)
                            .opacity(activa ? 1 : 0.4)
                    }
                    .buttonStyle(.plain)
                    .disabled(!activa)
                    .accessibilityLabel(tecla == "⌫" ? "Borrar" : tecla)
                }
            }
            Button("Cancelar") { cerrar() }.font(.app(17)).padding(.top, 4)
        }
        .foregroundColor(.texto)
        .padding(20)
        .frame(maxHeight: .infinity, alignment: .top)
        .background(Color.fondo.ignoresSafeArea())
        .presentationDetents([.height(500)])
    }

    private func tocar(_ tecla: String, _ elegida: Cancion?) {
        switch tecla {
        case "⌫": numero = String(numero.dropLast())
        case "Ir":
            guard let elegida else { return }
            cerrar()
            alElegir(elegida)
        default: numero = String((numero + tecla).prefix(4))
        }
    }
}
