package io.github.jamieharwood.moonphase

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HostPageTest {
    private fun asset(name: String): String {
        val candidates = listOf(
            File("src/main/assets/orbitly/$name"),
            File("app/src/main/assets/orbitly/$name"),
        )
        return candidates.first { it.isFile }.readText()
    }

    @Test fun hostPageDoesNotClipEveryCard() {
        val html = asset("host.html")
        val style = html.substringAfter("<style>").substringBefore("</style>")
        assertFalse(style.contains("overflow: auto"))
        assertTrue(style.contains("html, body"))
        assertTrue(html.contains("host.js"))
    }

    @Test fun hostScriptParses() {
        val js = asset("host.js")
        assertTrue(js.contains("function boot"))
        assertFalse(js.contains("overflow: auto"))
        // A syntax error here stops every hosted card.
        val proc = ProcessBuilder("node", "--check", assetFile("host.js").absolutePath).start()
        val code = proc.waitFor()
        assertTrue(proc.errorStream.readBytes().decodeToString(), code == 0)
    }

    private fun assetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/orbitly/$name"),
            File("app/src/main/assets/orbitly/$name"),
        )
        return candidates.first { it.isFile }
    }
}
