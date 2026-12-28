/*
 * Checks that the wiki in docs/ still matches the code: that what it names exists, and that every file,
 * setting, widget and page is in it.
 */
package io.github.lionblaze55.aquilo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
                val target = if (link.groupValues[1].isEmpty()) file else file.resolveSibling(link.groupValues[1])
                val heading = link.groupValues[2].removePrefix("#")
                val headings = if (target.exists()) target.readLines().filter { it.startsWith("#") }.map { slug(it) } else null
                if (headings == null || heading.isNotEmpty() && heading !in headings) "${file.name}: ${link.value}" else null
            }.toList()
        }
        assertEquals(emptyList<String>(), broken)
    }

    /** The File guide has every code file, and Testing every test file. */
    @Test fun everyFileIsExplained() {
        /** The code files in [folder] that [guide] leaves out. */
        fun missing(folder: String, guide: String): List<String> {
            val text = project.resolve("docs/$guide").readText()
            return File(folder).walkTopDown().map { it.name }.filter { it.endsWith(".kt") && "`$it`" !in text }.toList()
        }
        assertEquals("Add a line for these to docs/File-guide.md", emptyList<String>(), missing("src/main/java", "File-guide.md"))
        assertEquals("Add a line for these to docs/Testing.md", emptyList<String>(), missing("src/test/java", "Testing.md"))
    }

    /** Every row of the settings screen is in the Settings page by its exact name. */
    @Test fun everySettingIsExplained() {
        val rows = Regex("""(?:switch|list|action)\((?:"\w+", )?"([^"$]+)"""")
        val names = File("src/main/java").walkTopDown().first { it.name == "SettingsFragment.kt" }.readText().let { code -> rows.findAll(code).map { it.groupValues[1] }.toList() }
        assertTrue("Found only ${names.size} settings, so this test has to be updated", names.size > 20)
        val page = project.resolve("docs/Settings.md").readText()
        assertEquals("Explain these in docs/Settings.md", emptyList<String>(), names.filter { "**$it**" !in page })
    }

    /** Every widget is in the table of the Widgets page by the name Android shows. */
    @Test fun everyWidgetIsExplained() {
        val names = Regex("""<string name="widget_(?!desc)\w+">([^<]+)<""").findAll(File("src/main/res/values/strings.xml").readText()).map { it.groupValues[1] }.toList()
        val page = project.resolve("docs/Home-screen-widgets.md").readText()
        assertEquals("Add these to docs/Home-screen-widgets.md", emptyList<String>(), names.filter { "| $it |" !in page })
    }

    /** Every page can be found from the wiki's first page and its sidebar. */
    @Test fun everyPageIsListed() {
        val pages = project.resolve("docs").listFiles().orEmpty().map { it.nameWithoutExtension } - "Home"
        val home = project.resolve("docs/Home.md").readText()
        val sidebar = project.resolve("site/build.py").readText()
        assertEquals("Add these to docs/Home.md", emptyList<String>(), pages.filter { "($it.md)" !in home })
        assertEquals("Add these to WIKI in site/build.py", emptyList<String>(), pages.filter { "(\"$it\"," !in sidebar })
    }

    /** A heading as it's written in a link: "## Add a tile" becomes "add-a-tile". */
    private fun slug(heading: String) = heading.trimStart('#').trim().lowercase().replace(Regex("[^\\w\\s-]"), "").replace(' ', '-')
}
