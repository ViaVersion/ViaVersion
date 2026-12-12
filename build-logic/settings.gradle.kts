pluginManagement {
    repositories {
        // The plugin portal redirects to Maven Central for artifacts hosted there, which keeps rate-limiting actions...
        maven("https://repo.papermc.io/repository/maven-public/")
        gradlePluginPortal()
    }
}
