plugins {
    alias(libs.plugins.android.test)
}

// Testes que mexem no app instalado, de fora, como uma pessoa faria. Sobrevivem à troca de versão do app.
android {
    namespace = "io.github.victorchavespc.bornal.aparelho"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        minSdk = 35
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        create("emulador") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

androidComponents {
    beforeVariants(selector().all()) { it.enable = it.buildType == "emulador" }
}

dependencies {
    // Faz o papel da outra pessoa na conversa por perto.
    implementation(project(":nucleo"))
    implementation(libs.tink.android)
    implementation(libs.junit)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.uiautomator)
}
