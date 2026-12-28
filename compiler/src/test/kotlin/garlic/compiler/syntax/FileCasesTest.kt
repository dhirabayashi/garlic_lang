package garlic.compiler.syntax

import garlic.compiler.cases.CaseReader
import garlic.compiler.cases.SpecCase
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 仕様書のすべての事例を、ファイル全体として読む。 */
class FileCasesTest {
    private val cases = CaseReader.readAll()

    private fun parse(text: String) = Parser.parseFile(SourceText("case.grlc", text)).also {
        checkLossless(it)
        SyntaxRenderer(it).render(SourceFile(it.root))
    }

    private fun linesOf(tree: SyntaxTree, error: Diagnostic) =
        tree.source.lineAt(error.start)..tree.source.lineAt(maxOf(error.start, error.end - 1))

    private fun describe(case: SpecCase, tree: SyntaxTree) = tree.diagnostics.map { "${case.id}:${linesOf(tree, it)}: ${it.message}" }

    @Test
    fun `正しい事例を、エラーなしで読む`() {
        val accepted = cases.filter { it.garlic.expected.errors.isEmpty() }
        assertTrue(accepted.size > 500)
        assertEquals(emptyList(), accepted.flatMap { describe(it, parse(it.garlic.text)) })
    }

    @Test
    fun `誤りの事例では、印のない行にエラーを出さない`() {
        val unexpected = cases.filter { it.garlic.expected.errors.isNotEmpty() }.flatMap { case ->
            val tree = parse(case.garlic.text)
            tree.diagnostics.filter { error ->
                val lines = linesOf(tree, error)
                // 1 行目の開始位置でも報告する。LexerCasesTest と同じ
                lines.none { it in case.garlic.expected.errors } && !(case.name == "line-terminator-in-an-escaped-string" && lines == 2..2)
            }.map { "${case.id}:${linesOf(tree, it)}: ${it.message}" }
        }
        assertEquals(emptyList(), unexpected)
    }

    @Test
    fun `第 2 章の構文の誤りを、すべて印の付いた行で見つける`() {
        val rejected = cases.filter { it.id.startsWith("02-syntax/") && it.garlic.expected.errors.isNotEmpty() }
        val missed = rejected.flatMap { case ->
            val tree = parse(case.garlic.text)
            val found = tree.diagnostics.flatMap { linesOf(tree, it) }.toSet()
            (case.garlic.expected.errors - found).map { "${case.name}:$it" }
        }
        // 構文は正しく、意味の規則で誤りになるもの
        val semantic = setOf(
            "accessor-on-same-line-as-initializer:1", "function-type-needs-return-type:1", "no-block-statement:3",
            "prefix-minus-and-a-member-call:3", "postfix-on-next-line:5", "comparisons-parsed-as-type-arguments:8",
        )
        assertEquals(semantic, missed.toSet())
    }

    @Test
    fun `ほかの章の事例の構文の誤りを見つける`() {
        val errors = mapOf(
            "03-types/function-type-return-type-required" to 1, "03-types/types-that-must-be-written" to 1,
            "04-conversions/no-other-wrapping-operators" to 2, "05-expressions/increment-errors" to 8,
            "06-statements/no-destructuring-assignment" to 6, "07-declarations/statement-at-the-top-level" to 2,
            "07-declarations/invalid-parameters-and-bodies" to 2,
        )
        val byId = cases.associateBy { it.id }
        for ((id, line) in errors) {
            val case = byId.getValue(id)
            assertTrue(line in case.garlic.expected.errors, id)
            val tree = parse(case.garlic.text)
            assertTrue(tree.diagnostics.any { line in linesOf(tree, it) }, "$id:$line")
        }
    }

    @Test
    fun `壊れた事例でも、止まらずにソースを復元できる木を作る`() {
        for (case in cases) for (cut in 1..4) parse(case.garlic.text.substring(0, case.garlic.text.length * cut / 5))
    }

    @Test
    fun `でたらめな字句の並びでも、止まらずにソースを復元できる木を作る`() {
        val pieces = TokenKind.entries.mapNotNull { it.text } + DeclarationLookahead.MODIFIERS + DeclarationLookahead.UNSUPPORTED_MODIFIERS.keys +
            List(3) { listOf("a", "b", "{", "}", "(", ")", "\n", "\n", ";", "fun", "class", "val", "@", ":", "<", ">", ",", "=", "constructor", "init", "get", "set", "by", "where", "vararg", "test \"t\"", "typealias", "file:", "enum class A {") }.flatten()
        val random = Random(3)
        repeat(60_000) {
            val text = List(random.nextInt(1, 25)) { pieces.random(random) }.joinToString(" ")
            try {
                parse(text)
            } catch (e: Throwable) {
                throw AssertionError(text, e)
            }
        }
    }
}
