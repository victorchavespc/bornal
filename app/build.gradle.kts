import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

val versao = Properties().apply { rootProject.file("versao.properties").inputStream().use(::load) }

android {
    namespace = "io.github.victorchavespc.bornal"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.victorchavespc.bornal"
        minSdk = 29
        targetSdk = 37
        // Na publicação, o Actions passa um número maior que o da última versão.
        versionCode = (findProperty("bornal.versionCode") as String?)?.toInt() ?: 1
        versionName = versao.getProperty("nome")
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        // A chave definitiva só existe no Actions, vinda do segredo ASSINATURA.
        System.getenv("BORNAL_CHAVE")?.let { caminho ->
            create("definitiva") {
                storeFile = file(caminho)
                storeType = "PKCS12"
                storePassword = System.getenv("BORNAL_SENHA")
                keyAlias = "bornal"
                keyPassword = System.getenv("BORNAL_SENHA")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("definitiva")
        }
        // A versão final, com o mesmo R8, só que para o emulador: x86_64 e chave de teste.
        create("emulador") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            ndk { abiFilters += "x86_64" }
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

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("roborazzi.test.record", "true")
            it.environment("LC_ALL", "C.UTF-8")
            it.maxHeapSize = "2g"
            it.maxParallelForks = 2
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }
}

room { schemaDirectory("$projectDir/schemas") }

// As novidades vão dentro do APK: valem também para quem instalou sem internet.
androidComponents.onVariants { variante ->
    variante.sources.assets?.addGeneratedSourceDirectory(tasks.register<CopiarNovidades>("novidades${variante.name.replaceFirstChar(Char::uppercase)}") {
        origem.set(rootProject.layout.projectDirectory.file("novidades.txt"))
    }, CopiarNovidades::destino)
}

abstract class CopiarNovidades : DefaultTask() {
    @get:InputFile abstract val origem: RegularFileProperty
    @get:OutputDirectory abstract val destino: DirectoryProperty

    @TaskAction fun copiar() {
        origem.get().asFile.copyTo(destino.file("novidades.txt").get().asFile, overwrite = true)
    }
}

dependencies {
    implementation(project(":nucleo"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.work)
    implementation(libs.kotlinx.coroutines.android)
    // No aparelho vale o pacote para Android; nos testes, o de Linux que o nucleo já usa.
    implementation(variantOf(libs.zstd) { artifactType("aar") })
    implementation(libs.zxing)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.zstd)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
