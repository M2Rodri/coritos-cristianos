import SwiftUI

/// Lee trazos escritos como en un SVG, igual que los dibujos de Android. Es `nil` si están mal escritos.
func trazo(_ texto: String) -> Path? {
    var lector = LectorDeTrazos(texto)
    return lector.leer()
}

private struct LectorDeTrazos {
    private let c: [Character]
    private var i = 0

    init(_ texto: String) { c = Array(texto) }

    private mutating func saltar() {
        while i < c.count, c[i] == " " || c[i] == "," || c[i].isNewline || c[i] == "\t" { i += 1 }
    }

    private mutating func numero() -> CGFloat? {
        saltar()
        var texto = ""
        var punto = false
        if i < c.count, c[i] == "-" || c[i] == "+" {
            texto.append(c[i])
            i += 1
        }
        while i < c.count, c[i].isNumber || (c[i] == "." && !punto) {
            if c[i] == "." { punto = true }
            texto.append(c[i])
            i += 1
        }
        return Double(texto).map { CGFloat($0) }
    }

    /// En los arcos, los dos indicadores pueden ir pegados: "0,01-2".
    private mutating func indicador() -> Bool? {
        saltar()
        guard i < c.count, c[i] == "0" || c[i] == "1" else { return nil }
        defer { i += 1 }
        return c[i] == "1"
    }

    mutating func leer() -> Path? {
        var p = Path()
        var actual = CGPoint.zero
        var inicio = CGPoint.zero
        var control: CGPoint?
        var orden: Character = " "
        while true {
            saltar()
            guard i < c.count else { return p.isEmpty ? nil : p }
            if c[i].isLetter {
                orden = c[i]
                i += 1
            } else if orden == " " || orden == "z" || orden == "Z" {
                return nil
            }
            let relativo = orden.isLowercase
            let base = relativo ? actual : .zero
            func punto(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: base.x + x, y: base.y + y) }
            var nuevoControl: CGPoint?
            switch orden.lowercased() {
            case "m":
                guard let x = numero(), let y = numero() else { return nil }
                actual = punto(x, y)
                inicio = actual
                p.move(to: actual)
                orden = relativo ? "l" : "L"
            case "l":
                guard let x = numero(), let y = numero() else { return nil }
                actual = punto(x, y)
                p.addLine(to: actual)
            case "h":
                guard let x = numero() else { return nil }
                actual.x = base.x + x
                p.addLine(to: actual)
            case "v":
                guard let y = numero() else { return nil }
                actual.y = base.y + y
                p.addLine(to: actual)
            case "c":
                guard let a = numero(), let b = numero(), let d = numero(), let e = numero(),
                      let x = numero(), let y = numero() else { return nil }
                actual = punto(x, y)
                nuevoControl = punto(d, e)
                p.addCurve(to: actual, control1: punto(a, b), control2: punto(d, e))
            case "s":
                guard let d = numero(), let e = numero(), let x = numero(), let y = numero() else { return nil }
                let primero = control.map { CGPoint(x: 2 * actual.x - $0.x, y: 2 * actual.y - $0.y) } ?? actual
                actual = punto(x, y)
                nuevoControl = punto(d, e)
                p.addCurve(to: actual, control1: primero, control2: punto(d, e))
            case "q":
                guard let a = numero(), let b = numero(), let x = numero(), let y = numero() else { return nil }
                actual = punto(x, y)
                p.addQuadCurve(to: actual, control: punto(a, b))
            case "a":
                guard let rx = numero(), let ry = numero(), let giro = numero(), let grande = indicador(),
                      let horario = indicador(), let x = numero(), let y = numero() else { return nil }
                let fin = punto(x, y)
                arco(&p, de: actual, a: fin, rx: abs(rx), ry: abs(ry), giro: giro * .pi / 180, grande: grande, horario: horario)
                actual = fin
            case "z":
                p.closeSubpath()
                actual = inicio
            default:
                return nil
            }
            control = nuevoControl
        }
    }

    /// De la forma en que lo escribe SVG a un arco con centro, como explica su especificación.
    private func arco(_ p: inout Path, de a: CGPoint, a b: CGPoint, rx: CGFloat, ry: CGFloat,
                      giro: CGFloat, grande: Bool, horario: Bool) {
        guard a != b else { return }
        guard rx > 0, ry > 0 else { return p.addLine(to: b) }
        let (cosG, sinG) = (cos(giro), sin(giro))
        let (dx, dy) = ((a.x - b.x) / 2, (a.y - b.y) / 2)
        let (x, y) = (cosG * dx + sinG * dy, -sinG * dx + cosG * dy)
        let ajuste = max(1, sqrt(x * x / (rx * rx) + y * y / (ry * ry)))
        let (rx, ry) = (rx * ajuste, ry * ajuste)
        let abajo = rx * rx * y * y + ry * ry * x * x
        let factor = sqrt(max(0, rx * rx * ry * ry - abajo) / abajo) * (grande == horario ? -1 : 1)
        let (cx, cy) = (factor * rx * y / ry, -factor * ry * x / rx)
        let centro = CGPoint(x: cosG * cx - sinG * cy + (a.x + b.x) / 2, y: sinG * cx + cosG * cy + (a.y + b.y) / 2)
        let desde = atan2((y - cy) / ry, (x - cx) / rx)
        var recorrido = atan2((-y - cy) / ry, (-x - cx) / rx) - desde
        if horario && recorrido < 0 { recorrido += 2 * .pi }
        if !horario && recorrido > 0 { recorrido -= 2 * .pi }
        let forma = CGAffineTransform(translationX: centro.x, y: centro.y).rotated(by: giro).scaledBy(x: rx, y: ry)
        p.addRelativeArc(center: .zero, radius: 1, startAngle: .radians(desde), delta: .radians(recorrido), transform: forma)
    }
}

/// Los mismos dibujos del menú de Android, de 24 x 24.
enum Dibujo {
    static let libro = Icono(
        dibujo: "M12,6c-2.5,-1.8 -5.5,-2 -9,-1.5v14c3.5,-0.5 6.5,-0.3 9,1.5c2.5,-1.8 5.5,-2 9,-1.5v-14C17.5,4 14.5,4.2 12,6zM12,6v14",
        lleno: "M11.2,5.4C8.6,3.6 5.6,3.4 2,3.9V19.6c3.6,-0.5 6.6,-0.4 9.2,1.4zM12.8,5.4C15.4,3.6 18.4,3.4 22,3.9V19.6c-3.6,-0.5 -6.6,-0.4 -9.2,1.4z"
    )
    static let album = Icono(
        dibujo: "M5,7h14a2,2 0,0 1,2 2v10a2,2 0,0 1,-2 2H5a2,2 0,0 1,-2 -2V9a2,2 0,0 1,2 -2zM6,3.5h12M10.5,17v-5l4,-0.8v4.5M7.5,17a1.5,1.5 0,1 0,3 0a1.5,1.5 0,1 0,-3 0M11.5,15.7a1.5,1.5 0,1 0,3 0a1.5,1.5 0,1 0,-3 0",
        lleno: "M6,2.5h12v2H6zM5,6h14a3,3 0,0 1,3 3v10a3,3 0,0 1,-3 3H5a3,3 0,0 1,-3 -3V9a3,3 0,0 1,3 -3zM11.6,9.8h3.8v2h-2v4.7a2.1,2.1 0,1 1,-1.8 -2.08z"
    )
    static let quechua = Icono(
        dibujo: "M2.5,20L9,9.5L12.7,15.4L15,12L21.5,20zM14.5,6.2a2.5,2.5 0,1 0,5 0a2.5,2.5 0,1 0,-5 0z",
        lleno: "M2.5,20L9,9.5L12.7,15.4L15,12L21.5,20zM14.5,6.2a2.5,2.5 0,1 0,5 0a2.5,2.5 0,1 0,-5 0z"
    )
    static let corazon = Icono(
        dibujo: "M12,20C5.7,14.6 3,12 3,8.5C3,6 5,4 7.5,4C9.4,4 11,5 12,6.6C13,5 14.6,4 16.5,4C19,4 21,6 21,8.500C21,12 18.3,14.6 12,20z",
        lleno: "M12,20C5.7,14.6 3,12 3,8.5C3,6 5,4 7.5,4C9.4,4 11,5 12,6.6C13,5 14.6,4 16.5,4C19,4 21,6 21,8.500C21,12 18.3,14.6 12,20z"
    )

    /// La rama que va de fondo en la hoja de cada corito, de 200 x 200.
    static let hojas: Path = trazo("""
    M70,196 Q92,120 128,14 L131,15 Q97,120 74,197z M80.0,168.0 Q64.4,139.7 27.4,143.5 Q48.3,174.2 80.0,168.0z
    M82.0,158.0 Q113.3,165.8 135.8,136.3 Q99.1,130.6 82.0,158.0z M88.8,140.0 Q78.3,111.9 43.8,110.8 Q58.9,141.8
    88.8,140.0z M90.8,130.0 Q120.6,133.4 137.2,103.2 Q102.8,102.5 90.8,130.0z M97.6,112.0 Q91.8,84.9 60.5,79.7
    Q70.0,110.0 97.6,112.0z M99.6,102.0 Q127.3,101.5 138.4,71.7 Q106.8,75.3 99.6,102.0z M106.4,84.0 Q104.8,58.7
    77.0,50.2 Q81.6,78.9 106.4,84.0z M108.4,74.0 Q133.5,70.2 139.5,41.8 Q111.3,48.8 108.4,74.0z M115.2,56.0
    Q117.2,33.0 93.2,22.1 Q93.4,48.5 115.2,56.0z M117.2,46.0 Q139.4,39.6 140.9,13.3 Q116.4,22.9 117.2,46.0z
    M124.0,28.0 Q128.9,7.8 108.8,-4.6 Q105.4,18.8 124.0,28.0z M126.0,18.0 Q145.1,9.8 142.9,-13.8 Q122.1,-2.4
    126.0,18.0z M129.0,16.0 Q139.9,8.2 136.4,-6.8 Q124.7,3.3 129.0,16.0z
    """) ?? Path()
}

struct Hojas: Shape {
    func path(in r: CGRect) -> Path {
        Dibujo.hojas.applying(CGAffineTransform(translationX: r.minX, y: r.minY).scaledBy(x: r.width / 200, y: r.height / 200))
    }
}

extension Icono {
    @MainActor private static var hechos: [String: UIImage] = [:]

    /// El dibujo para el menú de abajo, que le pone el color.
    @MainActor
    func imagen(elegida: Bool) -> UIImage? {
        let texto = elegida ? lleno : dibujo
        let clave = "\(elegida) \(texto)"
        if let hecho = Self.hechos[clave] { return hecho }
        guard let trazo = trazo(texto) else { return nil }
        let lado: CGFloat = 26
        let imagen = UIGraphicsImageRenderer(size: CGSize(width: lado, height: lado)).image { contexto in
            let cg = contexto.cgContext
            cg.scaleBy(x: lado / 24, y: lado / 24)
            cg.setLineWidth(elegida ? 0.6 : 1.7)
            cg.setLineCap(.round)
            cg.setLineJoin(.round)
            if elegida {
                cg.addPath(trazo.cgPath)
                cg.fillPath(using: .evenOdd)
            }
            // En los llenos con huecos, el borde es fino para no taparlos.
            cg.addPath(trazo.cgPath)
            cg.strokePath()
        }.withRenderingMode(.alwaysTemplate)
        Self.hechos[clave] = imagen
        return imagen
    }
}
