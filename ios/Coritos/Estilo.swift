import SwiftUI

private func color(_ claro: UInt32, _ oscuro: UInt32) -> Color {
    func partes(_ c: UInt32) -> UIColor {
        UIColor(red: CGFloat(c >> 16 & 0xFF) / 255, green: CGFloat(c >> 8 & 0xFF) / 255, blue: CGFloat(c & 0xFF) / 255, alpha: 1)
    }
    let (enClaro, enOscuro) = (partes(claro), partes(oscuro))
    return Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? enOscuro : enClaro })
}

/// Los mismos colores que en Android (Tema.kt).
extension Color {
    static let principal = color(0x3650B0, 0xB4C5FF)
    static let sobrePrincipal = color(0xFFFFFF, 0x1B2D60)
    static let destacado = color(0xDDE3FA, 0x3F4559)
    static let sobreDestacado = color(0x1B2560, 0xDCE2F9)
    static let fondo = color(0xFFFFFF, 0x111318)
    static let texto = color(0x1A1C22, 0xE3E2E9)
    static let textoSuave = color(0x5A5E6E, 0xC5C6D0)
    static let hoja = color(0xF8F9FE, 0x16181E)
    static let barra = color(0xF1F3FB, 0x1D1F25)
    static let tarjeta = color(0xECEFF8, 0x282A2F)
    static let campo = color(0xE6E9F4, 0x33353A)
    static let borde = color(0xDCE0EC, 0x44464F)
}

/// `puntos` con el tamaño de texto que la persona eligió en los ajustes del iPhone, hasta un límite para que todo entre.
func medida(_ puntos: CGFloat) -> CGFloat {
    min(UIFontMetrics.default.scaledValue(for: puntos), puntos * 1.6)
}

extension Font {
    static func app(_ puntos: CGFloat, _ peso: Font.Weight = .regular) -> Font { .system(size: medida(puntos), weight: peso) }

    /// La de las letras. Con `delLibro`, la del himnario impreso, un Times.
    static func letra(_ puntos: CGFloat, delLibro: Bool, negrita: Bool = false, cursiva: Bool = false) -> Font {
        if delLibro {
            let nombre = negrita ? (cursiva ? "Tinos-BoldItalic" : "Tinos-Bold") : (cursiva ? "Tinos-Italic" : "Tinos-Regular")
            return .custom(nombre, fixedSize: puntos)
        }
        let fuente = Font.system(size: puntos, weight: negrita ? .bold : .regular)
        return cursiva ? fuente.italic() : fuente
    }
}

/// Una línea con sus negritas y cursivas.
func conEstilo(_ linea: String, _ puntos: CGFloat, delLibro: Bool = false, negrita: Bool = false, cursiva: Bool = false) -> Text {
    var texto = AttributedString()
    for tramo in tramos(linea) {
        var parte = AttributedString(tramo.texto)
        parte.font = .letra(puntos, delLibro: delLibro, negrita: negrita || tramo.negrita, cursiva: cursiva || tramo.cursiva)
        texto += parte
    }
    return Text(texto)
}

struct Aviso: View {
    let texto: String

    var body: some View {
        Text(texto)
            .font(.app(16))
            .foregroundColor(.textoSuave)
            .multilineTextAlignment(.center)
            .padding(32)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
    }
}
