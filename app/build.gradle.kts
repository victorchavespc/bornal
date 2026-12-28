import com.android.apksig.ApkSigner
import com.android.build.api.artifact.ArtifactTransformationRequest
import com.android.build.api.artifact.SingleArtifact
import com.android.tools.profgen.ArtProfileSerializer
import com.android.tools.profgen.extractProfileAsDm
import com.android.zipflinger.BytesSource
import com.android.zipflinger.ZipArchive
import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Properties
import java.util.zip.Deflater
import java.util.zip.ZipInputStream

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
        minSdk = 35
        targetSdk = 37
        // Na publicação, o Actions passa um número maior que o da última versão.
        versionCode = (findProperty("bornal.versionCode") as String?)?.toInt() ?: 1
        versionName = versao.getProperty("nome")
        // O que a IA deixa preparado para a placa de vídeo só serve à versão do motor que o fez.
        buildConfigField("String", "MOTOR_DA_IA", "\"${libs.versions.litertlm.get()}\"")
        ndk { abiFilters += "arm64-v8a" }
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

    // O mapa-múndi é lido aos pedaços, direto do APK: comprimido, cada pedaço obrigaria a abrir o arquivo inteiro.
    androidResources { noCompress += "pmtiles" }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    // O livro de prova é o mesmo dos testes do nucleo.
    sourceSets.getByName("test").kotlin.directories += "../nucleo/src/prova/kotlin"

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
    variante.sources.assets?.addGeneratedSourceDirectory(tasks.register<TrazerMundo>("mundo${variante.name.replaceFirstChar(Char::uppercase)}") {
        val mundo = Properties().apply { rootProject.file("gradle/mundo.properties").inputStream().use(::load) }
        nome.set(mundo.getProperty("nome")); sha256.set(mundo.getProperty("sha256"))
        guardados.set(gradle.gradleUserHomeDir.resolve("bornal").path)
    }, TrazerMundo::destino)
    if (variante.isMinifyEnabled) {
        val tarefa = tasks.register<EmbutirPerfil>("perfil${variante.name.replaceFirstChar(Char::uppercase)}")
        val pedido = variante.artifacts.use(tarefa).wiredWithDirectories(EmbutirPerfil::entrada, EmbutirPerfil::saida).toTransformMany(SingleArtifact.APK)
        val chave = android.buildTypes.getByName(variante.buildType!!).signingConfig
        tarefa.configure {
            this.pedido.set(pedido)
            assinatura.set(chave?.run { listOf(storeFile!!.path, storeType ?: "PKCS12", storePassword!!, keyAlias!!, keyPassword!!) }.orEmpty())
        }
    }
}

/**
 * Do Android 15 em diante, o sistema compila já na instalação as partes que este perfil aponta, venha o APK de onde vier: loja, navegador ou outro celular.
 * O plugin do Android só põe no APK o perfil antigo, que só vale depois de o app abrir e o celular passar uma noite na tomada. A cada versão nova, tudo de novo.
 */
abstract class EmbutirPerfil : DefaultTask() {
    @get:InputDirectory abstract val entrada: DirectoryProperty
    @get:OutputDirectory abstract val saida: DirectoryProperty
    @get:Internal abstract val pedido: Property<ArtifactTransformationRequest<EmbutirPerfil>>
    /** Arquivo, tipo, senha, nome e senha da chave. Vazia: o APK sai sem assinatura, como entrou. */
    @get:Internal abstract val assinatura: ListProperty<String>

    @TaskAction fun embutir() = pedido.get().submit(this) { feito ->
        val pronto = saida.file(File(feito.outputFile).name).get().asFile
        val semAssinar = File(temporaryDir, pronto.name)
        File(feito.outputFile).copyTo(semAssinar, overwrite = true)
        ZipArchive(semAssinar.toPath()).use { it.add(BytesSource(perfil(semAssinar), "assets/art-profile/baseline.prof", Deflater.BEST_COMPRESSION)) }
        if (assinatura.get().isEmpty()) semAssinar.copyTo(pronto, overwrite = true) else assinar(semAssinar, pronto)
        semAssinar.delete()
        pronto
    }

    /** O mesmo perfil que já está no APK, escrito do jeito que o Android 12 em diante lê. */
    private fun perfil(apk: File): ByteArray {
        val pacote = ByteArrayOutputStream().also { extractProfileAsDm(apk, ArtProfileSerializer.V0_1_5_S, ArtProfileSerializer.METADATA_0_0_2, it) }
        return ZipInputStream(pacote.toByteArray().inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.first { it.name == "primary.prof" }
            zip.readBytes()
        }
    }

    private fun assinar(apk: File, pronto: File) {
        val (arquivo, tipo, senha, nome, senhaDaChave) = assinatura.get()
        val guarda = KeyStore.getInstance(tipo).apply { File(arquivo).inputStream().use { load(it, senha.toCharArray()) } }
        val quem = ApkSigner.SignerConfig.Builder(nome, guarda.getKey(nome, senhaDaChave.toCharArray()) as PrivateKey, guarda.getCertificateChain(nome).map { it as X509Certificate }).build()
        ApkSigner.Builder(listOf(quem)).setInputApk(apk).setOutputApk(pronto).setMinSdkVersion(35).setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(false).build().sign()
    }
}

/** O mapa-múndi não fica no repositório: vem da Release "mapas", com SHA-256 conferido, e é guardado para as próximas compilações. */
abstract class TrazerMundo : DefaultTask() {
    @get:Input abstract val nome: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Internal abstract val guardados: Property<String>
    @get:OutputDirectory abstract val destino: DirectoryProperty

    @TaskAction fun trazer() {
        val guardado = File(guardados.get(), nome.get())
        if (!guardado.exists() || resumo(guardado) != sha256.get()) {
            guardado.parentFile.mkdirs()
            val parcial = File.createTempFile("mundo", ".parcial", guardado.parentFile)
            URI("https://github.com/victorchavespc/bornal/releases/download/mapas/${nome.get()}").toURL().openStream().use { entrada -> parcial.outputStream().use { entrada.copyTo(it) } }
            if (resumo(parcial) != sha256.get()) throw GradleException("O mapa-múndi baixado não confere com gradle/mundo.properties")
            Files.move(parcial.toPath(), guardado.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }
        guardado.copyTo(destino.file("mundo.pmtiles").get().asFile, overwrite = true)
    }

    private fun resumo(arquivo: File) = MessageDigest.getInstance("SHA-256").digest(arquivo.readBytes()).joinToString("") { "%02x".format(it) }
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
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.compose)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.work)
    implementation(libs.litertlm)
    implementation(libs.onnxruntime.android)
    implementation(libs.kotlinx.coroutines.android)
    // No aparelho vale o pacote para Android; nos testes, o de Linux que o nucleo já usa.
    implementation(variantOf(libs.zstd) { artifactType("aar") })
    implementation(libs.zxing)
    implementation(libs.maplibre)
    implementation(libs.tink.android)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.xz)
    testImplementation(libs.zstd)
    testImplementation(libs.onnxruntime)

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
