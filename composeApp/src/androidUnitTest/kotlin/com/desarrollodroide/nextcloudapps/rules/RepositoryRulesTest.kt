package com.desarrollodroide.nextcloudapps.rules

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The rules of CONTRIBUTING.md that the compiler does not check. They are about paths and imports, so reading the files
 * is enough: a lint module of our own would say the same with ten times the code.
 */
class RepositoryRulesTest {

    private val root = File("..").canonicalFile

    /** The Kotlin files of the modules whose path has [path] in it. */
    private fun kotlin(path: String): List<File> = listOf("core", "feature", "composeApp").flatMap { folder ->
        root.resolve(folder).walkTopDown()
            .onEnter { it.name != "build" }
            .filter { it.extension == "kt" && Regex(path).containsMatchIn(it.invariantSeparatorsPath) }
    }.also { assertTrue(it.isNotEmpty(), "Nothing found in $path: the rule would check nothing") }

    private fun List<File>.having(rule: Regex): List<String> = flatMap { file ->
        file.readLines().withIndex()
            .filter { (_, line) -> rule.containsMatchIn(line) }
            .map { (index, line) -> "${file.relativeTo(root)}:${index + 1} ${line.trim()}" }
    }

    @Test
    fun `the shared code draws nothing`() = assertEquals(
        emptyList(),
        kotlin("/src/commonMain/").having(Regex("""^import androidx\.compose\."""))
    )

    @Test
    fun `the features only know the domain`() = assertEquals(
        emptyList(),
        kotlin("/feature/[a-z]+/src/(common|android|ios)Main/")
            .having(Regex("""^import com\.desarrollodroide\.nextcloudapps\.(data|network)\."""))
    )

    @Test
    fun `the domain does not know who gives it the data`() = assertEquals(
        emptyList(),
        kotlin("/core/domain/src/commonMain/")
            .having(Regex("""^import (com\.desarrollodroide\.nextcloudapps\.(data|network|feature)|androidx\.room|io\.ktor)\."""))
    )

    @Test
    fun `a feature does not know the others`() {
        val features = root.resolve("feature").list().orEmpty().filter { root.resolve("feature/$it/src").isDirectory }
        val broken = (features - "ui").flatMap { feature ->
            val others = (features - feature - "ui").joinToString("|")
            kotlin("/feature/$feature/src/")
                .having(Regex("""^import com\.desarrollodroide\.nextcloudapps\.(feature\.)?($others)\."""))
        }
        assertEquals(emptyList(), broken)
    }

    /** Kotlin/Native does not compile a comma in a name, and `./gradlew test` does not say so. */
    @Test
    fun `the names of the shared tests have no commas`() = assertEquals(
        emptyList(),
        kotlin("/src/(commonTest|iosTest)/").having(Regex("""^\s*fun `[^`]*,[^`]*`"""))
    )

    @Test
    fun `the tests write their own doubles`() = assertEquals(
        emptyList(),
        kotlin("/src/[a-zA-Z]*Test/").having(Regex("""^import (io\.mockk|org\.mockito|app\.cash\.turbine)\."""))
    )
}
