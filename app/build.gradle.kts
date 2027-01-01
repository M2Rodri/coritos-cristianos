import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.m2rodri.coritos"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // No se cambia nunca: con otro identificador, Android la trataría como otra app.
        applicationId = "com.m2rodri.coritos"
        minSdk = 24
        targetSdk = 36
        // scripts/probar_actualizacion.py compila además una versión de prueba más nueva.
        versionCode = System.getenv("CODIGO_PRUEBA")?.toInt() ?: 17
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
            "String",
            "URL_RAMAS",
            "\"https://github.com/m2rodri/coritos-cristianos.git/info/refs?service=git-upload-pack\"",
        )
        buildConfigField(
            "String",
            "URL_CORITOS",
            "\"https://raw.githubusercontent.com/m2rodri/coritos-cristianos/%s/contenido/coritos.json\"",
        )
        buildConfigField(
            "String",
            "URL_RESPALDO",
            "\"https://cdn.jsdelivr.net/gh/m2rodri/coritos-cristianos@main/contenido/coritos.json\"",
        )
        // La llave que comprueba la firma de los coritos. La que firma no está en el repositorio.
        val llaveCoritos = file(System.getenv("LLAVE_PRUEBA") ?: "../scripts/llave-coritos.pem").readLines()
            .filterNot { it.startsWith("-") }.joinToString("")
        val llaveHexadecimal = Base64.getDecoder().decode(llaveCoritos).joinToString("") { "%02x".format(it) }
        buildConfigField("String", "LLAVE_CORITOS", "\"$llaveHexadecimal\"")
    }

    // La llave llega por variables de entorno; sin ellas, el APK definitivo sale sin firmar.
    val llave = System.getenv("LLAVE_ARCHIVO")
    if (llave != null) {
        signingConfigs.create("definitiva") {
            storeFile = file(llave)
            storePassword = System.getenv("LLAVE_CLAVE")
            keyAlias = "coritos"
            keyPassword = System.getenv("LLAVE_CLAVE")
        }
    }

    buildTypes {
        debug {
            // La versión de prueba se instala aparte de la definitiva.
            applicationIdSuffix = ".prueba"
            versionNameSuffix = "-prueba"
            System.getenv("SERVIDOR_PRUEBA")?.let {
                buildConfigField("String", "URL_RAMAS", "\"$it/ramas\"")
                buildConfigField("String", "URL_CORITOS", "\"$it/archivo/%s\"")
            }
            // Los tests no pueden esperar tanto como la gente.
            buildConfigField("long", "PAUSA_MS", "15_000L")
            buildConfigField("long", "MINIMO_ENTRE_CONSULTAS_MS", "0L")
        }
        release {
            // Cada cuánto se buscan coritos nuevos con la app a la vista, y cuánto se espera como mínimo al volver a entrar.
            // GitHub limita las consultas por conexión, y en una asamblea muchos celulares comparten la misma.
            buildConfigField("long", "PAUSA_MS", "${15 * 60_000}L")
            buildConfigField("long", "MINIMO_ENTRE_CONSULTAS_MS", "${5 * 60_000}L")
            signingConfig = signingConfigs.findByName("definitiva")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // El mismo archivo que la app descarga de GitHub viaja también dentro del APK.
    sourceSets["main"].assets.directories += "../contenido"
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)

    testImplementation(libs.junit)
    testImplementation(libs.json)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}
