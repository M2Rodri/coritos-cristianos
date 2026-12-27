buildscript {
    dependencies {
        // AGP trae Kotlin incluido; aquí se fija la misma versión que usa el compilador de Compose.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
}
