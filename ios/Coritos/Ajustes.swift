import SwiftUI

struct PantallaAjustes: View {
    @EnvironmentObject private var modelo: Modelo
    let abrir: (Ruta) -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                TituloSeccion(texto: "Tema")
                ForEach(Tema.allCases) { opcion in
                    Button { modelo.tema = opcion } label: {
                        HStack(spacing: 16) {
                            Image(systemName: opcion == modelo.tema ? "largecircle.fill.circle" : "circle")
                                .font(.system(size: 22))
                                .foregroundColor(opcion == modelo.tema ? .principal : .textoSuave)
                            Text(opcion.nombre).font(.app(17))
                            Spacer()
                        }
                        .padding(.horizontal, 20)
                        .frame(minHeight: 50)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(opcion == modelo.tema ? .isSelected : [])
                }
                raya
                TituloSeccion(texto: "Tamaño de la letra")
                ControlTamano().padding(.horizontal, 20)
                Text("Así se verá la letra")
                    .font(.system(size: medida(18) * CGFloat(modelo.tamano) / 100))
                    .padding(.horizontal, 20).padding(.vertical, 8)
                raya
                TituloSeccion(texto: "Actualizaciones")
                Text("Los coritos nuevos llegan solos cuando hay internet.")
                    .font(.app(16))
                    .foregroundColor(.textoSuave)
                    .padding(.horizontal, 20)
                Button { Task { await modelo.refrescar() } } label: {
                    Text(modelo.refrescando ? "Buscando…" : "Buscar coritos nuevos")
                        .font(.app(16, .medium))
                        .padding(.horizontal, 22)
                        .frame(minHeight: 44)
                        .overlay(Capsule().strokeBorder(Color.textoSuave.opacity(0.6)))
                }
                .foregroundColor(.principal)
                .disabled(modelo.refrescando)
                .padding(.horizontal, 20).padding(.top, 12)
                raya
                Button { abrir(.acerca) } label: {
                    HStack {
                        Text("Acerca de la app").font(.app(17, .medium))
                        Spacer()
                        Image(systemName: "chevron.right").foregroundColor(.textoSuave)
                    }
                    .padding(20)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .background(Color.fondo.ignoresSafeArea())
        .navigationTitle("Ajustes")
        .barraDeTitulo()
    }

    private var raya: some View { Color.borde.frame(height: 1).padding(.top, 14) }
}

struct PantallaAcerca: View {
    @EnvironmentObject private var modelo: Modelo

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                IconoApp(lado: 104).padding(.top, 28).padding(.bottom, 16)
                Text("Coritos Taquiycuna").font(.app(24, .bold)).accessibilityAddTraits(.isHeader)
                Text("Versión \(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")")
                    .font(.app(16)).foregroundColor(.textoSuave).padding(.top, 4).padding(.bottom, 8)
                ForEach(Array((modelo.cancionero?.presentacion ?? []).enumerated()), id: \.offset) { _, ficha in
                    tarjeta(ficha)
                }
            }
            .padding(.bottom, 24)
        }
        .background(Color.fondo.ignoresSafeArea())
        .navigationTitle("Acerca de la app")
        .barraDeTitulo()
    }

    private func tarjeta(_ ficha: Ficha) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            if let titulo = ficha.titulo { TituloSeccion(texto: titulo) }
            VStack(alignment: .leading, spacing: 8) {
                ForEach(Array(ficha.texto.enumerated()), id: \.offset) { _, parrafo in
                    conEstilo(parrafo, medida(16))
                        .lineSpacing(3)
                        .multilineTextAlignment(ficha.centrada ? .center : .leading)
                        .frame(maxWidth: .infinity, alignment: ficha.centrada ? .center : .leading)
                }
            }
            .padding(18)
            .background(RoundedRectangle(cornerRadius: 16).fill(Color.tarjeta))
            .padding(.horizontal, 20)
            .padding(.top, ficha.titulo == nil ? 20 : 0)
        }
    }
}

private struct TituloSeccion: View {
    let texto: String

    var body: some View {
        Text(texto)
            .font(.app(15, .semibold))
            .foregroundColor(.principal)
            .padding(.horizontal, 20).padding(.top, 20).padding(.bottom, 8)
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityAddTraits(.isHeader)
    }
}

/// El icono de la app, como se ve en el inicio del celular.
struct IconoApp: View {
    let lado: CGFloat

    var body: some View {
        Image("Logo")
            .resizable()
            .frame(width: lado, height: lado)
            .clipShape(RoundedRectangle(cornerRadius: lado * 0.225, style: .continuous))
            .accessibilityHidden(true)
    }
}
