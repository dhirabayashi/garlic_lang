package garlic.compiler

import garlic.compiler.syntax.SourceText
import garlic.compiler.syntax.Warning
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WarningTest {
    private fun compile(text: String) = Compiler.compile(SourceText("a.grlc", text))

    /** エラーがなく、警告が [expected](種類と範囲)と一致すること */
    private fun assertWarnings(text: String, vararg expected: Pair<Warning, String>) {
        val result = compile(text)
        assertEquals(emptyList(), result.errors, text)
        assertEquals(expected.toList(), result.warnings.map { it.warning to text.substring(it.start, it.end) }, text)
    }

    private fun assertUnreachable(body: String, vararg ranges: String) =
        assertWarnings("fun c(): Boolean = true\nfun main() {\n$body\n}", *ranges.map { Warning.UNREACHABLE_CODE to it }.toTypedArray())

    private fun assertShadowing(body: String, vararg names: String) =
        assertWarnings("fun main() {\n$body\n}", *names.map { Warning.NAME_SHADOWING to it }.toTypedArray())

    @Test
    fun `6_1_2 届かない文は、続く範囲ごとに 1 回だけ警告する`() {
        assertUnreachable("return\nprintln(1)\nif c() { println(2) }\nprintln(3)", "println(1)\nif c() { println(2) }\nprintln(3)")
        assertUnreachable("while true { }\nprintln(1)", "println(1)")
        assertUnreachable("while c() { break; println(1) }\nprintln(2)", "println(1)")
        assertUnreachable("for i in 0 .. 3 { continue; println(i) }\nprintln(2)", "println(i)")
        assertUnreachable("if c() { return; println(1) } else { return; println(2) }\nprintln(3)", "println(1)", "println(2)", "println(3)")
        assertUnreachable("when { c() -> return\n else -> return }\nprintln(3)", "println(3)")
        assertUnreachable("if (return) { println(1) }", "println(1)")
        assertUnreachable("when { return -> println(1)\n else -> { } }", "println(1)")
        assertUnreachable("while (return) { println(1) }", "println(1)")
        assertUnreachable("while (true) { }\nprintln(1)", "println(1)")
        assertUnreachable("do { } while true\nprintln(1)", "println(1)")
        assertUnreachable("val b = c()\nwhen b { true -> return\n false -> return }\nprintln(1)", "println(1)")
        assertUnreachable("outer@ while true { while true { continue@outer }\n println(1) }\nprintln(2)", "println(1)", "println(2)")
        assertUnreachable("outer@ while true { while true { break@outer }\n println(1) }\nprintln(2)", "println(1)")
    }

    @Test
    fun `届かない範囲の中でも、ほかの警告は出す`() {
        val inner = "if x > 0 { return; val x = 2; println(x) }"
        assertWarnings("fun main() {\nval x = 1\nreturn\n$inner\n}", Warning.UNREACHABLE_CODE to inner, Warning.NAME_SHADOWING to "x")
    }

    @Test
    fun `6_1_2 値を使うブロックの中の届かない文`() {
        assertUnreachable("val x = if c() { return; println(1); 2 } else { 3 }\nprintln(x)", "println(1); 2")
        assertUnreachable("val x = if c() { return; 2 } else { 3 }\nprintln(x)", "2")
        assertUnreachable("val x = when { c() -> { return; 2 }\n else -> 3 }\nprintln(x)", "2")
        assertUnreachable("val xs = Array<Int>(1)\nxs[if c() { return; 0 } else { 0 }] += if c() { return; 1 } else { 2 }", "0", "1")
        assertWarnings("fun main() { println(f()) }\nfun f(): Int { return if 1 < 2 { return 1; 2 } else { 3 } }", Warning.UNREACHABLE_CODE to "2")
    }

    @Test
    fun `6_1_2 do-while の届かない条件`() {
        assertUnreachable("do { return } while c()", "c()")
        assertUnreachable("do { break } while c()\nprintln(1)", "c()")
        assertUnreachable("do { if c() { continue }\n return\n println(1) } while c()\nprintln(2)", "println(1)")
        assertUnreachable("do { return } while (if c() { true } else { false })", "(if c() { true } else { false })")
        assertUnreachable("do { break } while (when { c() -> true\n else -> false })\nreturn\nprintln(1)", "(when { c() -> true\n else -> false })", "println(1)")
        // 本体の終わりの範囲は、条件の中まで続かない
        assertUnreachable("do { if c() { continue }\n return\n println(1) } while (if c() { return; true } else { false })", "println(1)", "true")
    }

    @Test
    fun `6_1_2 届く文`() {
        assertUnreachable("while true { if c() { break } }\nprintln(1)")
        assertUnreachable("while 1 < 2 { }\nprintln(1)") // 定数として扱わない
        assertUnreachable("if c() { return }\nprintln(1)")
        assertUnreachable("for i in 0 .. 3 { return }\nprintln(1)")
        assertUnreachable("val b = c() && (return)\nprintln(b)")
        assertUnreachable("do { if c() { continue }\n return } while c()\nprintln(1)")
        assertUnreachable("println(1)\nreturn")
    }

    @Test
    fun `6_2_2 外側の変数や引数を隠す宣言`() {
        assertShadowing("val x = 1\nif x > 0 { val x = 2; println(x) }\nprintln(x)", "x")
        assertShadowing("val x = 1\nfor x in 0 .. 3 { println(x) }\nprintln(x)", "x")
        assertShadowing("val x = 1\nfor i in 0 .. 3 { val i = x; println(i) }", "i")
        assertShadowing("val x = 1\nif val x = x + 1; x > 0 { println(x) }", "x")
        assertShadowing("if val x = 1; x > 1 { println(x) } else if val x = 2; x > 1 { println(x) }", "x")
        assertShadowing("val x = 1\nwhen val x = x + 1 { 1 -> println(x)\n else -> { } }", "x")
        assertShadowing("var x = 1\ndo { val x = 2 } while x > 3", "x")
        assertShadowing("val x = 1\nval y = if x > 0 { val x = 2; x } else { 3 }\nprintln(y)", "x")
        assertWarnings("fun main() { println(inc(1)) }\nfun inc(x: Int): Int {\nval x = x + 1\nreturn x\n}", Warning.NAME_SHADOWING to "x")
        assertTrue("hides a parameter" in compile("fun f(x: Int) { val x = 1 }").warnings.single().message)
        assertTrue("hides an outer variable" in compile("fun f() { val x = 1; if x > 0 { val x = 1 } }").warnings.single().message)
    }

    @Test
    fun `6_2_2 隠していない宣言`() {
        assertShadowing("if 1 > 0 { val x = 1; println(x) } else { val x = 2; println(x) }\nval x = 3\nprintln(x)")
        assertShadowing("for i in 0 .. 1 { }\nfor i in 0 .. 1 { }")
        assertShadowing("val x = if 1 > 0 { val x = 1; x } else { 2 }\nprintln(x)") // 外側の x の有効範囲は、宣言の後から
        assertWarnings("fun x() { }\nfun main() { val x = 1; println(x) }") // ローカル変数でも引数でもない
        assertWarnings("fun f(x: Int) { }\nfun main() { val x = 1; f(x) }")
    }

    @Test
    fun `10_1_1 使える main 関数がないファイル`() {
        for (text in listOf("fun main(): Int = 1", "fun main() = 1", "fun main(x: Int) { }")) {
            assertWarnings(text, Warning.NO_MAIN_FUNCTION to "main")
            assertEquals(null, compile(text).mainClass)
            assertEquals(1, compile(text).classes.size)
        }
        assertTrue("not Int" in compile("fun main() = 1").warnings.single().message)
        assertTrue("its return type" !in compile("fun main(x: Int) { }").warnings.single().message)
        val both = compile("fun main(x: Int): Int = x").warnings.single().message
        assertTrue("its parameters" in both && "its return type" in both, both)
        assertWarnings("fun main(): Int = 1\nfun main(x: Int) { }", Warning.NO_MAIN_FUNCTION to "main", Warning.NO_MAIN_FUNCTION to "main")
        assertWarnings("fun main(x: Int) { }\nfun main() { main(1) }")
        assertWarnings("fun f() { }")
    }

    @Test
    fun `誤りのある関数の警告は出さず、ほかの関数の警告は出す`() {
        val result = compile("fun f(x: Int) { val x = 1; nope }\nfun main() { return; println(1) }")
        assertEquals(1, result.errors.size)
        assertEquals(listOf(Warning.UNREACHABLE_CODE), result.warnings.map { it.warning })
        assertEquals(emptyMap(), result.classes)
        for (text in listOf(
            "fun main() { nope }", "fun main(): Int = nope", "infix fun main(): Int = 1", // 見出しの誤りも含む
            "infix fun f() { return; println(1) }", "fun f(x: Int, x: Int) { val x = 1 }", "fun f() { }\nfun f() { return; println(1) }",
            "fun f(x: Int) = if x > 0 { f(1); val x = 2; x } else { 0 }", // 循環
        )) assertEquals(emptyList(), compile(text).warnings, text)
        for (text in listOf("fun main() { nope }", "infix fun main(): Int = 1", "fun f(x: Int) = if x > 0 { f(1) } else { 0 }")) assertEquals(1, compile(text).errors.size, text)
    }

    @Test
    fun `推論のために検査をやり直しても、警告は重ならない`() {
        assertWarnings(
            "fun main() { println(f(1)) }\nfun f(x: Int) = if x > 0 { val x = 2; x + g() } else { 0 }\nfun g() = 1",
            Warning.NAME_SHADOWING to "x",
        )
    }

    @Test
    fun `警告の名前は、すべて文書にある`() {
        val documented = Regex("^\\| `([A-Z_]+)` \\|", RegexOption.MULTILINE)
            .findAll(Path.of(System.getProperty("garlic.warnings.file")).readText()).map { it.groupValues[1] }.toList()
        assertEquals(Warning.entries.map { it.name }, documented)
    }
}
