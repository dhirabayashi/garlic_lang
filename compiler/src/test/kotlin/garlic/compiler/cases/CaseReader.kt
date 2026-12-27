package garlic.compiler.cases

import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText

/** 事例集(docs/spec/cases/)を読み込む。書式に合わないものは、読み飛ばさずに例外にする。 */
object CaseReader {
    private const val BOM_NOTE = "// (the file starts with U+FEFF)"
    private const val CRLF_NOTE = "// (the lines of this file end with CR LF)"

    private val codePointNotation = Regex("""<U\+([0-9A-F]{4,6})>""")
    private val errorMark = Regex("""// error\b""")
    private val printsMark = Regex("""// prints: (.*)$""")
    private val panicsMark = Regex("""// panics\b""")
    private val failsMark = Regex("""// fails$""")

    /** 大文字や空白の違いで、印として読まれないおそれのある書き方 */
    private val looseMark = Regex("""//\s*(error|prints|panics)\b""", RegexOption.IGNORE_CASE)
    private val exactMark = Regex("""// (error\b|prints: |panics\b)""")

    /** `// prints:` を書けるブロック(main かテストを含むもの) */
    private val executable = Regex("""\bfun main\b|\bvoid main\(|^test """", RegexOption.MULTILINE)

    /** Gradle から渡された場所の、すべての章の事例 */
    fun readAll(): List<SpecCase> = caseFiles().flatMap { read(it.name, it.readText()) }

    /** 章ごとのファイル(README.md を除く) */
    fun caseFiles(): List<Path> {
        val dir = checkNotNull(System.getProperty("garlic.cases.dir")) {
            "garlic.cases.dir が設定されていない。テストは Gradle から実行する"
        }
        return Path.of(dir).listDirectoryEntries("[0-9]*.md").sortedBy { it.name }
    }

    fun read(file: String, markdown: String): List<SpecCase> {
        val cases = mutableListOf<SpecCase>()
        var heading: Heading? = null
        var fence: Fence? = null

        fun finishCase() {
            heading?.let { cases += it.toCase(file) }
            heading = null
        }

        markdown.lines().forEachIndexed { index, line ->
            val number = index + 1
            val open = fence
            when {
                open != null && line == "```" -> {
                    val current = heading ?: malformed(file, open.line, "事例の外にコードブロックがある")
                    current.blocks += open
                    fence = null
                }
                open != null -> open.lines += line
                line.startsWith("```") -> fence = Fence(line.removePrefix("```"), number)
                line.startsWith("### ") -> {
                    finishCase()
                    heading = Heading(line.removePrefix("### ").trim(), number)
                }
                line.startsWith("## ") -> finishCase()
            }
        }
        fence?.let { malformed(file, it.line, "コードブロックが閉じていない") }
        finishCase()
        return cases
    }

    private class Heading(val name: String, val line: Int) {
        val blocks = mutableListOf<Fence>()

        fun toCase(file: String): SpecCase {
            val at = blocks.indexOfFirst { it.kind == "kotlin" }
            if (blocks.count { it.kind == "kotlin" } != 1) {
                malformed(file, line, "$name: Garlic のブロックがちょうど 1 つ必要")
            }
            return SpecCase(
                file = file,
                line = line,
                name = name,
                javaBefore = blocks.take(at).map { it.toJava(file, readMarks = false) },
                garlic = blocks[at].toSource(file, "case.grlc", readMarks = true),
                javaAfter = blocks.drop(at + 1).map { it.toJava(file, readMarks = true) },
            )
        }
    }

    private class Fence(val kind: String, val line: Int) {
        val lines = mutableListOf<String>()

        fun toJava(file: String, readMarks: Boolean): CaseSource {
            if (kind != "java") malformed(file, line, "ブロックの種類が kotlin でも java でもない: $kind")
            val first = lines.firstOrNull().orEmpty()
            if (!first.startsWith("// file: ")) malformed(file, line, "Java のブロックは // file: で始める")
            return toSource(file, first.removePrefix("// file: ").trim(), readMarks)
        }

        fun toSource(file: String, path: String, readMarks: Boolean): CaseSource {
            lines.forEachIndexed { index, text ->
                if (text.startsWith("// (the ") && text != BOM_NOTE && text != CRLF_NOTE) {
                    malformed(file, line + 1 + index, "知らない注記: $text")
                }
            }
            val newline = if (CRLF_NOTE in lines) "\r\n" else "\n"
            val start = if (BOM_NOTE in lines) "\uFEFF" else ""
            val expanded = lines.mapIndexed { index, text -> expandCodePoints(file, line + 1 + index, text) }
            return CaseSource(
                path = path,
                text = start + expanded.joinToString("") { it + newline },
                mdLine = line + 1,
                expected = if (readMarks) readExpectations(file) else Expectations(),
            )
        }

        private fun readExpectations(file: String): Expectations {
            fun linesWith(mark: Regex) = lines.indices.filter { mark.containsMatchIn(lines[it]) }.map { it + 1 }

            lines.forEachIndexed { index, text ->
                if (looseMark.containsMatchIn(text) && !exactMark.containsMatchIn(text)) {
                    malformed(file, line + 1 + index, "印の書き方が違う: ${text.trim()}")
                }
            }
            val errors = linesWith(errorMark)
            val panics = linesWith(panicsMark)
            val prints = buildMap {
                lines.forEachIndexed { index, text ->
                    printsMark.find(text)?.let { match ->
                        // 展開した文字を区切りと取り違えないよう、分けてから展開する
                        put(index + 1, match.groupValues[1].split(" | ").map {
                            expandCodePoints(file, line + 1 + index, it).replace("<TAB>", "\t")
                        })
                    }
                }
            }
            if (panics.size > 1) malformed(file, line + panics[1], "// panics が 2 つ以上ある")
            if (errors.isNotEmpty() && (prints.isNotEmpty() || panics.isNotEmpty())) {
                malformed(file, line, "// error のあるブロックに // prints: や // panics がある")
            }
            if (prints.isNotEmpty() && !executable.containsMatchIn(lines.joinToString("\n"))) {
                malformed(file, line, "// prints: があるのに、main もテストもない")
            }
            return Expectations(errors.toSet(), prints, panics.firstOrNull(), linesWith(failsMark).toSet())
        }
    }

    private fun expandCodePoints(file: String, line: Int, text: String): String {
        val expanded = codePointNotation.replace(text) { Character.toString(it.groupValues[1].toInt(16)) }
        if ("<U+" in expanded) malformed(file, line, "<U+XXXX> の書き方が違う: ${text.trim()}")
        return expanded
    }

    private fun malformed(file: String, line: Int, message: String): Nothing =
        throw IllegalArgumentException("$file:$line: $message")
}
