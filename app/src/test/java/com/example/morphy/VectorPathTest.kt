package com.example.morphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Android only parses path data when a drawable is first shown, so a typo there builds fine and then crashes. */
class VectorPathTest {
    private val argumentCounts = mapOf(
        'M' to 2, 'L' to 2, 'H' to 1, 'V' to 1, 'C' to 6, 'S' to 4, 'Q' to 4, 'T' to 2, 'A' to 7, 'Z' to 0
    )

    @Test
    fun everyDrawable_hasReadablePathData() {
        val number = Regex("""[-+]?(\d+\.?\d*|\.\d+)([eE][-+]?\d+)?""")
        var checked = 0
        File("src/main/res/drawable").listFiles().orEmpty().filter { it.extension == "xml" }.forEach { file ->
            Regex("pathData=\"([^\"]*)\"").findAll(file.readText()).forEach { match ->
                val path = match.groupValues[1]
                checked++
                Regex("([a-zA-Z])([^a-zA-Z]*)").findAll(path).forEach { command ->
                    val (letter, arguments) = command.destructured
                    val expected = argumentCounts[letter[0].uppercaseChar()]
                    assertTrue("${file.name}: unknown command $letter in $path", expected != null)
                    val count = number.findAll(arguments).count()
                    if (expected == 0) assertEquals("${file.name}: $path", 0, count)
                    else assertTrue("${file.name}: $letter$arguments", count > 0 && count % expected!! == 0)
                }
            }
        }
        assertTrue("No drawables found", checked > 0)
    }
}
