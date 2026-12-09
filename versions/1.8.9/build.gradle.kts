import java.util.Properties

plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.16-SNAPSHOT"
    id("legacy-looming") version "1.16-SNAPSHOT"
    id("com.gradleup.shadow") version "9.6.1"
}

val root: Directory = layout.projectDirectory.dir("../..")
val shared = Properties().apply { root.file("gradle.properties").asFile.inputStream().use { load(it) } }
val minecraft = property("minecraft_version") as String

group = shared.getProperty("maven_group")
version = "${shared.getProperty("mod_version")}+$minecraft"

base {
    archivesName = shared.getProperty("archives_base_name")
}

// Sources of the newest version that only differ in import names, listed in shared.txt.
val portSources = tasks.register<Sync>("portSources") {
    val imports = file("imports.txt").readLines().filter { it.isNotBlank() }
        .map { it.substringBefore('=') to it.substringAfter('=') }
    val names = file("shared.txt").readLines().filter { it.isNotBlank() }
    inputs.file("imports.txt")
    from(root.dir("src/main/java/me/cxiy/cxvisuals")) {
        include(names)
        into("me/cxiy/cxvisuals")
        filter { line: String -> imports.fold(line) { text, (new, old) -> text.replace(new, old) } }
    }
    into(layout.buildDirectory.dir("ported"))
}

// 1.8.9 reads language files as key=value and sounds with a category.
val legacyAssets = tasks.register<LegacyAssets>("legacyAssets") {
    source.set(root.dir("src/main/resources/assets/cxvisuals"))
    output.set(layout.buildDirectory.dir("legacyAssets"))
}

sourceSets {
    main {
        java.srcDir(portSources)
        java.srcDir(root.dir("src/lib/java"))
        resources.srcDir(root.dir("src/lib/resources"))
        resources.srcDir(legacyAssets)
    }
}

val gametest: SourceSet = sourceSets.create("gametest") {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}

val bundled: Configuration = configurations.create("bundled")

dependencies {
    minecraft("com.mojang:minecraft:$minecraft")
    mappings(legacy.yarn(minecraft, property("yarn_build") as String))
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.legacyfabric.legacy-fabric-api:legacy-fabric-api:${property("fabric_api_version")}")

    bundled("com.google.code.gson:gson:2.13.1") { isTransitive = false }
    bundled("org.joml:joml:1.10.8") { isTransitive = false }
    implementation("com.google.code.gson:gson:2.13.1")
    implementation("org.joml:joml:1.10.8")
    compileOnly("org.jspecify:jspecify:1.0.0")
    annotationProcessor("net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7")
}

loom {
    // Loom's default console layout needs a newer log4j than 1.8.9 ships.
    log4jConfigs.setFrom(file("log4j-dev.xml"))
    // The mixin annotation processor writes the refmap that maps yarn names to intermediary.
    mixin {
        useLegacyMixinAp = true
        defaultRefmapName = "cxvisuals-refmap.json"
    }
    mods {
        register("cxvisuals") {
            sourceSet(sourceSets.main.get())
        }
        register("cxvisuals-gametest") {
            sourceSet(gametest)
        }
    }
    runs {
        register("gametest") {
            client()
            source(gametest)
            runDir("run/gametest")
            programArgs("--width", "1280", "--height", "720", "--username", "CxTester")
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(shared.getProperty("jdk_version").toInt()))
    }
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    processResources {
        val props = mapOf(
            "version" to project.version,
            "jdk_version" to shared.getProperty("jdk_version"),
            "loader_version" to project.property("loader_version")
        )
        inputs.properties(props)
        filesMatching("fabric.mod.json") {
            expand(props)
        }
    }

    // The game ships Gson 2.2.4, so the newer one travels inside the jar under its own name.
    shadowJar {
        configurations = listOf(bundled)
        archiveClassifier = "bundled"
        relocate("com.google.gson", "me.cxiy.cxvisuals.shaded.gson")
        relocate("org.joml", "me.cxiy.cxvisuals.shaded.joml")
        exclude("META-INF/versions/**", "module-info.class", "META-INF/maven/**")
    }

    remapJar {
        dependsOn(shadowJar)
        inputFile = shadowJar.flatMap { it.archiveFile }
    }
}
