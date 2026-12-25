/*
 * Checks that the guides in docs/ still match the code, since a guide that points at a file that's
 * gone is worse than none.
 */
package io.github.lionblaze55.aquilo

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The guides and the comments at the top of files. Tests run in the app folder, so the project is one up. */
class DocsTest {
    private val project = File("..")
    private val guides = (project.resolve("docs").listFiles().orEmpty().toList() + project.resolve("README.md") + project.resolve("CONTRIBUTING.md"))
        .filter { it.name.endsWith(".md") }
    private val source = listOf("src/main", "src/test", "../site", "../tools", "../.github").map { File(it) }.flatMap { it.walkTopDown() }.map { it.name }.toSet()

    /** Every code file that a guide or comment mentions exists. */
    @Test fun filesExist() {
        val code = File("src/main/java").walkTopDown().filter { it.name.endsWith(".kt") || it.name.endsWith(".md") }
        val missing = (guides + code).flatMap { file ->
            Regex("""[A-Za-z][\w-]*\.kt\b""").findAll(file.readText()).map { it.value }.filter { it !in source }.map { "${file.name} mentions $it" }.toList()
        }
        assertEquals(emptyList<String>(), missing.distinct())
    }

    /** Every link from one guide to another works, including the ones to a heading. */
    @Test fun linksWork() {
        val broken = guides.flatMap { file ->
            Regex("""]\(([^)#\s:]*\.md)?(#[^)\s]+)?\)""").findAll(file.readText()).filter { it.value != "]()" }.mapNotNull { link ->
                val target = if (link.groupValues[1].isEmpty()) file else file.parentFile.resolve(link.groupValues[1])
                val heading = link.groupValues[2].removePrefix("#")
                val headings = if (target.exists()) target.readLines().filter { it.startsWith("#") }.map { slug(it) } else null
                if (headings == null || heading.isNotEmpty() && heading !in headings) "${file.name}: ${link.value}" else null
            }.toList()
        }
        assertEquals(emptyList<String>(), broken)
    }

    /** A heading as it's written in a link: "## Add a tile" becomes "add-a-tile". */
    private fun slug(heading: String) = heading.trimStart('#').trim().lowercase().replace(Regex("[^\\w\\s-]"), "").replace(' ', '-')
}
