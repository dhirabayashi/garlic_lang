package garlic.compiler.cases

import kotlin.io.path.name
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals

/** 仕様書のすべての事例を読み込めること、取りこぼしがないことを確かめる。 */
class AllCasesTest {
    @Test
    fun `すべての章の事例を読み込める`() {
        val chapters = CaseReader.caseFiles().map { it.name.take(2) }
        assertEquals((1..10).map { "%02d".format(it) }, chapters)

        val ids = CaseReader.readAll().map { it.id }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `事例と印の数が、ファイルを単純に数えた結果と一致する`() {
        for (path in CaseReader.caseFiles()) {
            val lines = path.readLines()
            val cases = CaseReader.read(path.name, path.readText())
            val sources = cases.flatMap { it.javaBefore + it.garlic + it.javaAfter }
            val marks = sources.map { it.expected }

            fun count(what: String, actual: Int, matches: (String) -> Boolean) =
                assertEquals(lines.count(matches), actual, "${path.name}: $what")

            count("Garlic のブロック", cases.size) { it == "```kotlin" }
            count("Java のブロック", sources.size - cases.size) { it == "```java" }
            count("error", marks.sumOf { it.errors.size }) { Regex("//\\s*error\\b").containsMatchIn(it) }
            count("prints", marks.sumOf { it.prints.size }) { Regex("//\\s*prints\\b").containsMatchIn(it) }
            // 09 章の前書きは、文章の中で `// panics` に触れている
            count("panics", marks.count { it.panics != null }) {
                Regex("//\\s*panics\\b").containsMatchIn(it) && "`// panics`" !in it
            }
            count("fails", marks.sumOf { it.fails.size }) { it.startsWith("test ") && it.endsWith("// fails") }
        }
    }

    @Test
    fun `ソースの行は、事例集の同じ行と対応する`() {
        for (path in CaseReader.caseFiles()) {
            val lines = path.readLines()
            for (case in CaseReader.read(path.name, path.readText())) {
                for (source in case.javaBefore + case.garlic + case.javaAfter) {
                    for (line in source.expected.errors + source.expected.prints.keys + source.expected.fails) {
                        val inMarkdown = lines[source.mdLine + line - 2]
                        assertEquals(true, Regex("// (error|prints|fails)").containsMatchIn(inMarkdown), "${case.id}:$line")
                    }
                }
            }
        }
    }
}
