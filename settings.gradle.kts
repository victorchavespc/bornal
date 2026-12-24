pluginManagement {
    repositories {
        // O espelho vem antes: o Maven Central devolve 404 e 429 falsos em nuvens compartilhadas.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
        mavenCentral()
    }
}

rootProject.name = "Bornal"
include(":nucleo", ":roteador", ":app", ":aparelho")
