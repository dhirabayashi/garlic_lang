package garlic.compiler.syntax

import garlic.compiler.cases.CaseReader
import garlic.compiler.cases.SpecCase
import kotlin.test.Test
import kotlin.test.assertEquals

/** 仕様書のすべての事例を字句に分ける。 */
class LexerCasesTest {
    /** 誤りのある行が、すべて字句解析で見つかる事例 */
    private val rejectedByLexer = setOf(
        "bom-in-string", "unicode-space", "unterminated-block-comment", "quotes-in-block-comment",
        "quoted-forbidden-characters", "dollar-in-name", "reserved-try", "bad-underscores", "leading-zeros",
        "letter-after-literal", "char-literals", "line-terminator-in-an-escaped-string",
    ).map { "01-lexical-structure/$it" }.toSet() + "04-conversions/no-other-wrapping-operators"

    /** 誤りのある行のうち、一部だけが字句解析で見つかる事例と、その行(ソースの中で数える) */
    private val partlyRejectedByLexer = mapOf(
        "underscore-only" to setOf(3),
        "no-single-ampersand" to setOf(4, 5),
        "float-literals" to setOf(7, 8),
        "invalid-templates" to setOf(2),
    ).mapKeys { "01-lexical-structure/${it.key}" }

    private fun lex(case: SpecCase): LexedSource =
        Lexer.lex(SourceText(case.garlic.path, case.garlic.text)).also(::checkLossless)

    private fun linesOf(source: SourceText, diagnostic: Diagnostic) =
        source.lineAt(diagnostic.start)..source.lineAt(diagnostic.end - 1)

    @Test
    fun `字句の誤りは、誤りの印のある行だけで報告する`() {
        for (case in CaseReader.readAll()) {
            val lexed = lex(case)
            for (diagnostic in lexed.diagnostics) {
                val lines = linesOf(lexed.source, diagnostic)
                // 2 行にまたがる文字列は、1 行目の開始位置でも報告する。印は 2 行目にある
                if (case.name == "line-terminator-in-an-escaped-string" && lines == 2..2) continue
                assertEquals(true, lines.any { it in case.garlic.expected.errors }, "${case.id}: $lines: ${diagnostic.message}")
            }
        }
    }

    @Test
    fun `字句の誤りのある行を、すべて見つける`() {
        val cases = CaseReader.readAll().associateBy { it.id }
        val expected = rejectedByLexer.associateWith { cases.getValue(it).garlic.expected.errors } + partlyRejectedByLexer
        assertEquals(expected.keys, cases.filterValues { lex(it).diagnostics.isNotEmpty() }.keys)
        for ((id, errors) in expected) {
            val lexed = lex(cases.getValue(id))
            val reported = lexed.diagnostics.flatMap { linesOf(lexed.source, it) }.toSet()
            assertEquals(errors, reported intersect cases.getValue(id).garlic.expected.errors, id)
        }
    }
}
