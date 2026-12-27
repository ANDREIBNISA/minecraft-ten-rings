plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}

group = "com.example"
version = "1.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // Full server (Minecraft internals + Paper API).
    paperweight.paperDevBundle("26.3.build.277-stable")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.processResources {
    // Re-run when only the version changes, so paper-plugin.yml never keeps an old one.
    inputs.property("version", project.version)
    filesMatching("paper-plugin.yml") {
        expand("version" to project.version)
    }
}

// ./gradlew sim: the plugin's real classes in a pretend world, see CLAUDE.md. Never part of the jar.
val sim: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    // Its own Combat comes before the plugin's.
    runtimeClasspath = output + sourceSets.main.get().output + sourceSets.main.get().compileClasspath
}

tasks.register<JavaExec>("sim") {
    description = "Checks the game rules without a server."
    group = "verification"
    classpath = sim.runtimeClasspath
    mainClass = "com.example.minecrafttenringsplugin.Sim"
    workingDir = temporaryDir
    maxHeapSize = "768m"
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
}
