import XCTest

/// Usa la app como una persona y guarda una captura de cada pantalla.
final class PruebasPantalla: XCTestCase {
    private var app: XCUIApplication!

    override func setUp() {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-de-cero"]
        app.launch()
    }

    private func captura(_ nombre: String) {
        Thread.sleep(forTimeInterval: 1)
        let foto = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        foto.name = nombre
        foto.lifetime = .keepAlways
        add(foto)
    }

    private func entrar() {
        let entrar = app.buttons["Entrar"]
        XCTAssertTrue(entrar.waitForExistence(timeout: 60))
        entrar.tap()
        // Hasta que el aviso no se va, tapa el menú de abajo.
        XCTAssertTrue(entrar.waitForNonExistence(timeout: 60))
    }

    private func texto(_ parte: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", parte)).firstMatch
    }

    private func espera(_ elemento: XCUIElement, _ linea: UInt = #line) {
        if elemento.waitForExistence(timeout: 60) { return }
        captura("fallo")
        XCTFail("No apareció \(elemento). En la pantalla: \(app.staticTexts.allElementsBoundByIndex.prefix(12).map(\.label))", line: linea)
    }

    /// Las Mac de GitHub son lentas: se espera a que el botón esté antes de tocarlo.
    private func tocar(_ elemento: XCUIElement, _ linea: UInt = #line) {
        espera(elemento, linea)
        elemento.tap()
    }

    func testRecorrido() {
        espera(app.buttons["Entrar"])
        captura("01-bienvenida")
        entrar()
        espera(texto("A LA BATALLA"))
        captura("02-lista")

        tocar(texto("A LA BATALLA"))
        espera(app.buttons["Siguiente"])
        captura("03-letra")
        tocar(app.buttons["Siguiente"])
        espera(texto("2 de "))
        app.swipeLeft()
        espera(texto("3 de "))
        tocar(app.buttons["Agrandar la letra"])
        espera(texto("110 %"))
        tocar(app.buttons["Achicar la letra"])
        tocar(app.buttons["Agregar a favoritos"])
        espera(app.buttons["Quitar de favoritos"])
        tocar(app.navigationBars.buttons.element(boundBy: 0))
        espera(texto("Sigue donde te quedaste"))
        captura("04-sigue-donde-te-quedaste")

        let buscador = app.textFields.firstMatch
        tocar(buscador)
        espera(app.keyboards.firstMatch)
        buscador.typeText("jehova es mi pastor")
        espera(texto("Salmos 23"))
        captura("05-busqueda")
        tocar(app.buttons["Borrar búsqueda"])

        tocar(app.buttons["Ir a un número"].firstMatch)
        espera(app.buttons["5"])
        tocar(app.buttons["5"])
        tocar(app.buttons["1"])
        captura("06-teclado")
        tocar(app.buttons["Ir"])
        espera(texto("51 de "))
    }

    func testSecciones() {
        entrar()
        tocar(app.tabBars.buttons["Recopilación"])
        espera(texto("Conferencias Bíblicas"))
        captura("07-recopilacion")
        tocar(texto("Conferencias Bíblicas"))
        espera(texto("ANHELO TRABAJAR"))
        captura("08-album")

        tocar(app.tabBars.buttons["Quechua"])
        espera(texto("CRISTO, DIOSPA CHURIN"))
        captura("09-quechua")
        tocar(texto("CRISTO, DIOSPA CHURIN"))
        espera(texto("G. A."))
        captura("10-himno")
        tocar(app.buttons["Agregar a favoritos"])
        tocar(app.navigationBars.buttons.element(boundBy: 0))
        tocar(app.buttons["libro quechua"])
        espera(texto("Pitaj kanta salvasunka"))
        captura("10b-quechua-coritos")

        tocar(app.tabBars.buttons["Favoritos"])
        espera(texto("1 corito"))
        captura("11-favoritos")
    }

    /// Pasa muchas veces de una sección a otra, también con una letra abierta: la app no puede quedarse trabada.
    func testCambiarDeSeccion() {
        entrar()
        for vuelta in 1...4 {
            tocar(app.tabBars.buttons["Recopilación"])
            espera(texto(vuelta == 1 ? "Conferencias Bíblicas" : "ANHELO TRABAJAR"))
            if vuelta == 1 { tocar(texto("Conferencias Bíblicas")) }
            espera(texto("ANHELO TRABAJAR"))
            tocar(app.tabBars.buttons["Quechua"])
            tocar(texto("CRISTO, DIOSPA CHURIN"))
            tocar(app.buttons["Siguiente"])
            tocar(app.navigationBars.buttons.element(boundBy: 0))
            tocar(app.tabBars.buttons["Favoritos"])
            espera(texto("Toca el corazón"))
            tocar(app.tabBars.buttons["Coritos"])
            espera(texto("A LA BATALLA"))
        }
    }

    func testAjustesYTemaOscuro() {
        entrar()
        tocar(app.buttons["Ajustes"].firstMatch)
        espera(texto("Automático"))
        captura("12-ajustes")
        tocar(app.buttons["Oscuro"])
        captura("13-ajustes-oscuro")
        tocar(texto("Acerca de la app"))
        espera(texto("Versión 1.0"))
        captura("14-acerca")
        tocar(app.tabBars.buttons["Coritos"])
        espera(texto("A LA BATALLA"))
        captura("15-lista-oscura")
        tocar(texto("A LA BATALLA"))
        espera(app.buttons["Siguiente"])
        captura("16-letra-oscura")
    }

    /// Lo que se eligió sigue ahí al cerrar y volver a abrir.
    func testRecuerda() {
        entrar()
        espera(texto("A LA BATALLA"))
        tocar(texto("A LA BATALLA"))
        tocar(app.buttons["Agregar a favoritos"])
        tocar(app.buttons["Agrandar la letra"])
        espera(texto("110 %"))
        app.terminate()
        app.launchArguments = []
        app.launch()
        espera(texto("Sigue donde te quedaste"))
        XCTAssertFalse(app.buttons["Entrar"].exists)
        tocar(texto("Sigue donde te quedaste"))
        espera(app.buttons["Quitar de favoritos"])
        espera(texto("110 %"))
    }
}
