plugins {
    `kotlin-dsl`
}

repositories {
    // The plugin portal redirects to Maven Central for artifacts hosted there, which keeps rate-limiting actions...
    maven("https://repo.papermc.io/repository/maven-public/")
    gradlePluginPortal()
}

dependencies {
    implementation("com.gradleup.shadow:shadow-gradle-plugin:9.6.1")

    // A nice no-conflict comment for patching in downgrading
}
