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
        XCTAssertTrue(entrar.waitForExistence(timeout: 30))
        entrar.tap()
    }

    private func texto(_ parte: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", parte)).firstMatch
    }

    private func espera(_ elemento: XCUIElement, _ linea: UInt = #line) {
        XCTAssertTrue(elemento.waitForExistence(timeout: 15), line: linea)
    }

    func testRecorrido() {
        espera(app.buttons["Entrar"])
        captura("01-bienvenida")
        entrar()
        espera(texto("A LA BATALLA"))
        captura("02-lista")

        texto("A LA BATALLA").tap()
        espera(app.buttons["Siguiente"])
        captura("03-letra")
        app.buttons["Siguiente"].tap()
        espera(texto("2 de "))
        app.swipeLeft()
        espera(texto("3 de "))
        app.buttons["Agrandar la letra"].tap()
        espera(texto("110 %"))
        app.buttons["Achicar la letra"].tap()
        app.buttons["Agregar a favoritos"].tap()
        espera(app.buttons["Quitar de favoritos"])
        app.navigationBars.buttons.element(boundBy: 0).tap()
        espera(texto("Sigue donde te quedaste"))
        captura("04-sigue-donde-te-quedaste")

        let buscador = app.textFields.firstMatch
        buscador.tap()
        buscador.typeText("jehova es mi pastor")
        espera(texto("Salmos 23"))
        captura("05-busqueda")
        app.buttons["Borrar búsqueda"].tap()

        app.buttons["Ir a un número"].firstMatch.tap()
        espera(app.buttons["5"])
        app.buttons["5"].tap()
        app.buttons["1"].tap()
        captura("06-teclado")
        app.buttons["Ir"].tap()
        espera(texto("51 de "))
    }

    func testSecciones() {
        entrar()
        app.tabBars.buttons["Recopilación"].tap()
        espera(texto("Conferencias Bíblicas"))
        captura("07-recopilacion")
        texto("Conferencias Bíblicas").tap()
        espera(texto("ANHELO TRABAJAR"))
        captura("08-album")

        app.tabBars.buttons["Quechua"].tap()
        espera(texto("CRISTO, DIOSPA CHURIN"))
        captura("09-quechua")
        texto("CRISTO, DIOSPA CHURIN").tap()
        espera(texto("G. A."))
        captura("10-himno")
        app.buttons["Agregar a favoritos"].tap()
        app.navigationBars.buttons.element(boundBy: 0).tap()
        app.buttons.matching(NSPredicate(format: "label == 'Coritos'")).firstMatch.tap()
        espera(texto("Pitaj kanta salvasunka"))
        captura("10b-quechua-coritos")

        app.tabBars.buttons["Favoritos"].tap()
        espera(texto("1 corito"))
        captura("11-favoritos")
    }

    func testAjustesYTemaOscuro() {
        entrar()
        app.buttons["Ajustes"].firstMatch.tap()
        espera(texto("Automático"))
        captura("12-ajustes")
        app.buttons["Oscuro"].tap()
        captura("13-ajustes-oscuro")
        texto("Acerca de la app").tap()
        espera(texto("Versión 1.0"))
        captura("14-acerca")
        app.tabBars.buttons["Coritos"].tap()
        espera(texto("A LA BATALLA"))
        captura("15-lista-oscura")
        texto("A LA BATALLA").tap()
        espera(app.buttons["Siguiente"])
        captura("16-letra-oscura")
    }

    /// Lo que se eligió sigue ahí al cerrar y volver a abrir.
    func testRecuerda() {
        entrar()
        espera(texto("A LA BATALLA"))
        texto("A LA BATALLA").tap()
        app.buttons["Agregar a favoritos"].tap()
        app.buttons["Agrandar la letra"].tap()
        espera(texto("110 %"))
        app.terminate()
        app.launchArguments = []
        app.launch()
        espera(texto("Sigue donde te quedaste"))
        XCTAssertFalse(app.buttons["Entrar"].exists)
        texto("Sigue donde te quedaste").tap()
        espera(app.buttons["Quitar de favoritos"])
        espera(texto("110 %"))
    }
}
