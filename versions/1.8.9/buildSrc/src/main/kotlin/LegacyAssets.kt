import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class LegacyAssets : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun convert() {
        val from = source.get().asFile
        val into = File(output.get().asFile, "assets/cxvisuals")
        into.deleteRecursively()
        File(from, "shaders").copyRecursively(File(into, "shaders"))
        File(from, "sounds").copyRecursively(File(into, "sounds"))
        val languages = mapOf("en_us" to "en_US", "de_de" to "de_DE", "ru_ru" to "ru_RU")
        File(into, "lang").mkdirs()
        languages.forEach { (modern, legacy) ->
            val entries = JsonSlurper().parse(File(from, "lang/$modern.json"), "UTF-8") as Map<*, *>
            File(into, "lang/$legacy.lang").writeText(
                entries.entries.joinToString("") { "${it.key}=${it.value}\n" }
            )
        }
        val sounds = JsonSlurper().parse(File(from, "sounds.json"), "UTF-8") as Map<*, *>
        val categorised = sounds.mapValues { (_, event) -> (event as Map<*, *>) + ("category" to "master") }
        File(into, "sounds.json").writeText(JsonOutput.toJson(categorised))
    }
}
