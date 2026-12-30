import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    implementation(libs.xz)
    implementation(project(":roteador"))
    // Cada plataforma traz a própria parte nativa: o app usa o pacote para Android, os testes o de Linux.
    compileOnly(libs.zstd)
    testImplementation(libs.zstd)
    // Cifra das conversas. O app usa a edição para Android.
    compileOnly(libs.tink)
    testImplementation(libs.tink)
    // O motor do ditado. O app usa a edição para Android, com as mesmas classes.
    compileOnly(libs.onnxruntime)
    testImplementation(libs.onnxruntime)
    testImplementation(libs.junit)
}

tasks.test {
    // As gravações sem tratamento passam de 270 MB, e o teste que as junta segura duas cópias.
    maxHeapSize = "2g"
    // Nome de arquivo com acento, como no Android, seja qual for o idioma da máquina.
    environment("LC_ALL", "C.UTF-8")
    // O teste de FAT32 depende de um disco de prova: mudar a variável tem de rodar os testes de novo.
    inputs.property("fat32", providers.environmentVariable("BORNAL_FAT32").orElse(""))
    // Os guias moram no módulo app, mas são conferidos aqui, sem Android.
    val guias = rootProject.layout.projectDirectory.dir("app/src/main/assets/guias")
    inputs.dir(guias).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("bornal.guias", guias.asFile.path)
    // Livros de verdade para conferir o leitor. Sem eles, esses testes são pulados.
    inputs.property("zim", providers.environmentVariable("BORNAL_ZIM").orElse(""))
    // Mapas de verdade, para conferir rota e nome de rua: BORNAL_MAPAS aponta uma pasta com ruas.pmtiles, lugares.db e os .rd5.
    inputs.property("mapas", providers.environmentVariable("BORNAL_MAPAS").orElse(""))
    // O ditado de verdade: BORNAL_DITADO aponta o pacote, e BORNAL_FALAS uma pasta com sons .wav e o que cada um diz em .txt.
    inputs.property("ditado", providers.environmentVariable("BORNAL_DITADO").orElse(""))
    inputs.property("falas", providers.environmentVariable("BORNAL_FALAS").orElse(""))
    // A avaliação da IA lê e escreve fora da compilação: com ela ligada, os testes rodam sempre.
    val avaliacao = providers.environmentVariable("BORNAL_AVALIACAO").orElse("")
    inputs.property("avaliacao", avaliacao)
    outputs.upToDateWhen { avaliacao.get().isEmpty() }
    // Lida já aqui: a configuração guardada do Gradle repetia a pasta da avaliação anterior.
    if (avaliacao.get().isNotEmpty()) environment("BORNAL_AVALIACAO", avaliacao.get())
    val perfis = rootProject.layout.projectDirectory.dir("app/src/main/assets/rotas/perfis")
    inputs.dir(perfis).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("bornal.perfis", perfis.asFile.path)
}

kotlin.sourceSets.test { kotlin.srcDir("src/prova/kotlin") }
