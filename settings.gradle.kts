pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "blackgram"
include(":server")
// Для сборки только сервера (Docker, серверный CI) Android SDK не нужен: -PserverOnly
if (!providers.gradleProperty("serverOnly").isPresent) {
    include(":app")
}
