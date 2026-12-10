import java.util.Properties

plugins {
    id("net.fabricmc.fabric-loom") version "1.17-SNAPSHOT"
}

val mc = providers.gradleProperty("mc").orElse(providers.gradleProperty("minecraft_version")).get()

val versionProps = Properties().apply {
    val file = layout.projectDirectory.file("versions/$mc.properties").asFile
    require(file.isFile) { "Unsupported Minecraft version $mc, missing ${file.name}" }
    file.inputStream().use { load(it) }
}

fun prop(name: String): String =
    providers.gradleProperty(name).orNull ?: versionProps.getProperty(name) ?: providers.gradleProperty(name).get()

group = prop("maven_group")
version = "${prop("mod_version")}+$mc"

base {
    archivesName = prop("archives_base_name")
}

val lib: SourceSet = sourceSets.create("lib") {
    java.srcDir("src/lib/java")
}

val portDir = layout.projectDirectory.dir("versions/$mc")

if (portDir.file("imports.txt").asFile.isFile) {
    val port = { kind: String, name: String ->
        tasks.register<PortSources>("port$name") {
            source.set(layout.projectDirectory.dir("src/main/$kind"))
            layout.projectDirectory.dir("src/mc/$mc/$kind").takeIf { it.asFile.isDirectory }?.let { overlay.set(it) }
            rules.set(portDir)
            this.kind.set(if (kind == "java") "java" else "shader")
            output.set(layout.buildDirectory.dir("ported/$mc/$kind"))
        }
    }
    val portJava = port("java", "Java")
    val portResources = port("resources", "Resources")
    sourceSets.main {
        java.setSrcDirs(listOf(portJava.flatMap { it.output }))
        resources.setSrcDirs(listOf(portResources.flatMap { it.output }))
    }
}

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    implementation("net.fabricmc:fabric-loader:${prop("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")

    "libCompileOnly"("com.google.code.gson:gson:2.13.1")
    "libCompileOnly"("org.joml:joml:1.10.8")
    compileOnly("maven.modrinth:sodium:${prop("sodium_version")}")
    implementation(lib.output)
}

loom {
    mods {
        register("cxvisuals") {
            sourceSet(sourceSets.main.get())
            sourceSet(lib)
        }
    }
}

// Client gametests live in the untracked src/gametest folder.
if (file("src/gametest").isDirectory) {
    fabricApi {
        configureTests {
            createSourceSet = true
            modId = "cxvisuals-gametest"
            enableGameTests = false
            eula = true
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(prop("jdk_version").toInt()))
    }
}

tasks {
    processResources {
        val props = mapOf(
            "version" to project.version,
            "jdk_version" to prop("jdk_version"),
            "loader_version" to prop("loader_version"),
            "minecraft_range" to prop("minecraft_range")
        )
        inputs.properties(props)
        filesMatching("fabric.mod.json") {
            expand(props)
        }
    }

    jar {
        from(lib.output)
        filesMatching("cxvisuals.mixins.json") {
            filter { line: String -> line.replace("\"defaultRequire\": 1", "\"defaultRequire\": 0") }
        }
    }

    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }
}

val gradlew = layout.projectDirectory.file(if (System.getProperty("os.name").startsWith("Windows")) "gradlew.bat" else "gradlew").asFile.absolutePath

mapOf(
    "runClient26_2" to listOf("runClient", "-Pmc=26.2"),
    "runClient26_3" to listOf("runClient", "-Pmc=26.3"),
    "runClient1_8_9" to listOf("-p", "versions/1.8.9", "runClient"),
).forEach { (name, arguments) ->
    tasks.register<Exec>(name) {
        group = "cxvisuals"
        description = "Starts the dev client for Minecraft ${name.removePrefix("runClient").replace('_', '.')}"
        workingDir = layout.projectDirectory.asFile
        commandLine(listOf(gradlew) + arguments)
    }
}
