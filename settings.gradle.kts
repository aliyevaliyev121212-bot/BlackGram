pluginManagement {
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
    }
}
rootProject.name = "blackgram"
include(":server")
// Для сборки только сервера (Docker, серверный CI) Android SDK не нужен: -PserverOnly
if (!providers.gradleProperty("serverOnly").isPresent) {
    include(":app")
}
