package garlic.compiler

import garlic.compiler.cases.CaseReader
import garlic.compiler.cli.MemoryClassLoader
import garlic.compiler.codegen.FileClass
import garlic.compiler.syntax.Parser
import garlic.compiler.syntax.SourceText
import garlic.compiler.syntax.Warning
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.lang.classfile.Attributes
import java.lang.classfile.ClassFile
import java.lang.classfile.attribute.CodeAttribute
import java.lang.classfile.instruction.InvokeDynamicInstruction
import java.lang.classfile.instruction.InvokeInstruction
import java.lang.classfile.instruction.NewObjectInstruction
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ソースからクラスファイルを作り、読み込んで実行する。 */
class CompilerTest {
    private fun compile(text: String, path: String = "hello.grlc") = Compiler.compile(SourceText(path, text))

    private fun load(result: Compiler.Result): Class<*> {
        assertEquals(emptyList(), result.errors)
        for (bytes in result.classes.values) assertEquals(emptyList(), ClassFile.of().verify(bytes))
        return MemoryClassLoader(result.classes).loadClass(result.mainClass)
    }

    /** 入口のメソッドを呼び、出力を返す */
    private fun run(result: Compiler.Result): String {
        val (output, panic) = execute(result)
        if (panic != null) throw panic
        return output
    }

    /** 入口のメソッドを呼び、出力と、panic したときの例外を返す */
    private fun execute(result: Compiler.Result): Pair<String, Throwable?> {
        val main = load(result).getMethod("main", Array<String>::class.java)
        val saved = System.out
        val output = ByteArrayOutputStream()
        System.setOut(PrintStream(output, true, Charsets.UTF_8))
        var panic: Throwable? = null
        try {
            main.invoke(null, arrayOf<String>())
        } catch (e: InvocationTargetException) {
            panic = e.targetException
        } finally {
            System.setOut(saved)
        }
        return output.toString(Charsets.UTF_8).replace(System.lineSeparator(), "\n") to panic
    }

    /** 例外が出た Garlic のソースの行 */
    private fun lineOf(panic: Throwable): Int = panic.stackTrace.first { it.fileName?.endsWith(".grlc") == true }.lineNumber

    /** [line] 行目(本体の 1 行目が 1)で ArithmeticException が出て、それまでの出力が [output] であること */
    private fun assertPanics(body: String, line: Int, output: String = "") {
        val (actual, panic) = execute(compile("fun main() {\n$body\n}"))
        assertIs<ArithmeticException>(panic, body)
        assertEquals(output to line + 1, actual to lineOf(panic), body)
    }

    private fun assertPrints(expected: String, body: String) = assertEquals(expected, run(compile("fun main() {\n$body\n}")), body)

    /** 本体のエラーがちょうど 1 つで、[at] の範囲にあり、[message] を含むこと */
    private fun assertError(body: String, at: String, message: String) = assertFileError("fun main() {\n$body\n}", at, message)

    private fun assertFilePrints(expected: String, text: String) = assertEquals(expected, run(compile(text)), text)

    private fun assertFileError(text: String, at: String, message: String) {
        val result = compile(text)
        val error = result.errors.singleOrNull() ?: throw AssertionError("$text: エラーは 1 つのはず: ${result.errors}")
        assertEquals(at, text.substring(error.start, error.end), "$text: ${error.message}")
        assertTrue(message in error.message, "$text: ${error.message}")
        assertEquals(emptyMap(), result.classes)
    }

    @Test
    fun `文字列と整数を出力する`() {
        assertPrints("Hello\n", "println(\"Hello\")")
        assertPrints("", "")
        assertPrints("a\n1\nb\n", "println(\"a\"); println(1)\n`println`(\"b\")")
        assertPrints("\n", "println(\"\")")
        assertPrints("tab\t\"\$x\" 日本 😀\n", "println(\"tab\\t\\\"\\\$x\\\" 日本 \\u{1F600}\")")
        assertPrints("a\\n\nb\n", "println(\"\"\"a\\n\nb\"\"\")")
        assertPrints("0\n9223372036854775807\n255\n5\n1000000\n", "println(0)\nprintln(9_223_372_036_854_775_807)\nprintln(0xFF)\nprintln(0b101)\nprintln(1_000_000)")
    }

    @Test
    fun `改行の種類によらず同じに動く`() {
        for (newline in listOf("\n", "\r\n", "\r")) {
            assertEquals("1\na\nb\n", run(compile("fun main() {\nprintln(1)\nprintln(\"\"\"a\nb\"\"\")\n}\n".replace("\n", newline))))
        }
    }

    @Test
    fun `65535 行を超える行番号は記録しない`() {
        val result = compile("\n".repeat(65_533) + "fun main() {\nprintln(1)\nprintln(2)\n}")
        assertEquals("1\n2\n", run(result))
        assertEquals(listOf(65_535), linesOf(result))
    }

    @Test
    fun `クラスファイルの定数の上限を超える文字列を出力する`() {
        for (unit in listOf("a", "あ", "\u0000", "😀")) {
            for (count in listOf(21_845, 21_846, 65_536)) {
                val text = unit.repeat(count)
                assertEquals(text + "\n", run(compile("fun main() { println(\"$text\") }")), "$unit $count")
            }
        }
    }

    @Test
    fun `整数の範囲`() {
        assertError("println(9223372036854775808)", "9223372036854775808", "does not fit in Int")
        assertError("println(0xFFFF_FFFF_FFFF_FFFF)", "0xFFFF_FFFF_FFFF_FFFF", "does not fit in Int")
    }

    @Test
    fun `6_3_1 値を使わない式`() {
        for (expression in listOf("\"done\"", "1", "x", "a + b", "a.b", "a[0]", "f() == 1", "(1)", "x!!", "!x", "String::length", "x is Int", "{ a -> a }")) {
            assertError(expression, expression, "not used")
        }
        assertError("{ println(1) }", "{ println(1) }", "run { ... }")
        assertError("println(1)\n  + 2", "+ 2", "put '+' at the end")
        assertError("println(1)\n  - 2", "- 2", "put '-' at the end")
        assertError("println(1)\n+ 2 * 3", "+ 2 * 3", "put '+' at the end")
        assertError("println(1)\n- 2 == 3", "- 2 == 3", "put '-' at the end")
        for (body in listOf("-1", "println(1); -1")) { // 続ける前の行がない
            assertEquals("The value of this expression is not used", compile("fun main() {\n$body\n}").errors.single().message)
        }
    }

    @Test
    fun `まだ対応していないもの`() {
        for (statement in listOf(
            "a ?: return", "val (a, b) = c", "@A val x = 1", "Unit", "a to b", "a.f()", "(main)()", "foo(1)", "print(1)", "run { println(1) }",
            "println()", "println(1, 2)", "println(x = 1)", "println(*a)", "println<Int>(1)", "println { }", "fun f() { }",
        )) assertError(statement, statement, "not yet supported")
        for ((statement, target) in listOf(
            "a.b += 1" to "a.b", "for c in \"ab\" { println(c) }" to "\"ab\"", "for x in return { }" to "return", "for i in \"a\" .. \"b\" { }" to "\"a\" .. \"b\"",
            "for (a, b) in Array<Int>(1) { println(a) }" to "(a, b)", "for i: Int32 in 0 .. 1 { println(i) }" to "Int32", "val r = 0 ..< 3" to "0 ..< 3",
            "val b = 1 in Array<Int>(1)" to "Array<Int>(1)", "val b = 1 in (\"a\")" to "(\"a\")", "println(\"abc\"[0])" to "\"abc\"[0]", "println(\"abc\".size)" to "\"abc\".size",
            "Array<Int>(1)[0] &+= 1" to "Array<Int>(1)[0] &+= 1", "val xs: Array<Int32>" to "Array<Int32>", "val xs: Array<Array<Int>>" to "Array<Array<Int>>",
            "val xs = Array<Int?>(3)" to "Int?", "val xs = Array<Int>(3) { it }" to "Array<Int>(3) { it }", "val xs: Array<Int> = Array(3)" to "Array(3)",
            "val xs = Array<Int>(3); println(xs.indices)" to "xs.indices", "val xs = Array<Int>(3); println(xs.size.a)" to "xs.size.a", "val xs = Array<Int>(3); println(xs?.size)" to "xs?.size",
        )) assertError(statement, target, "not yet supported")
        for (argument in listOf("1n", "1.0", "'a'", "null", "\"a\" < \"b\"", "true < false", "1 === 2", "1 &+ 2", "1 and 2", "f()", "main()", "println(1)", "if true { 1 } else { \"a\" }", "if true { } else { }")) assertError("println($argument)", argument, "not yet supported")
        for (declaration in listOf("val x = 1", "class A", "test \"a\" { }", "package a", "import a.b", "@file:A")) assertFileError(declaration, declaration, "not yet supported")
        for ((declaration, at) in listOf(
            "fun main(args: Array<String>) { }" to "Array<String>", "fun <T> f() { }" to "f", "fun A.f() { }" to "A", "infix fun A.f(x: Int) { }" to "A",
            "fun f(x: Int = 1) { }" to "x: Int = 1", "fun f(vararg x: Int) { }" to "vararg x: Int", "fun f(@A x: Int) { }" to "@A x: Int",
            "inline fun f() { }" to "inline", "@A fun f() { }" to "@A", "fun f(x: Unit) { }" to "Unit", "fun f(): Nothing { while true { } }" to "Nothing",
            "fun f() = if true { while true { } } else { while true { } }" to "if true { while true { } } else { while true { } }",
        )) assertFileError(declaration, at, "not yet supported")
    }

    @Test
    fun `変数と四則演算`() {
        assertPrints("22\n-3\n", "val a = 7\nvar sum: Int = 0\nsum += a * 3\nsum++\nprintln(sum)\nprintln(-a / 2)")
        assertPrints("-3\n-1\n1\n0\n", "val a = -7\nprintln(a / 2)\nprintln(a % 3)\nprintln(7 % (a + 4))\nprintln((a + 0) % -1)")
        assertPrints("7\n-5\n3\n", "val a = 5\nprintln(1 + a * 2 - (a - 1))\nprintln(-a)\nprintln(a - 1 - 1)")
        assertPrints("a\nb\n", "var s: String = \"a\"\nval t = s\ns = \"b\"\nprintln(t)\nprintln((s))")
        assertPrints("3\n1\n2\n4\n", "var x = 10\nx -= 1\nx /= 3\nprintln(x)\nx %= 2\nprintln(x)\nx *= 2\nprintln(x)\n(x) = 3\n(x)++\nprintln(x)")
        assertPrints("5\n", "val x: (Int)\nx = 5\nprintln(x)")
        assertPrints("5\n", "val `if x` = 5\n(println(`if x`))")
    }

    @Test
    fun `5_7_3 値を使う ++ と --`() {
        assertPrints("1\n2\n3\n3\n2\n2\n1\n", "var x = 1\nprintln(x++)\nprintln(x)\nprintln(++x)\nprintln(x--)\nprintln(x)\nval y = (x)\nprintln(y)\nprintln(--x)")
        assertPrints("1\n", "var x = 1\nx = x++\nprintln(x)")
        assertPrints("13\n3\n", "var x = 1\nval y = x++ + ++x * 4\nprintln(y)\nprintln(x)")
        assertPrints("3\n4\n", "var x = 1\nx += x++ + x--\nprintln(x - 1)\nprintln(x)") // 右辺より先に x を読む
    }

    @Test
    fun `4_5_2 あふれと 0 での除算は、どの書き方でも panic する`() {
        val max = "var x = 9223372036854775807"
        val min = "var x = -9223372036854775808"
        for (use in listOf("println(x + 1)", "x += 1", "x++", "++x", "println(x++)", "println(++x)", "println(x * 2)", "x *= 2", "println(x - -1)", "val y = 1 + x", "println((x + 1) - 1)")) {
            assertPanics("$max\n$use", 2)
        }
        for (use in listOf("println(x - 1)", "x -= 1", "x--", "--x", "println(x--)", "println(--x)", "println(-x)", "println(x / -1)", "x /= -1", "println(x * -1)")) {
            assertPanics("$min\n$use", 2)
        }
        for (use in listOf("println(x / 0)", "println(1 / x)", "println(x % 0)", "println(0 % x)", "x /= 0", "x %= x")) assertPanics("var x = 0\n$use", 2)
        assertPrints("0\n", "$min\nprintln(x % -1)")
        assertPanics("println(1)\n$max\nprintln(2 +\n  x +\n  3)", 3, "1\n") // 1 つ目の + の行
        assertPanics("$max\nprintln(0 +\n  x +\n  3)", 3) // 2 つ目の + の行
    }

    @Test
    fun `4_2 整数リテラル式`() {
        assertPrints("9223372036854775806\n-9223372036854775808\n-3\n-1\n", "println(9223372036854775807 + 1 - 2)\nprintln(-(9223372036854775808))\nprintln(-7 / 2)\nprintln(-7 % 3)")
        assertError("println(9223372036854775807 + 1)", "9223372036854775807 + 1", "does not fit in Int")
        assertError("val x = 1\nprintln(x + 9223372036854775808)", "9223372036854775808", "does not fit in Int")
        assertError("val x = 1\nprintln((9223372036854775807 + 1) - x)", "(9223372036854775807 + 1)", "does not fit in Int")
        assertError("var x = 1\nx += 9223372036854775808", "9223372036854775808", "does not fit in Int")
        assertError("println(1 + 2 / (3 - 3))", "2 / (3 - 3)", "divides by zero")
        assertError("println(1 % 0)", "1 % 0", "divides by zero")
    }

    @Test
    fun `長く続く演算`() {
        assertPrints("10000\n", "val a = 1\nprintln(" + List(10_000) { "a" }.joinToString(" + ") + ")")
        assertPrints("1\n-1\n", "val a = 1\nprintln(" + "- ".repeat(10_000) + "a)\nprintln(" + "- + ".repeat(10_001) + "1)")
        assertPrints("10000\n", "println(" + List(10_000) { "1" }.joinToString(" + ") + ")")
        val result = compile("fun main() {\nval a = 1\nprintln(" + List(100_000) { "a" }.joinToString(" + ") + ")\n}")
        assertTrue("too large" in result.errors.single().message)
    }

    @Test
    fun `型の誤り`() {
        assertError("val x: String = 1", "1", "is Int, but String is expected")
        assertError("var x = 1\nx = \"a\"", "\"a\"", "is String, but Int is expected")
        assertError("println(1 + \"a\")", "1 + \"a\"", "'+' cannot be applied to Int and String")
        assertError("println(\"a\" - 1)", "\"a\" - 1", "'-' cannot be applied to String and Int")
        assertError("println(-\"a\")", "-\"a\"", "'-' cannot be applied to String")
        assertError("var s = \"a\"\ns++", "s++", "'++' cannot be applied to String")
        assertError("var s = \"a\"\ns *= 2", "s *= 2", "'*=' cannot be applied to String and Int")
    }

    @Test
    fun `5_3 文字列テンプレート`() {
        assertPrints("n=5 s=a b=true\n3 -3\n", "val n = 5\nval s = \"a\"\nval b = true\nprintln(\"n=\$n s=\$s b=\$b\")\nprintln(\"\${1 + 2} \${-(n - 2)}\")")
        assertPrints("5\ntrue\na\n9223372036854775807\n\n", "val n = 5\nprintln(\"\$n\")\nprintln(\"\${n == 5}\")\nval s = \"a\"\nprintln(\"\$s\")\nprintln(\"\${9223372036854775807}\")\nprintln(\"\${\"\"}\")")
        assertPrints("a[b5]\n5\$n\n", "val n = 5\nprintln(\"a\${\"[\${\"b\$n\"}]\"}\")\nprintln(\"\$n\\\$n\")")
        assertPrints("a\\n5\n6\"\n", "val n = 5\nprintln(\"\"\"a\\n\$n\n\${n + 1}\"\"\"\")")
        assertPrints("1 2 3 2\n", "var x = 1\nval a = Array<Int>(1)\na[0] = 2\nprintln(\"\$x \${++x} \${x++ + 1} \${a[0]}\")")
        assertPrints("big\n", "val n = 5\nprintln(\"\${if n > 3 { \"big\" } else { \"small\" }}\")")
        assertPrints("true\nfalse\n", "val n = 5\nprintln(\"a\$n\" == \"a5\")\nprintln(\"a\$n\" == \"a\")")
        assertPrints("true\n", "val a = Array<Int>(1)\nval b = Array<String>(1)\nprintln(\"\$a\" == \"\" + a && \"\$b\" != \"\$a\")")
        assertPrints("\u0001\u00025\u0001\n", "val n = 5\nprintln(\"\\u{1}\\u{2}\$n\\u{1}\")") // StringConcatFactory が使う文字
        assertPanics("val x = 9223372036854775807\nprintln(\"\${x - 1}\")\nprintln(\"\${x}\" +\n  \"\${x + 1}\")", 4, "9223372036854775806\n")
        assertError("println(\"\${nope}\")", "nope", "cannot be found")
        assertEquals(2, compile("fun main() { println(\"\${nope} \${1 + \"a\"}\") }").errors.size)
        assertError("println(\"\${9223372036854775808}\")", "9223372036854775808", "does not fit in Int")
        assertError("println(\"\${println(1)}\")", "println(1)", "not yet supported")
        assertError("val n = 1\nval x: Int = \"\$n\"", "\"\$n\"", "is String, but Int is expected")
        assertError("val n = 1\n\"\$n\"", "\"\$n\"", "not used")
        assertError("val x: Int\nprintln(\"\$x\")", "x", "not been assigned")
    }

    @Test
    fun `5_7_2 文字列の連結`() {
        assertPrints("a1\na12\na3\na-1true\n", "val n = 1\nprintln(\"a\" + n)\nprintln(\"a\" + n + 2)\nprintln(\"a\" + (n + 2))\nprintln(\"a\" + -n + true)")
        assertPrints("ab1c\n", "val n = 1\nprintln(\"a\" + (\"b\" + n) + \"c\")")
        assertPrints("a\nab\nab5\n", "var s = \"\"\ns += \"a\"\nprintln(s)\ns += \"b\"\nprintln(s)\ns += 5\nprintln(s)")
        assertPrints("a12\n2\n", "var x = 1\nprintln(\"a\" + x++ + x)\nprintln(x)")
        assertPrints("ab\n", "var s = \"a\"\ns += if true { s = \"z\"; \"b\" } else { \"\" }\nprintln(s)") // 右辺より先に s を読む
        assertPanics("val x = 9223372036854775807\nval s = \"a\" +\n  (x + 1)", 3)
        for (use in listOf("1 + \"a\"" to "Int and String", "true + \"a\"" to "Boolean and String", "1 + 2 + \"a\"" to "Int and String")) {
            assertError("println(${use.first})", use.first, "'+' cannot be applied to ${use.second}")
        }
        assertError("var n = 1\nn += \"a\"", "n += \"a\"", "'+=' cannot be applied to Int and String")
        assertError("println(\"a\" + 9223372036854775808)", "9223372036854775808", "does not fit in Int")
        assertError("val s = \"a\"\ns += 1", "s", "declare it with 'var'")
    }

    @Test
    fun `6_4_4 配列の要素への連結`() {
        val t = "fun t(n: Int): Int { println(n); return n }\n"
        assertFilePrints("0\n5\na5!\n", "${t}fun main() { val xs = Array<String>(1); xs[0] = \"a\"; xs[t(0)] += \"\${t(5)}\" + \"!\"; println(xs[0]) }")
        assertPrints("ab\n", "val xs = Array<String>(1)\nxs[0] = \"a\"\nxs[0] += if true { xs[0] = \"z\"; \"b\" } else { \"\" }\nprintln(xs[0])")
        assertPrints("1true\n", "val xs = Array<String>(1)\nvar i = 0\nxs[i++] += 1\nxs[i - 1] += true\nprintln(xs[0])")
        val (output, panic) = execute(compile("${t}fun main() { val xs = Array<String>(1); xs[1] += t(5) }"))
        assertIs<IndexOutOfBoundsException>(panic)
        assertEquals("", output)
        assertPanics("val xs = Array<String>(1)\nval x = 9223372036854775807\nxs[0] += \"a\" +\n  (x + 1)", 4)
        assertError("val xs = Array<String>(1)\nxs[0] -= 1", "xs[0] -= 1", "'-=' cannot be applied to String and Int")
    }

    @Test
    fun `連結の途中で抜ける`() {
        assertPrints("a0\na1\nend\n", "var n = 0\nwhile true { println(\"a\$n\${if n > 1 { break } else { \"\" }}\"); n++ }\nprintln(\"end\")")
        assertPrints("1\n3\n", "for i in 1 .. 3 { println(\"\" + i + (if i == 2 { continue } else { \"\" })) }")
        assertPrints("0\n", "val xs = Array<String>(1)\nvar n = 0\nwhile true { xs[0] += \"\$n\" + (if n > 0 { break } else { n++; \"\" }) }\nprintln(xs[0])")
        assertPrints("", "var s = \"a\"\ns += return\nprintln(s)")
        assertPrints("", "println(\"a\${return}b\")")
        assertFilePrints("7\n", "fun f(): Int { val s = \"a\" + 1 + return 7 }\nfun main() { println(f()) }")
    }

    @Test
    fun `長い連結`() {
        // StringConcatFactory の引数の上限(200)の前後。Int は 2 つ分に数える
        for (count in listOf(99, 100, 101, 199, 200, 201, 1_000)) {
            assertPrints("7".repeat(count) + "\n", "val n = 7\nprintln(\"" + "\$n".repeat(count) + "\")")
            assertPrints("-" + "ab".repeat(count) + "\n", "val a = \"a\"\nprintln(\"-\"" + " + a + \"b\"".repeat(count) + ")")
            assertPrints("x" + "ab".repeat(count) + "\n", "val a = \"a\"\nval xs = Array<String>(1)\nxs[0] = \"x\"\nxs[0] += \"" + "\${a}b".repeat(count) + "\"\nprintln(xs[0])")
        }
        // 途中で抜けるとき、前半をつないだ値もスタックから下ろす
        assertPrints("end\n", "val n = 7\nwhile true { println(\"" + "\$n".repeat(250) + "\${break}\") }\nprintln(\"end\")")
        // 定数の長さの上限
        for (unit in listOf("a", "あ", "\u0000")) {
            for (length in listOf(21_644, 21_645, 21_646, 65_536)) {
                val text = unit.repeat(length)
                assertPrints("${text}7${text}7\n", "val n = 7\nprintln(\"$text\${n}$text\${n}\")")
            }
        }
        assertPrints("\u0001a\u0002".repeat(20_000) + "7\n", "val n = 7\nprintln(\"" + "\\u{1}a\\u{2}".repeat(20_000) + "\$n\")")
        val sum = "\"\" + " + List(10_000) { "\"a\"" }.joinToString(" + ")
        assertPrints("a".repeat(10_000) + "\n", "println($sum)")
    }

    @Test
    fun `連結のコード`() {
        fun count(body: String) = codeOf(compile("fun main() {\nval n = 7\nval s = \"s\"\n$body\n}")).elementList().count { it is InvokeDynamicInstruction }
        assertEquals(1, count("println(\"a\$n\" + s + \"b\${n + 1}\" + (s + n))")) // 1 回にまとめる
        assertEquals(0, count("println(\"a\" + 1 + true + \"\${2}\")")) // コンパイル時につなぐ
        assertEquals(0, count("println(\"a\" + \"\\u{1}\" + \"b\\u{2}\")"))
        assertEquals(0, count("println(\"\$n\")\nprintln(\"\" + s)"))
    }

    @Test
    fun `6_2 変数の宣言と代入の誤り`() {
        assertError("println(x)", "x", "'x' cannot be found")
        assertError("x = 1", "x", "'x' cannot be found")
        assertError("x++", "x", "'x' cannot be found")
        assertError("val x = x + 1", "x", "'x' cannot be found")
        assertError("val y = z\nprintln(y + 1)", "z", "'z' cannot be found") // y の型が分からないことは、重ねて報告しない
        assertError("val x", "val x", "needs a type or an initializer")
        assertError("val x = 1; val x = 2", "x", "already declared")
        assertError("val x: Int\nprintln(x)", "x", "not been assigned")
        assertError("var x: Int\nx += 1", "x", "not been assigned")
        assertError("var x: Int\nx++", "x", "not been assigned")
        assertError("val x: Int\nx = x", "x", "not been assigned")
        for (assignment in listOf("x = 2", "x += 2", "x++", "println(--x)")) assertError("val x = 1\n$assignment", "x", "declare it with 'var'")
        assertError("val x: Int\nx = 1\nx = 2", "x", "declare it with 'var'")
    }

    @Test
    fun `対応していないものから、余分なエラーを出さない`() {
        for ((statement, rest) in listOf(
            "val x: BigInt = 100000000000000000000" to "println(x + 100000000000000000000)",
            "var x: BigInt" to "x = 100000000000000000000\nx += 100000000000000000000\nx++\nprintln(100000000000000000000 + x)",
            "val (a, b) = f()" to "println(a + b)",
            "val x = f()" to "println(x)\nprintln(-x)",
            "fun g(): Int { return 1 }" to "val x: Int = g()\ng(1, \"a\")",
            "class A" to "A()\nprintln(A)",
            "val f = { x: Int -> x }" to "f(1)\nprintln(f(2) + 1)",
        )) {
            assertEquals(1, compile("fun main() {\n$statement\n$rest\n}").errors.size, statement)
        }
        for (update in listOf("x += 1", "x++", "println(x++)")) assertError("var x: Int\n$update\nprintln(x)", "x", "not been assigned")
        for (operator in listOf("=", "+=")) {
            val errors = compile("fun main() {\nval x: Int\nnope $operator run { x = 1; 2 }\nprintln(x)\n}").errors
            assertEquals(listOf("The name 'nope' cannot be found", "The function 'run' cannot be found; functions of the standard library other than 'println' are not yet supported"), errors.map { it.message })
        }
        assertEquals(listOf("a", "b"), compile("fun main() { a += b }").errors.map { it.message.split("'")[1] })
        assertError("var x = 1; val x = 2; x = 3", "x", "already declared")
        assertError("val x = 1; val x: String = \"a\"; println(x - 1)", "x", "already declared")
        assertError("println(Unit)", "Unit", "not yet supported")
        assertEquals("The value does not fit in Int", compile("fun main() { val s: String = 9223372036854775808 }").errors.single().message)
        assertError("val x: Int\nrun { x = 1 }\nprintln(x)", "run { x = 1 }", "not yet supported")
        for (declaration in listOf("fun f(x: Int = 1): Int = x", "fun <T> f(x: T): T = x", "fun <T> f(x: T, y: Int): T = f", "class f")) {
            assertEquals(1, compile("$declaration\nfun main() {\nval x: Int = f(1, 2)\nprintln(f())\n}").errors.size, declaration)
        }
        assertFileError("fun f(x: A): Int = 1\nfun main() {\nval n: Int\nwhile true { f(1) }\nprintln(n + f(\"a\"))\n}", "A", "not yet supported")
        assertFileError("fun <T> f(x: T) { }\nfun main() { val a = f; println(f) }", "f", "not yet supported")
        assertEquals(1, compile("fun main() { nope = if true { 100000000000000000000 } else { \"a\" } }").errors.size)
        assertFileError("val x = 1\nfun main() { println(x) }", "val x = 1", "not yet supported")
    }

    @Test
    fun `Boolean と論理演算`() {
        assertPrints("true\nfalse\nfalse\ntrue\n", "val a = true\nval b: Boolean = !a\nprintln(a)\nprintln(b)\nprintln(a && b)\nprintln(a || b)")
        assertPrints("true\nfalse\n", "val a = true\nprintln(! !a)\nprintln(!(!(!a)))")
        // 右の値は、必要なときだけ評価する
        val right = "if true { n++; true } else { false }"
        assertPrints("false\ntrue\n0\n", "var n = 0\nprintln(false && ($right))\nprintln(true || ($right))\nprintln(n)")
        assertPrints("true\ntrue\n2\n", "var n = 0\nprintln(true && ($right))\nprintln(false || ($right))\nprintln(n)")
        for (a in listOf(true, false)) for (b in listOf(true, false)) for (c in listOf(true, false)) {
            val variables = "val a = $a; val b = $b; val c = $c\n"
            for ((text, expected) in listOf(
                "a && b || c" to (a && b || c), "a || b && c" to (a || b && c), "(a || b) && c" to ((a || b) && c), "!(a && b) || c" to (!(a && b) || c),
                "!(a || !b && c)" to !(a || !b && c), "a && (b || c) && !a" to (a && (b || c) && !a), "a == b == c" to ((a == b) == c), "a != b" to (a != b), "a == !b" to (a == !b),
            )) {
                val word = if (expected) "yes" else "no"
                assertPrints("$expected\n$word\n$word\n", "${variables}println($text)\nif $text { println(\"yes\") } else { println(\"no\") }\nif !($text) { println(\"no\") } else { println(\"yes\") }")
            }
        }
    }

    @Test
    fun `4_6 と 5_8 比較`() {
        for ((a, b) in listOf(1L to 2L, 2L to 1L, 2L to 2L, Long.MIN_VALUE to Long.MAX_VALUE, 0L to (1L shl 32))) {
            val expected = listOf(a < b, a <= b, a > b, a >= b, a == b, a != b)
            val operators = listOf("<", "<=", ">", ">=", "==", "!=")
            assertPrints(expected.joinToString("") { "$it\n" }, "val a = $a; val b = $b\n" + operators.joinToString("\n") { "println(a $it b)" })
            assertPrints(expected.joinToString("") { "$it\n" }, "val a = $a; val b = $b\n" + operators.joinToString("\n") { "if !(a $it b) { println(false) } else { println(true) }" })
        }
        assertPrints("true\nfalse\ntrue\n", "println(1 + 1 == 2)\nprintln(1 > 2)\nprintln(-9223372036854775808 < 0)")
        // 文字列は、同じオブジェクトでなくても中身で比べる
        assertPrints("true\nfalse\ntrue\n", "val long = \"${"a".repeat(30_000)}\"\nprintln(long == \"${"a".repeat(30_000)}\")\nprintln(long == \"a\")\nprintln(long != \"a\")")
        assertError("println(1 == 9223372036854775808)", "9223372036854775808", "does not fit in Int")
        assertError("println(\"a\" == 1)", "\"a\" == 1", "'==' cannot be applied to String and Int")
        assertError("println(true == 1)", "true == 1", "'==' cannot be applied to Boolean and Int")
        assertError("println(1 < \"a\")", "1 < \"a\"", "'<' cannot be applied to Int and String")
        assertPanics("val x = 9223372036854775807\nif x + 1 > 0 { }", 2)
        assertPanics("var x = 9223372036854775807\nwhile x++ > 0 { }", 2)
    }

    @Test
    fun `5_11 if`() {
        val chain = { n: Int -> "val n = $n\nif n > 0 { println(\"+\") } else if n < 0 { println(\"-\") } else { println(\"0\") }\nprintln(\"end\")" }
        assertPrints("+\nend\n", chain(5))
        assertPrints("-\nend\n", chain(-5))
        assertPrints("0\nend\n", chain(0))
        assertPrints("1\n", "if false { println(0) }\nif true { println(1) }")
        assertPrints("6\na\ntrue\n", "val c = true\nval x = if c {\nval y = 2\ny * 3\n} else { 0 }\nprintln(x)\nprintln(if !c { \"b\" } else { \"a\" })\nprintln(if c { !(!c) } else { c })")
        assertPrints("2\n", "val c = false\nval x: Int = if c { 1 } else if !c { 2 } else { 3 }\nprintln(x)")
        assertPrints("3\n1\n", "val a = 1\nprintln(a + (if a > 1 { 5 } else { 2 }))\nprintln(if (if a == 1 { true } else { false }) { a } else { 0 })")
        assertPrints("10\n20\n", "if val n = 10; n > 20 { } else if val m = n * 2; m > 10 { println(n); println(m) }")
        assertPrints("5\n", "var x = 1\nx += if x == 1 { x = 100; 4 } else { 0 }\nprintln(x)")
        assertPanics("val c = true\nval x = if c {\n9223372036854775807 + (if c { 1 } else { 2 })\n} else { 2 }", 3)

        assertError("if 1 { }", "1", "is Int, but Boolean is expected")
        assertError("val x = if true { 1 }", "if true { 1 }", "needs an 'else' branch")
        assertError("val x = if true { 1 } else if false { 2 }", "if false { 2 }", "needs an 'else' branch")
        assertError("val x = if true { if false { 1 } } else { 2 }", "if false { 1 }", "needs an 'else' branch")
        assertError("val x: Int = if true { 1 } else { \"a\" }", "\"a\"", "is String, but Int is expected")
        assertError("val x: Int = if true { 1 } else if false { \"a\" } else { 2 }", "\"a\"", "is String, but Int is expected")
        assertError("val x: Int = if true { val y = 1 } else { 2 }", "val y = 1", "is Unit, but Int is expected")
        assertError("var v = 0\nval x: Int = if true { v = 1 } else { 2 }", "v = 1", "is Unit, but Int is expected")
        assertError("val x: Int = if true { println(1) } else { 2 }", "println(1)", "is Unit, but Int is expected")
        assertError("val x: Int = if true { } else { 2 }", "{ }", "is Unit, but Int is expected")
        assertError("if true { 1 } else { println(1) }", "1", "not used")
        assertError("if val n: Int; true { }", "val n: Int", "needs an initializer")
        assertError("if val n = 1; n > 0 { }\nprintln(n)", "n", "'n' cannot be found")
    }

    @Test
    fun `5_12 when`() {
        val name = "fun name(n: Int): String = when n {\n0 -> \"zero\"\n1, 2 -> \"small\"\nin 3 ..< 10 -> \"medium\"\n!in -5 .. 100 -> \"far\"\nelse -> { val s = \"large\"; s }\n}\n"
        assertFilePrints("zero\nsmall\nmedium\nmedium\nlarge\nfar\nlarge\nfar\n", "${name}fun main() {\nfor n in 0 .. 0 { println(name(n)) }\nprintln(name(2)); println(name(3)); println(name(9)); println(name(10)); println(name(101)); println(name(-5)); println(name(-6))\n}")
        assertPrints("b\n", "val s = \"x\" + 1\nwhen s { \"x\" -> println(\"a\"); \"x1\" -> println(\"b\"); else -> println(\"c\") }")
        assertPrints("-1\n1\n0\n", "for x in -1 .. 1 {\nif x == 0 { continue }\nprintln(when { x < 0 -> -1; else -> 1 })\n}\nwhen { }\nprintln(when { else -> 0 })")
        // 対象は、枝がなくても 1 回だけ評価する。対象の変数が後で変わっても、対象の値は変わらない
        assertFilePrints("s\ns\n1\ns\n", "fun s(): Int { println(\"s\"); return 1 }\nfun main() {\nwhen s() { }\nprintln(when s() { else -> 1 })\nwhen s() { 2 -> println(2) }\n}")
        assertPrints("5\n7\n", "var x = 5\nwhen x { x++ + 1 -> println(0); x -> println(1); x - 1 -> println(5) }\nx++\nprintln(x)")
        assertPrints("true\nfalse\n", "val a = Array<Int>(1)\nval b = Array<Int>(1)\nprintln(when a { a -> true; else -> false })\nprintln(when a { b -> true; else -> false })")
        assertPrints("9\n", "println(when val x = 3 { 3 -> x * x; else -> 0 })")
        assertPrints("3\n1\n", "val x = 1\nwhen val x: Int = x + 2 { x -> println(x) }\nprintln(x)")
        assertPrints("1\n2\n", "var n = 0\nwhen 1 { 1 -> n += 1 }\nprintln(n)\nwhen 1 { 1 -> while n < 2 { n++ } }\nprintln(n)")
        assertPrints("a1\n", "println(\"a\" + when 1 { 1 -> when { true -> 1; else -> 2 }; else -> 3 })")
        assertPrints("0\n2\n", "for i in 0 ..< 5 { println(1 + when i { 1 -> continue; 3 -> break; else -> i - 1 } + 0) }")
    }

    @Test
    fun `5_12_1 when のガード`() {
        assertFilePrints(
            "guard\nlong\nshort\nelse\n",
            "fun g(b: Boolean): Boolean { println(\"guard\"); return b }\nfun f(n: Int, b: Boolean): String = when n {\n1 if g(b) -> \"long\"\n1 -> \"short\"\nin 5 .. 6 if b -> \"in\"\nelse -> \"else\"\n}\n" +
                "fun main() {\nprintln(f(1, true))\nprintln(when 1 { 1 if 2 < 1 -> \"long\"; 1 -> \"short\"; else -> \"else\" })\nprintln(f(5, false))\n}",
        )
        assertError("when 1 { 1 if 1 -> println(1) }", "1", "Boolean is expected")
        // ガードのある枝は網羅しない(5.12.2)
        assertFileError("fun f(b: Boolean): Int = when b { true if b -> 1; false -> 2 }", "when b { true if b -> 1; false -> 2 }", "does not cover 'true'")
        assertFilePrints("3\n", "fun f(b: Boolean, c: Boolean): Int = when b { true if c -> 1; false -> 2; (true) -> 3 }\nfun main() { println(f(true, false)) }")
    }

    @Test
    fun `5_12_2 when の網羅`() {
        val f = "fun f(b: Boolean): Int {\nval x: Int\nwhen b {\nfalse -> x = 1\ntrue -> return 2\n}\nreturn x\n}\n"
        assertFilePrints("1\n2\n", "${f}fun main() { println(f(false)); println(f(true)) }")
        assertFilePrints("1\n2\n", "fun f(b: Boolean): Int { when b { true, false -> { println(1); return 2 } } }\nfun main() { println(f(false)) }")
        // 網羅した後の枝も、届くものとして調べる(6.1.2 の規則 2)
        assertFileError("fun f(b: Boolean): Int { when b { true -> return 1; false -> return 2; else -> { } } }", "}", "reach its end")
        assertFilePrints("2\n", "fun f(b: Boolean): Int { when b { true -> return 1; false -> return 2; else -> { } }; return 3 }\nfun main() { println(f(false)) }")
        assertError("val b = 1 == 1\nwhen b { true -> println(1) }", "when b { true -> println(1) }", "does not cover 'false'")
        assertError("val b = 1 == 1\nwhen b { }", "when b { }", "does not cover 'true' and 'false'")
        assertError("val b = 1 == 1\nwhen b { !false -> println(1); false -> println(2) }", "when b { !false -> println(1); false -> println(2) }", "does not cover 'true'")
        assertError("println(when 1 { 1 -> 2 })", "when 1 { 1 -> 2 }", "needs an 'else' entry")
        assertError("println(when { true -> 2 })", "when { true -> 2 }", "needs an 'else' entry")
        assertFileError("fun f(n: Int): Int { when n { 1 -> return 1 } }", "}", "reach its end")
        assertFilePrints("1\n", "fun f(n: Int): Int { when n { 1 -> return 1; else -> while true { } } }\nfun main() { println(f(1)) }")
    }

    @Test
    fun `when の代入の有無`() {
        assertPrints("1\n", "val x: Int\nwhen 1 { 1 -> x = 1; else -> { x = 2 } }\nprintln(x)")
        assertError("val x: Int\nwhen 1 { 1 -> x = 1 }\nprintln(x)", "x", "may not have been assigned")
        assertError("val x: Int\nwhen 1 { 1 -> x = 1 }\nx = 2", "x", "may already have a value")
        // 2 つ目からの条件は、評価しないこともある。次の枝に進むのは、すべて評価した後
        val x = "var x: Int\nwhen 5 { 1, (if true { x = 1; 2 } else { x = 3; 4 }) -> "
        assertError("${x}println(x); else -> { } }", "x", "may not have been assigned")
        assertPrints("1\n", "${x}{ }; else -> println(x) }")
        // ガードが false のときも、次の枝に進む
        assertError("val x: Int\nwhen 1 { 1 if (if true { x = 1; true } else { x = 2; false }) -> println(x); else -> x = 3 }", "x", "may already have a value")
    }

    @Test
    fun `when と、戻り値の型の推論、ジャンプ、ループの中の代入`() {
        assertFilePrints("1\n7\n", "fun f(x: Int) = when x { 0 -> 1; else -> g(x) }\nfun g(x: Int) = x + 2\nfun main() { println(f(0)); println(f(5)) }")
        for (declaration in listOf("fun f(x: Int) = when x { 0 -> 1; else -> f(x - 1) }", "fun f(x: Boolean) = when f(x) { true -> true; false -> false }")) {
            assertTrue("depends on itself" in compile(declaration).errors.single().message, declaration)
        }
        assertFileError("fun f(x: Int) = when x { 0 -> return 1; else -> 2 }", "return 1", "return type is inferred")
        assertFileError("fun f(): Unit = when 1 { 1 -> println(1) }", "when 1 { 1 -> println(1) }", "needs an 'else' entry")
        assertFilePrints(
            "5\n6\n1\n",
            "fun f(n: Int): Int { when n { 1 if return 5 -> println(0); 2 -> return 6 }; return when { return 1 -> 7; else -> 8 } }\nfun main() { println(f(1)); println(f(2)); println(f(3)) }",
        )
        assertError("val y: Int\nfor j in 0 ..< 2 { when j { 0 -> y = 1 } }", "y", "earlier iteration of the loop")
        assertPrints("3\n", "val x: Int\nvar i = 0\nwhile true { when i { 3 -> { x = i; break }; else -> i++ } }\nprintln(x)")
        assertError("val b = 1 == 1\nval x: Int\nwhen b { true -> x = 1; false -> x = 2; else -> { } }\nprintln(x)", "x", "may not have been assigned")
        // 誤りを重ねない
        assertError("val y: Int\nwhen { in (if true { y = 1; 2 } else { y = 2; 3 }) -> println(1) }\nprintln(y)", "in (if true { y = 1; 2 } else { y = 2; 3 })", "needs a 'when' with a subject")
        assertError("val b = 1 == 1\nwhen b { true -> return }\nval s: Int = if b { 1 } else { 2 }\nprintln(s)", "when b { true -> return }", "does not cover 'false'")
        assertFileError("fun f(b: Boolean): Int { when b { true -> return 1 } }", "when b { true -> return 1 }", "does not cover 'false'")
        val errors = compile("fun main() {\nval b = 1 == 1\nwhen b { true -> return }\nprintln(if b { println(1) } else { println(2) })\n}").errors
        assertTrue(errors.none { "Nothing" in it.message }, "$errors")
    }

    @Test
    fun `when の誤り`() {
        assertError("when \"a\" { 1 -> println(1); else -> { } }", "1", "never equal")
        assertError("val n = 1\nwhen n { n > 3 -> println(1) }", "n > 3", "omit the subject")
        assertError("when { 1 -> println(1) }", "1", "Boolean is expected")
        assertError("when { in 0 ..< 5 -> println(1) }", "in 0 ..< 5", "needs a 'when' with a subject")
        assertError("when { is Int -> println(1) }", "is Int", "needs a 'when' with a subject")
        assertError("when \"a\" { in 0 ..< 5 -> println(1) }", "in 0 ..< 5", "String cannot be in a range")
        assertError("when 1 { 1 -> 2 }", "2", "not used")
        assertError("val s: String = when 1 { 1 -> \"a\"; else -> 2 }", "2", "String is expected")
        assertError("val s: Int = when 1 { 1 -> 1; else -> { } }", "{ }", "Unit, but Int is expected")
        assertError("when val x = 1 { 1 -> x = 2 }", "x", "the variable of a 'when'")
        assertError("when val x = 1 { 1 -> { } }\nprintln(x)", "x", "cannot be found")
        assertError("when nope { 1 -> println(1); \"a\" -> println(2) }", "nope", "cannot be found")
        assertError("val x = when nope { 1 -> 100000000000000000000 }\nprintln(x + 1)", "nope", "cannot be found")
        assertError("when val x: String = 1 { \"a\" -> println(x) }", "1", "String is expected")
        assertError("when 9223372036854775808 { 1 -> println(1) }", "9223372036854775808", "does not fit in Int")
        assertError("when 1 { 9223372036854775808 -> println(1) }", "9223372036854775808", "does not fit in Int")
        val b = "val b = 1 == 1\n"
        assertError("${b}when b { 1 -> println(1); false -> println(2) }", "1", "never equal") // 網羅の誤りを重ねない
        for ((statement, at) in listOf(
            "when 1 { is Int -> println(1) }" to "is Int", "when 1 { in Array<Int>(1) -> println(1) }" to "Array<Int>(1)", "when return { 1 -> println(1) }" to "return",
            "when 1 { return -> println(1) }" to "return", "println(when 1 { 1 -> 1; else -> \"a\" })" to "when 1 { 1 -> 1; else -> \"a\" }",
            "when println(1) { else -> { } }" to "println(1)", "when val x: Int32 = 1 { 1 -> println(x) }" to "Int32",
        )) assertError(statement, at, "not yet supported")
    }

    @Test
    fun `5_7_4 in と範囲`() {
        val v = "fun v(n: Int): Int { println(n); return n }\n"
        for ((value, expected) in listOf(-1 to "false false", 0 to "true true", 2 to "true true", 3 to "true false", 4 to "false false")) {
            val (inclusive, exclusive) = expected.split(" ").map { it.toBoolean() }
            assertPrints("$inclusive\n$exclusive\n${!inclusive}\n${!exclusive}\n", "val x = $value\nval n = 3\nprintln(x in 0 .. n)\nprintln(x in (0 ..< n))\nprintln(x !in 0 .. n)\nprintln(!(x in 0 ..< n))")
            // 評価の順序(5.1.1)と、if の条件の中
            assertFilePrints("$value\n0\n3\n$inclusive\n", "${v}fun main() { if v($value) in v(0) .. v(3) { println(true) } else { println(false) } }")
        }
        assertPrints("false\nfalse\nfalse\n", "val x = 1\nprintln(x in 2 .. 0)\nprintln(x in 1 ..< 1)\nprintln(x in 3 .. -1)")
        val limits = "val min = -9223372036854775808\nval max = 9223372036854775807\n"
        assertPrints("true\ntrue\nfalse\ntrue\n", "${limits}println(max in min .. max)\nprintln(min in min .. max)\nprintln(max in min ..< max)\nprintln(0 in min ..< max)")
        // 前の値を読んでから、範囲の中で変数が変わる
        assertPrints("true\n4\nfalse\n", "var x = 3\nprintln(x in 0 .. x++)\nprintln(x)\nprintln(x in x++ + 1 .. 9)")
        assertPrints("true\nfalse\n1\n", "println(1 in 0 .. 2 == true)\nprintln(1 in 0 .. 2 && 5 in 0 ..< 5)\nvar i = 0\nwhile i !in 1 .. 2 { i++ }\nprintln(i)")
        assertPrints("1\nfalse\n", "val a = Array<Int>(2)\nfor i in 0 ..< 1 { println(1 + if i in 0 ..< a.size { 0 } else { 5 }) }\nprintln(2 in 0 ..< a.size)")
        assertPanics("val z = 0\nprintln(1 in\n0 ..\n1 / z)", 4)
        assertError("println(\"a\" in 0 .. 1)", "\"a\" in 0 .. 1", "String cannot be in a range")
        assertError("println(1 in 0 .. \"a\")", "0 .. \"a\"", "cannot be applied")
        assertError("println(9223372036854775808 in 0 .. 1)", "9223372036854775808", "does not fit in Int")
        assertError("1 in 0 .. 1", "1 in 0 .. 1", "not used")
    }

    @Test
    fun `when のコード`() {
        // 対象を入れる変数は見せない。範囲のオブジェクトは作らない
        val result = compile("fun main() {\nval a = 3\nwhen a + 1 {\nin 0 .. 3 -> println(1)\nelse ->\nprintln(2)\n}\nwhen val b = a { 3 -> println(b) }\nval c = 4\nprintln(c)\n}")
        assertEquals("2\n3\n4\n", run(result))
        val code = codeOf(result)
        assertTrue(code.elementList().none { it is NewObjectInstruction })
        val table = code.findAttribute(Attributes.localVariableTable()).get().localVariables()
        assertEquals(setOf("a:0", "b:2", "c:2"), table.map { "${it.name().stringValue()}:${it.slot()}" }.toSet())
        assertPanics("val z = 0\nwhen 1 {\n2,\n1 / z -> println(1)\n}", 4)
        assertPanics("val z = 0\nwhen 1 / z {\n2 -> println(1)\n}", 2)
        // when の枝の中の足し引きも、if と同じに数える
        assertEquals(listOf("I"), loopVariableTypes("var i = 0\nwhile i < a.size - 1 { when k { 1 -> i++; else -> i += 1 } }"))
        // 長い when と、長い条件の並び
        val entries = (1..2_000).joinToString("\n") { "$it -> println(-$it)" }
        assertFilePrints("-2000\n", "fun main() { when 2000 {\n$entries\n} }")
        assertPrints("1\n", "when 3000 { ${(1..3_000).joinToString()} -> println(1) }")
    }

    @Test
    fun `6_5 ループ`() {
        assertPrints("0\n1\n2\n", "var i = 0\nwhile i < 3 { println(i); i++ }")
        assertPrints("1\n", "var i = 5\ndo { println(1); i++ } while i < 3")
        assertPrints("1\n3\n", "var i = 0\nwhile true {\ni++\nif i % 2 == 0 { continue }\nif i > 4 { break }\nprintln(i)\n}")
        assertPrints("0\n10\n2\n", "var i = 0\nouter@ while i < 3 {\nvar j = 0\nwhile true {\nif i == 2 { break@outer }\nif j == 1 { i++; continue@outer }\nprintln(i * 10 + j)\nj++\n}\n}\nprintln(i)")
        assertPrints("3\n", "var i = 0\ndo { i++; if i < 3 { continue }; println(i) } while i < 3")
        // 計算の途中で抜けても、前に積んだ値は残らない
        assertPrints("6\n", "var i = 0\nvar sum = 0\nwhile true {\ni++\nsum = sum + i * (if i > 3 { break } else { 1 })\n}\nprintln(sum)")
        assertPrints("1\n2\n", "var i = 0\nwhile i < 5 {\ni++\nprintln(if i > 2 { continue } else { i })\n}")
        assertPrints("7\n", "println(1 + (if true {\nvar i = 0\nwhile true { i++; if i + (if i > 5 { break } else { 0 }) == 100 { } }\ni\n} else { 0 }))")
        assertPrints("1\n", "var i = 0\nwhile i < 3 && (if i == 1 { false } else { true }) { i++ }\nprintln(i)")
        assertPrints("1\n3\n", "var i = 0\nwhile i < 3 {\ni++\nprintln(if \"a\" == (if i == 2 { continue } else { \"a\" }) { i } else { 0 })\n}")
        assertPrints("true\n", "var i = 0\nouter@ while true {\nprintln(true == (if i > 0 { while true { break@outer }; false } else { true }))\ni++\n}")
        val filler = "n++\n".repeat(3_500) // 遠くへ飛ぶ continue と break
        assertPrints("7000\n", "var i = 0\nvar n = 0\nwhile true {\ni++\nval x = i + (if i == 1 { continue } else if i == 4 { break } else { 0 })\n${filler}}\nprintln(n)")
        // 条件の中の break は、外側のループを抜ける
        assertPrints("end\n", "while true {\nwhile (if true { break } else { true }) { println(\"no\") }\nprintln(\"no\")\n}\nprintln(\"end\")")
        assertPrints("a\n", "while true {\nprintln(\"a\")\nif true && break { println(\"b\") } else { println(\"c\") }\n}")
        assertPrints("1\n", "while true { println(1); break; println(2) }")
        assertPrints("1\n", "do { println(1); break } while true")

        assertError("while 1 { }", "1", "is Int, but Boolean is expected")
        assertError("do { } while 1", "1", "is Int, but Boolean is expected")
        assertError("break", "break", "not in the body of a loop")
        assertError("if true { continue }", "continue", "not in the body of a loop")
        assertError("while break { }", "break", "not in the body of a loop")
        assertError("while true { break@a }", "break@a", "with the label 'a'")
        assertError("a@ while true { break }\nwhile true { continue@a }", "continue@a", "with the label 'a'")
    }

    @Test
    fun `6_2_2 有効範囲`() {
        assertPrints("2\n1\n", "val y = 1\nif y > 0 {\nval y = 2\nprintln(y)\n}\nprintln(y)")
        assertPrints("1\n", "var x = 1\nwhile x > 1 { val x = \"a\" }\nif true { val y = \"b\" }\nval y = 1\nprintln(y)")
        assertPrints("2\n", "val x = 1\nif true { val x = x + 1; println(x) }")
        assertPrints("5\n", "var i = 0\ndo {\nval sq = i * i\ni++\n} while sq < 10\nprintln(i)")
        assertPrints("0\n0\n", "var i = 0\nwhile i < 2 {\nval x: Int\nx = 0\nprintln(x)\ni++\n}") // 回ごとに新しい変数
        // 外側の変数に内側で初めて代入しても、その場所を後の変数が使い回さない
        assertPrints("1\n9\n", "val t: Int\nif true { val a = 5; t = 1 } else { t = 2 }\nval u = 9\nprintln(t)\nprintln(u)")
        assertError("if true { val x = 1 }\nprintln(x)", "x", "'x' cannot be found")
        assertError("while true { val x = 1; val x = 2 }", "x", "already declared")
        assertError("do { val x = true } while x\nprintln(x)", "x", "'x' cannot be found")
    }

    @Test
    fun `6_2_3 代入の有無を、経路ごとに調べる`() {
        val c = "var c = 1\n"
        assertPrints("p\n", "${c}val s: String\nif c > 0 { s = \"p\" } else if c < 0 { s = \"n\" } else { s = \"z\" }\nprintln(s)")
        assertPrints("5\n", "val t: Int\nwhile true { t = 5; break }\nprintln(t)")
        assertPrints("1\n", "${c}while true {\nval t: Int\nif c > 0 { t = 1 } else { break }\nprintln(t)\nbreak\n}")
        assertPrints("1\n", "${c}val t: Int\ndo { t = 1; if c > 0 { break } else { break } } while c > 0\nprintln(t)")
        assertError("${c}val s: Int\nif c > 0 { s = 1 }\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}val s: Int\nif c > 0 { s = 1 }\ns = 2", "s", "may already have a value")
        assertError("${c}var s: Int\nwhile c > 0 { s = 1 }\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}var s: Int\nwhile true { if c > 0 { break }; s = 1; break }\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}var s: Int\nprintln(c > 0 && (if c > 1 { s = 1; true } else { s = 2; false }))\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}do {\nif c > 0 { continue }\nval b = true\n} while b", "b", "may not have been assigned")
        val again = "earlier iteration of the loop"
        assertError("${c}val t: Int\nwhile c > 0 { t = 1 }", "t", again)
        assertError("${c}val t: Int\ndo { t = 1 } while c > 0", "t", again)
        assertError("${c}val t: Int\nwhile true { t = 1; if c > 0 { continue }; break }", "t", again)
        assertError("${c}val t: Int\nwhile c > 0 { while true { t = 1; break } }", "t", again)
        assertError("${c}val t: Int\nwhile c > 0 { while c > 1 { t = 1 } }", "t", again)
        assertPrints("1\n", "val t: Int\nwhile true { while true { t = 1; break }; break }\nprintln(t)")
    }

    @Test
    fun `6_2_3 ジャンプや条件を通る代入`() {
        val c = "var c = 1\n"
        assertPrints("1\n", "val x: Int\nwhile (if true { x = 1; true } else { x = 2; false }) { break }\nprintln(x)")
        val lines = compile("fun main() {\n${c}val x: Int\nwhile (if c > 0 {\nx = 1; true } else {\nx = 2; false }) { }\n}").errors
        assertEquals(2, lines.count { "earlier iteration of the loop" in it.message })
        assertError("${c}val t: Int\nouter@ while c > 0 { while true { t = 1; continue@outer } }", "t", "earlier iteration of the loop")
        assertPrints("1\n", "val t: Int\nouter@ while true { while true { t = 1; break@outer } }\nprintln(t)")
        assertPrints("end\n", "while true { break; val x: Int; println(x); x = 1; x = 2 }\nprintln(\"end\")")
        assertError("val b = false\nvar c = 1\ndo {\nif c > 0 { continue }\nval b = true\n} while b", "b", "may not have been assigned")
        assertPrints("end\n", "while true { val x = break }\nwhile true { while (break) { } }\nwhile true { val x: Int = if true { break } else { break } }\nprintln(\"end\")")
        assertPrints("1\n", "val c = true\nval x: Int = if c { 1 } else { while true { } }\nprintln(x)")
        assertError("val c = true\nval x: Int = if c { 1 } else { while true { break } }", "while true { break }", "is Unit, but Int is expected")
        assertError("${c}val x: Int\nx = if c > 0 { x = 1; 2 } else { 3 }", "x", "may already have a value")
    }

    @Test
    fun `1 つの間違いに、エラーを重ねない`() {
        val c = "var c = 1\n"
        assertError("${c}val x: Int\nif c > 0 { x = 1 }\nx = 2\nprintln(x)", "x", "may already have a value")
        assertPrints("1\n", "val x: Int = if true { 1 } else { return\nprintln(1) }\nprintln(x)")
        assertPrints("1\n", "val x = if true { 1 } else { return; println(1) }\nprintln(x)")
        assertError("if val n; n > 0 { println(n) }", "val n", "needs an initializer")
        assertError("val x\nx = 1\nprintln(x)", "val x", "needs a type or an initializer")
        assertError("val x: Int = if true { if true { println(1) } } else { 2 }", "if true { println(1) }", "needs an 'else' branch")
        assertError("var x: Int\nvar c = 0\nwhile c < 2 { if c > 0 { println(x) }; x = 1; c++ }", "x", "may not have been assigned")
    }

    @Test
    fun `長く続く条件と else if`() {
        val yes = "true\n"
        assertPrints(yes, "val a = true\nprintln(" + List(3_000) { "a" }.joinToString(" && ") + ")")
        assertPrints(yes, "val a = true\nprintln(" + List(3_001) { "a" }.joinToString(" == ") + ")")
        assertPrints(yes, "val a = true\nprintln(" + "! ".repeat(10_000) + "a)")
        assertPrints("last\n", "val n = 0\n" + (1..1_500).joinToString(" else ") { "if n == $it { println($it) }" } + " else { println(\"last\") }")
        assertPrints("1\n", "val n = 0\nprintln(" + (1..1_500).joinToString(" else ") { "if n == $it { $it }" } + " else { 1 })")
        // 32767 バイトより遠くへ飛ぶ
        assertPrints("7000\n", "var i = 0\nvar n = 0\nwhile i < 2 {\n" + "n++\n".repeat(3_500) + "i++\n}\nprintln(n)")
    }

    @Test
    fun `7_5 関数の呼び出しと return`() {
        assertFilePrints("3\ntrue\nab\n8\n", """
            fun main() {
                println(add(1, 2))
                println(isEven(4))
                println(name(true)); hello("b")
                println(twice(add(1, 1)) * 2)
            }
            fun add(a: Int, b: Int): Int { return a + b }
            fun isEven(n: Int): Boolean { return n % 2 == 0 }
            fun name(b: Boolean): String { if b { return "ab" }; return "no" }
            fun hello(s: String) { if s == "b" { return }; println(s) }
            fun twice(x: Int) = x * 2
        """)
        assertFilePrints("120\n55\n1\n0\n", """
            fun fact(n: Int): Int = if n <= 1 { 1 } else { n * fact(n - 1) }
            fun fib(n: Int): Int { if n < 2 { return n } else { return fib(n - 1) + fib(n - 2) } }
            fun even(n: Int): Boolean { if n == 0 { return true }; return odd(n - 1) }
            fun odd(n: Int): Boolean { if n == 0 { return false }; return even(n - 1) }
            fun main() { println(fact(5)); println(fib(10)); println(if even(10) { 1 } else { 0 }); println(if odd(10) { 1 } else { 0 }) }
        """)
        // 値を捨てる文と、Unit の関数
        assertFilePrints("i\nb\ns\nu\nu\nu\nend\n", """
            fun i(): Int { println("i"); return 1 }
            fun b(): Boolean { println("b"); return true }
            fun s(): String { println("s"); return "" }
            fun u() = println("u")
            fun v(): Unit = if true { u() } else { println("x") }
            fun w() { return (u()) }
            fun main() = end(); fun end() { i(); (b()); if true { s() } else { i() }; u(); v(); w(); println("end"); return; println("x") }
        """)
    }

    @Test
    fun `5_13 return を、いろいろな式の中に書く`() {
        fun f(body: String, vararg expected: Pair<String, Any>) {
            for ((argument, value) in expected) assertFilePrints("$value\n", "fun g(a: Int, s: String, b: Int): Int = a + b\nfun f(n: Int): Int {\n$body\n}\nfun main() { println(f($argument)) }")
        }
        f("var i = 0\nwhile true { i++; if i * i > n { return i } }", "10" to 4)
        f("do { return n } while true", "3" to 3)
        f("while n > 0 { return 1 }\nreturn@f 2", "1" to 1, "0" to 2)
        f("val x: Int = if n > 0 { n } else { return -1 }\nreturn x * 10", "2" to 20, "0" to -1)
        // 演算や引数の途中の値がスタックに残っている
        f("return 1 + n * (if n > 0 { 2 } else { return 7 })", "3" to 7, "0" to 7, "4" to 9)
        f("return g(1, \"a\", if n > 0 { n } else { return 7 })", "3" to 4, "0" to 7)
        f("return g(b = n, s = \"a\", a = if n > 0 { n } else { return 7 })", "3" to 6, "0" to 7)
        f("var t = 0; var i = 0\nwhile i < 5 { i++; t = g(t, \"a\", if i == n { continue } else { i }) }\nreturn t", "9" to 15, "2" to 13)
        f("var t = 0; while true { t = g(s = \"a\", b = t, a = if t > n { break } else { 2 }) }\nreturn t", "3" to 4)
        f("return return n", "3" to 3)
        f("if n > 0 && (if n > 5 { return 5 } else { true }) { return 1 }\nreturn 0", "9" to 5, "2" to 1, "0" to 0)
        f("g(1, return n, 2)", "3" to 3)
        // 条件や、論理演算の右
        f("val b = n > 0 && return 1\nreturn if b { 5 } else { 6 }", "1" to 1, "0" to 6)
        f("if n == 0 || return 2 { return 3 }\nreturn 4", "0" to 3, "1" to 2)
        f("while return n { }", "3" to 3)
        f("do { } while return n", "3" to 3)
        f("do { return n } while false", "3" to 3)
        f("var x = 10; x -= g(1, \"a\", 2); x *= g(x++, \"a\", 0); x += if x > n { g(1, \"a\", 0) } else { return -1 }\nreturn x", "3" to 50, "49" to -1)
        assertFileError("fun f(c: Boolean): Int { do { if c { continue }; return 1 } while false }", "}", "reach its end")
        f("val x: Int\nif n > 0 { x = 1 } else { return 0 }\nreturn x", "1" to 1, "0" to 0)
    }

    @Test
    fun `5_5_1 名前付き引数は、書いた順に評価する`() {
        val f = "fun t(n: Int): Int { println(n); return n }\nfun s(x: String): String { println(x); return x }\nfun f(a: Int, b: String, c: Boolean, d: Int): Int { println(b); println(c); return a - d }\n"
        for ((call, output) in listOf(
            "f(t(5), s(\"b\"), true, t(3))" to "5 b 3 b true 2",
            "f(d = t(3), c = true, b = s(\"b\"), a = t(5))" to "3 b 5 b true 2",
            "f(a = t(5), s(\"b\"), c = true, t(3))" to "5 b 3 b true 2",
            "f(t(5), d = t(3), c = 1 > 2, b = s(\"b\"))" to "5 3 b b false 2",
            "f(d = f(d = 1, a = 2, b = \"x\", c = true), a = f(3, d = 1, b = \"y\", c = true), b = \"z\", c = true)" to "x true y true z true 1",
        )) assertFilePrints(output.replace(" ", "\n") + "\n", "${f}fun main() { println($call) }")
        // 引数の中で、外側の変数に初めて代入する
        assertFilePrints("1\n8\n5\n", "fun f(a: Int, b: Int): Int { return a - b }\nfun main() {\nval x: Int\nval y = f(b = 2, a = if true { x = 5; val z = 3; z } else { x = 6; 0 })\nval w = 8\nprintln(y); println(w); println(x)\n}")
        val g = "fun g(x: Int, y: Int): Int = x\n"
        for ((call, at, message) in listOf(
            Triple("g(1)", "g(1)", "no argument for 'y'"), Triple("g()", "g()", "no argument for 'x', 'y'"), Triple("g(1, 2, 3)", "3", "Too many arguments"),
            Triple("g(1, z = 2)", "z", "no parameter 'z'"), Triple("g(1, x = 2)", "x = 2", "already has an argument"), Triple("g(y = 1, 2)", "2", "needs a name"),
            Triple("g(1, 2, x = 3)", "x = 3", "already has an argument"), Triple("g(1, *2)", "*2", "vararg"), Triple("g<Int>(1, 2)", "g<Int>(1, 2)", "no type parameters"),
            Triple("g(1, 2) { }", "{ }", "no parameter for a lambda"), Triple("g(1, \"a\")", "\"a\"", "String, but Int is expected"),
            Triple("g(1, println(1))", "println(1)", "Unit, but Int is expected"), Triple("g(9223372036854775808, 1)", "9223372036854775808", "does not fit in Int"),
        )) assertFileError("${g}fun main() { $call }", at, message)
    }

    @Test
    fun `5_5_4 同じ名前の関数から選ぶ`() {
        val f = "fun f(x: Int) { println(\"Int\") }\nfun f(x: String) { println(\"String\") }\nfun f(x: Int, y: Int) { println(\"2\") }\nfun f() { println(\"0\") }\nfun f(a: String, b: Int) { println(\"SI\") }\nfun f(b: Int, a: String) { println(\"IS\") }\n"
        assertFilePrints("Int\nString\n2\n0\nSI\nIS\n2\n", "${f}fun main() { f(1); f(\"a\"); f(1, 2); f(); f(\"a\", b = 1); f(1, \"a\"); f(y = 1, x = 2) }")
        assertFileError("${f}fun main() { f(true) }", "f(true)", "types Boolean")
        assertFileError("${f}fun main() { f(1, 2, 3) }", "f(1, 2, 3)", "None of the functions")
        assertFileError("${f}fun main() { f(a = \"a\", b = 1) }", "f(a = \"a\", b = 1)", "ambiguous")
        assertFileError("${f}fun main() { f(return) }", "f(return)", "ambiguous")
        // 同じパッケージの関数は、標準の println より先に調べる。当てはまらなければ、標準のものを使う(5.5.2)
        assertFilePrints("mine\na\n", "fun println(x: Int) { println(\"mine\") }\nfun main() { println(1); println(\"a\") }")
        assertFilePrints("mine\na\n", "fun println() { println(\"mine\") }\nfun main() { println(); println(\"a\") }")
        // 変数は、呼び出しの候補にならない
        assertFilePrints("3\n", "fun f(x: Int): Int = x\nfun main() { val f = 3; println(f(f)) }")
    }

    @Test
    fun `7_2_5 と 7_4 と 7_5_1 関数の宣言の誤り`() {
        val duplicate = "fun f(x: Int) { }\nfun f(y: Int): Int = 1"
        assertEquals(duplicate.lastIndexOf("f("), compile(duplicate).errors.single().start)
        assertFileError("fun f(x: Int, x: String): Int = x + 1", "x", "already declared")
        assertFileError("fun f(x: Int, x: String) { }", "x", "already declared")
        assertFileError("fun f(x: Int)", "fun f(x: Int)", "needs a body")
        assertFileError("fun f(x: Int) { x = 1 }", "x", "is a parameter")
        assertFileError("fun f(x: Int) { x++ }", "x", "is a parameter")
        assertFileError("fun f(x: Int) { return; x += 1 }", "x", "is a parameter")
        assertFilePrints("2\n1\n", "fun f(x: Int) { if true { val x = 2; println(x) }; println(x) }\nfun main() { f(1) }")
        assertFilePrints("2\n", "fun f(x: Int) { val x = 2; println(x) }\nfun main() { f(1) }")
        assertFileError("public public fun f() { }", "public", "more than once")
        assertFileError("public private fun f() { }", "private", "together with 'public'")
        for (word in listOf("protected", "open", "abstract", "override", "const", "data", "sealed", "enum")) assertFileError("$word fun f() { }", word, "top-level function")
        for (word in listOf("infix", "operator")) assertFileError("$word fun plus(x: Int) { }", word, "extension function")
        val parameters = (1..128).joinToString { "x$it: Int" }
        assertFileError("fun f($parameters) { }", "f", "too many parameters")
        assertEquals(emptyList(), compile("fun f(${(1..127).joinToString { "x$it: Int" }}, y: Boolean) { }").errors)
        val name = "あ".repeat(21_846)
        assertFileError("fun $name() { }", name, "too long")
    }

    @Test
    fun `6_1_2 と 5_13 戻り値の誤り`() {
        for (body in listOf("", "println(1)", "if x > 0 { return 1 }", "while x > 0 { return 1 }", "while true { if x > 0 { break }; return 1 }", "x > 0 && return 1".let { "val b = $it" })) {
            val text = "fun f(x: Int): Int { $body }"
            val error = compile(text).errors.single()
            assertEquals(text.length - 1 to text.length, error.start to error.end, body)
            assertTrue("reach its end" in error.message, body)
        }
        assertFileError("fun f(): Int {\nreturn\n1\n}", "1", "same line as 'return'")
        assertEquals(2, compile("fun f(): Int { return; 1 }").errors.size)
        assertFileError("fun f(x: Int): Int = x\nfun main() {\nval a = f\n(1)\nprintln(a)\n}", "(1)", "to call 'f'")
        assertFileError("fun f(x: Int): Int = x\nfun main() {\nf\n(1)\n}", "(1)", "to call 'f'")
        assertEquals(2, compile("fun f(x: Int): Int = x\nfun main() { val a = f; (1) }").errors.size)
        assertFileError("fun f(x: Int): Int = x\nfun main() { println(f) }", "f", "'f' is a function")
        assertFileError("fun g(): Int = 1\nfun f(): Int {\nreturn\ng()\n}", "return", "needs a value of the type Int")
        assertFileError("fun f(): Int { return }", "return", "needs a value of the type Int")
        assertFileError("fun f(): Int { return \"a\" }", "\"a\"", "String, but Int is expected")
        assertFileError("fun f(): Int = \"a\"", "\"a\"", "String, but Int is expected")
        assertFileError("fun f(): Int = println(1)", "println(1)", "Unit, but Int is expected")
        assertFileError("fun f(): Int = if true { println(1) } else { 1 }", "println(1)", "Unit, but Int is expected")
        assertFileError("fun g(): String = \"\"\nfun f(): Int = if true { g() } else { 1 }", "g()", "String, but Int is expected")
        assertFileError("fun f(x: Int) { return x }", "x", "Int, but Unit is expected")
        assertFileError("fun f(): Unit = 1", "1", "Int, but Unit is expected")
        assertFileError("fun g(): Int = 1\nfun f(): Unit = g()", "g()", "Int, but Unit is expected")
        assertFileError("fun f(x: Int) = if x > 0 { 1 } else { return 2 }", "return 2", "write the return type")
        assertFileError("fun f() { return@g }", "return@g", "label 'g'")
        assertFileError("fun f(): Int { while true { return@f \"a\" } }", "\"a\"", "String, but Int is expected")
    }

    @Test
    fun `3_14 戻り値の型の推論`() {
        assertFilePrints("5\n", "fun main() = println(a())\nfun a() = b() + 1\nfun b() = c(true)\nfun c(x: Boolean) = if x { 4 } else { 3 }")
        assertFileError("fun f(n: Int) = if n <= 1 { 1 } else { n * f(n - 1) }", "f", "write the return type")
        fun names(text: String) = compile(text).errors.map { text.substring(it.start, it.end) to ("depends on itself" in it.message) }
        // 循環に入っていない関数は、報告しない
        assertEquals(listOf("a" to true, "b" to true), names("fun c() = a()\nfun a() = b()\nfun b() = a()\nfun main() { println(c()); println(a() + 1) }"))
        assertEquals(listOf("a" to true), names("fun a() = a() + a()"))
        for (text in listOf("fun b() = c() + d()\nfun c() = b()\nfun d() = c()", "fun d() = c()\nfun b() = c() + d()\nfun c() = b()", "fun c() = b()\nfun d() = c()\nfun e() = 1 + d()\nfun b() = c() + d()")) {
            assertEquals(setOf("b" to true, "c" to true, "d" to true), names(text).toSet(), text) // 宣言の順によらない
        }
        assertEquals(listOf("nope" to false), names("fun a() = nope + b() + c()\nfun b() = 1\nfun c() = b()")) // やり直しても、重ねて報告しない
        assertEquals(3_000, names((0..<3_000).joinToString("\n") { "fun f$it() = f${(it + 1) % 3_000}()" }).size)
        assertFilePrints("1\n", "fun a() = b()\nfun b(): Int = if true { 1 } else { a() }\nfun main() { println(a()) }")
        assertFilePrints("1\n", "fun f(x: String) = f(1)\nfun f(x: Int) = x\nfun main() { println(f(\"\")) }")
        val chain = (1..3_000).joinToString("\n") { "fun f$it() = " + "(".repeat(20) + "f${it + 1}()" + ")".repeat(20) }
        assertFilePrints("1\n", "$chain\nfun f3001() = 1\nfun main() { println(f1()) }")
    }

    @Test
    fun `関数の中の panic の行`() {
        val f = "fun f(x: Int): Int = x\n"
        for (use in listOf("x += f(1)", "f(x + 1)", "f(x++)", "f(x) + 1".let { "println($it)" }, "println(-f(-x - 1))", "f(1 / f(0))")) {
            assertIs<ArithmeticException>(execute(compile("${f}fun main() { var x = 9223372036854775807; $use }")).second, use)
        }
        val text = "fun f(x: Int): Int {\n  return x + 1\n}\nfun main() {\n  println(1)\n  f(\n    9223372036854775807)\n}"
        val (output, panic) = execute(compile(text))
        assertIs<ArithmeticException>(panic)
        assertEquals("1\n", output)
        assertEquals(listOf("f" to 2, "main" to 6), panic.stackTrace.filter { it.fileName == "hello.grlc" }.take(2).map { it.methodName to it.lineNumber })
    }

    @Test
    fun `8_4 Java から見た関数`() {
        val text = "fun f(a: Int, b: Boolean, s: String): String { println(\"body\"); return s }\ninternal fun g(s: String, t: String) { }\nprivate fun h(s: String) { }\nprivate fun main() { h(\"\") }"
        val type = load(compile(text))
        assertEquals("", run(compile(text)))
        val methods = type.declaredMethods.associateBy { it.name + it.parameterCount }
        val f = methods.getValue("f3")
        assertEquals(listOf(Long::class.java, Boolean::class.java, String::class.java, String::class.java), f.parameterTypes.toList() + f.returnType)
        assertEquals(Modifier.PUBLIC or Modifier.STATIC, f.modifiers)
        assertEquals(Modifier.PUBLIC or Modifier.STATIC, methods.getValue("g2").modifiers)
        assertEquals(Modifier.PRIVATE or Modifier.STATIC, methods.getValue("h1").modifiers)
        assertEquals(Modifier.PRIVATE or Modifier.STATIC, methods.getValue("main0").modifiers)
        // 8.4.9。本体より先に、引数の順に調べる
        fun panicOf(name: String, vararg arguments: Any?): Throwable? = try {
            methods.getValue(name).apply { isAccessible = true }.invoke(null, *arguments)
            null
        } catch (e: InvocationTargetException) {
            e.targetException
        }
        val saved = System.out
        val output = ByteArrayOutputStream()
        System.setOut(PrintStream(output, true, Charsets.UTF_8))
        val panic = try {
            panicOf("f3", 1L, true, null)
        } finally {
            System.setOut(saved)
        }
        assertIs<NullPointerException>(panic)
        assertEquals("" to 1, output.toString(Charsets.UTF_8) to lineOf(panic))
        assertTrue("'s'" in panic.message!! && "'f'" in panic.message!!)
        assertTrue("'s'" in panicOf("g2", null, null)!!.message!!)
        assertTrue("'t'" in panicOf("g2", "", null)!!.message!!)
        assertNull(panicOf("h1", null))
    }

    @Test
    fun `main 関数のないファイルもクラスになる`() {
        val result = compile("fun f(x: Int, s: String): Int {\n  val y = x\n  return y\n}")
        assertNull(result.mainClass)
        assertEquals(setOf("HelloGarlic"), result.classes.keys)
        val type = MemoryClassLoader(result.classes).loadClass("HelloGarlic")
        assertEquals(listOf("f"), type.declaredMethods.map { it.name })
        assertEquals(7L, type.declaredMethods.single().invoke(null, 7L, ""))
        val code = ClassFile.of().parse(result.classes.values.single()).methods().single().findAttribute(Attributes.code()).get()
        val table = code.findAttribute(Attributes.localVariableTable()).get().localVariables()
        assertEquals(listOf("x:0:0", "s:2:0"), table.filter { it.startPc() == 0 }.map { "${it.name().stringValue()}:${it.slot()}:${it.startPc()}" }.sortedBy { it.substringAfter(":") })
        assertTrue(table.any { it.name().stringValue() == "y" && it.slot() == 3 })
        // 引数のない main があれば、ほかの main は、ふつうの関数
        assertFilePrints("1\n", "fun main(x: Int): Int = x\nfun main() { println(main(1)) }")
    }

    @Test
    fun `大きすぎる関数だけを報告する`() {
        val big = "println(1)\n".repeat(10_000)
        val text = "fun f() {\n$big}\nfun g() { }\nfun h() {\n$big}"
        assertEquals(listOf("f", "h"), compile(text).errors.map { text.substring(it.start, it.end) })
        // 128 個の名前と、9 個の引数の型の 512 通りの組み合わせ
        fun methods(count: Int) = (0..<count).joinToString("\n") { i ->
            "fun f${i / 512}(" + (0..<9).joinToString { "p$it: " + if (i shr it and 1 == 0) "Int" else "Boolean" } + ") { }"
        }
        val fits = compile(methods(65_534) + "\nfun g() { }")
        assertEquals("HelloGarlic", MemoryClassLoader(fits.classes).loadClass("HelloGarlic").name) // 数が多いので、ClassFile.verify は使わない
        assertTrue("The file is too large" in compile(methods(65_536)).errors.single().message)
        val constants = (0..<5).joinToString("\n") { k -> "fun f$k() {\n" + (1..7_000).joinToString("\n") { "println(${k * 7_000 + it + 1})" } + "\n}" }
        assertTrue("The file is too large" in compile(constants).errors.single().message)
    }

    @Test
    fun `ブロックの中のローカル変数の表`() {
        val result = compile("fun main() {\nval a = 1\nif a > 0 {\nval b = \"x\"\nprintln(b)\n} else {\nval d = true\nprintln(d)\n}\nval e = 2\nprintln(e)\n}")
        assertEquals("x\n2\n", run(result))
        val table = codeOf(result).findAttribute(Attributes.localVariableTable()).get().localVariables()
        assertEquals(setOf("a:J:0", "b:Ljava/lang/String;:2", "d:Z:2", "e:J:2"), table.map { "${it.name().stringValue()}:${it.type().stringValue()}:${it.slot()}" }.toSet())
    }

    @Test
    fun `ローカル変数の表`() {
        val result = compile("fun main() {\n  val a = 1\n  val unused: Int\n  var s: String\n  s = \"b\"\n  println(s)\n}")
        assertEquals("b\n", run(result))
        val table = codeOf(result).findAttribute(Attributes.localVariableTable()).get().localVariables()
        assertEquals(listOf("a:J:0", "s:Ljava/lang/String;:2"), table.map { "${it.name().stringValue()}:${it.type().stringValue()}:${it.slot()}" })
    }

    @Test
    fun `ローカル変数が多すぎる main はエラーにする`() {
        val declarations = (1..40_000).joinToString("\n") { "val x$it = 1" }
        assertTrue("too large" in compile("fun main() {\n$declarations\n}").errors.single().message)
    }

    @Test
    fun `main は 1 つだけ`() {
        val result = compile("fun main() { }\nfun main() { }")
        assertEquals(19, result.errors.single().start) // 2 つ目の名前
        assertTrue("already declared" in result.errors.single().message)
        assertNull(compile("").mainClass)
        assertEquals(emptyList(), compile("").errors)
    }

    @Test
    fun `構文の誤りがあれば、それだけを報告する`() {
        assertFileError("fun main() { println(1 }\nval x = 1", "}", "')'")
    }

    @Test
    fun `大きすぎる main はエラーにする`() {
        val fits = compile("fun main() {\n" + "println(1)\n".repeat(9_000) + "}")
        assertEquals(9_000, run(fits).lines().size - 1)
        val constants = (2..33_001).joinToString("\n") { "println($it)" } // 定数の種類も多すぎる
        val farJumps = "var n = 0\nwhile n < 9 {\n" + "if n >= 0 { n++ }\n".repeat(6_000) + "}"
        for (body in listOf("println(1)\n".repeat(10_000), constants, farJumps)) {
            assertTrue("too large" in compile("fun main() {\n$body\n}").errors.single().message)
        }
    }

    @Test
    fun `8_4_1 ファイルクラスの名前`() {
        val names = mapOf(
            "util.grlc" to "UtilGarlic", "my-util.grlc" to "My_utilGarlic", "case.grlc" to "CaseGarlic", "1a.grlc" to "_1aGarlic",
            "a.b.grlc" to "A_bGarlic", "Already.grlc" to "AlreadyGarlic", "_x.grlc" to "_xGarlic", "日本.grlc" to "日本Garlic", "élan.grlc" to "élanGarlic", "-a.grlc" to "_aGarlic",
        )
        for ((file, name) in names) assertEquals(name, FileClass.nameOf(file), file)
        if (File.separatorChar == '/') assertEquals("A_b_cGarlic", compile("fun main() { }", "a b\\c.grlc").mainClass)
        assertEquals("HelloGarlic", compile("fun main() { }", "/tmp/a.b/hello.grlc").mainClass)
    }

    @Test
    fun `クラスとメソッドの形`() {
        val result = compile("fun main() {\n  println(1)\n\n  println(\n    2)\n}\n", "dir/hello.grlc")
        val main = load(result)
        assertEquals(Modifier.PUBLIC or Modifier.FINAL, main.modifiers)
        assertEquals(setOf("main()", "main(String[])"), main.declaredMethods.map { m -> "main(" + m.parameterTypes.joinToString { it.simpleName } + ")" }.toSet())
        for (method in main.declaredMethods) {
            assertEquals(Void.TYPE, method.returnType)
            assertEquals(method.parameterCount == 1, method.isSynthetic)
            assertTrue(Modifier.isPublic(method.modifiers) && Modifier.isStatic(method.modifiers))
        }

        val model = ClassFile.of().parse(result.classes.values.single())
        assertEquals(65, model.majorVersion())
        assertEquals(0, model.minorVersion())
        assertEquals("hello.grlc", model.findAttribute(Attributes.sourceFile()).get().sourceFile().stringValue())
        val annotations = model.findAttribute(Attributes.runtimeVisibleAnnotations()).get().annotations()
        assertEquals(listOf("Lorg/jspecify/annotations/NullMarked;"), annotations.map { it.className().stringValue() })
        assertEquals(listOf(2, 4, 6), linesOf(result))
    }

    /** [line] 行目(本体の 1 行目が 1)で [type] の例外が出て、メッセージが [message] を含み、それまでの出力が [output] であること */
    private fun assertPanics(type: Class<out Throwable>, body: String, line: Int, message: String, output: String = "") {
        val (actual, panic) = execute(compile("fun main() {\n$body\n}"))
        assertTrue(type.isInstance(panic), "$body: $panic")
        assertTrue(message in panic!!.message!!, "$body: ${panic.message}")
        assertEquals(output to line + 1, actual to lineOf(panic), body)
    }

    private val outOfBounds = IndexOutOfBoundsException::class.java

    @Test
    fun `3_4 配列の作成と要素`() {
        assertPrints("0\nfalse\n\n3\n2\n0\n", "val a = Array<Int>(3)\nval b: Array<Boolean> = Array<Boolean>(2)\nval c = Array<String>(1)\nprintln(a[2]); println(b[1]); println(c[0])\nprintln(a.size); println((b).size); println(Array<String>(0).size)")
        assertPrints("7\n0\ntrue\nx\n", "val a = Array<Int>(2); val b = Array<Boolean>(2); val c = Array<String>(2)\na[1] = 7; (b[0]) = true; (c)[1] = \"x\"\nprintln(a[1]); println(a[0]); println(b[0]); println(c[1])")
        assertPrints("true\n", "println(Array<String>(1)[0] == \"\")")
        // 配列は参照なので、同じ配列を指す変数から変更が見える
        assertPrints("5\ntrue\nfalse\n", "val a = Array<Int>(1); val b = a\nb[0] = 5\nprintln(a[0]); println(a == b); println(a == Array<Int>(1))")
        assertPrints("3\n1\n", "val c = true\nval a = if c { Array<Int>(3) } else { Array<Int>(1) }\nprintln(a.size)\nprintln((if c { Array<Boolean>(1) } else { return }).size)")
        assertPrints("4\n", "val a = Array<Int>(3); a[0] = 1; a[1] = 2; a[2] = 4\nprintln(a[a[a[0]]])")
        assertFilePrints("9\nab\n", "fun set(xs: Array<Int>, i: Int): Array<Int> { xs[i] = 9; return xs }\nfun f(s: Array<String>) = s[0]\nfun main() { println(set(Array<Int>(2), 1)[1]); val s = Array<String>(1); s[0] = \"ab\"; println(f(s)) }")
        assertFilePrints("I\nB\n", "fun f(x: Array<Int>) { println(\"I\") }\nfun f(x: Array<Boolean>) { println(\"B\") }\nfun main() { f(Array<Int>(1)); f(Array<Boolean>(1)) }")
        // 同じ名前の関数があっても、型引数を書けば配列になる
        assertFilePrints("1\n0\n", "fun Array(n: Int): Int = n\nfun main() { println(Array(1)); println(Array<Int>(1)[0]) }")
        assertTrue(run(compile("fun main() { println(Array<Int>(1)) }")).startsWith("[J@"))
        assertPrints("0\n0\n", "var n = 0\nArray<Int>(3)\nprintln(n); n++\nprintln(Array<Int>(1)[0])")
    }

    @Test
    fun `3_4_4 配列のサイズの検査`() {
        for (n in listOf("-1", "-9223372036854775808", "-4294967296", "-4294967295", "-2147483649")) {
            for (type in listOf("Int", "String")) assertPanics(NegativeArraySizeException::class.java, "val n = $n\nval a = Array<$type>(n)", 2, n)
        }
        for (n in listOf("2147483648", "4294967296", "4294967297", "9223372036854775807")) {
            for (type in listOf("Int", "Boolean")) assertPanics(IllegalArgumentException::class.java, "val n = $n\nval a = Array<$type>(\nn)", 2, n)
        }
        // 途中の値がスタックに残っていても同じ
        assertPanics(NegativeArraySizeException::class.java, "println(1 + Array<Int>(-1).size)", 1, "-1")
    }

    @Test
    fun `4_8 添字は、どの書き方でも 64 ビットのまま調べる`() {
        val uses = listOf("println(xs[i])", "xs[i] = 1", "xs[i] += 1", "xs[i] -= 1", "xs[i]++", "--xs[i]", "println(xs[i]++)", "println(++xs[i])", "val y = 1 + xs[i] * 2", "if xs[i] == 0 { }", "for k in 0 .. xs[i] { }", "xs[xs[i]] = 0")
        for (i in listOf("3", "-1", "4294967296", "4294967298", "-4294967296", "2147483648", "-2147483648", "9223372036854775807", "-9223372036854775808")) {
            for (use in uses) assertPanics(outOfBounds, "val xs = Array<Int>(3)\nval i = $i\n$use", 3, i)
        }
        for (type in listOf("Boolean" to "true", "String" to "\"a\"")) {
            for (use in listOf("println(xs[i])", "xs[i] = ${type.second}")) assertPanics(outOfBounds, "val xs = Array<${type.first}>(3)\nval i = 4294967296\n$use", 3, "4294967296")
        }
        assertPanics(outOfBounds, "val xs = Array<Int>(0)\nprintln(\nxs[0])", 3, "0")
    }

    @Test
    fun `6_4 配列の要素への代入の順序`() {
        val f = "fun t(n: Int): Int { println(n); return n }\nfun a(xs: Array<Int>): Array<Int> { println(\"a\"); return xs }\n"
        fun check(expected: String, body: String) = assertFilePrints(expected.replace(" ", "\n") + "\n", "${f}fun main() { val xs = Array<Int>(3); $body }")
        check("a 1 5 5", "a(xs)[t(1)] = t(5); println(xs[1])")
        check("a 1 5 12", "xs[1] = 7; a(xs)[t(1)] += t(5); println(xs[1])")
        check("a 1 1", "a(xs)[t(1)]++; println(xs[1])")
        check("a 1 0 a 1 2 a 1 2 a 1 0 0", "println(a(xs)[t(1)]++); println(++a(xs)[t(1)]); println(a(xs)[t(1)]--); println(--a(xs)[t(1)]); println(xs[1])")
        check("5 1", "xs[0] = 1; xs[0] += if true { xs[0] = 100; 4 } else { 0 }; println(xs[0]); println(xs[0 + 0] - 4)") // 右辺より先に読む
        check("20 -3 6 2 0", "xs[0] = 10; xs[0] *= 2; println(xs[0]); xs[1] -= 3; println(xs[1]); xs[1] *= -2; println(xs[1]); xs[1] /= 3; println(xs[1]); xs[1] %= 2; println(xs[1])")
        check("3 7", "val i = xs.size; xs[xs[0]++] = xs[0] + 6; println(i); println(xs[0])") // 添字は、右辺より先に評価する
        // 代入では、右辺を評価した後に添字を調べる。複合代入では、前に調べる
        for ((use, output) in listOf("xs[3] = t(5)" to "5\n", "xs[3] += t(5)" to "", "xs[t(3)] = t(5)" to "3\n5\n", "xs[t(3)] -= t(5)" to "3\n")) {
            val (actual, panic) = execute(compile("${f}fun main() { val xs = Array<Int>(3); $use }"))
            assertIs<IndexOutOfBoundsException>(panic, use)
            assertEquals(output, actual, use)
        }
        assertIs<ArithmeticException>(execute(compile("fun main() { val xs = Array<Int>(3); xs[3] = 1 / xs[0] }")).second)
        for (use in listOf("xs[0] += 1", "xs[0]++", "++xs[0]", "println(xs[0]++)", "println(++xs[0])", "xs[0] *= 2", "xs[0] -= -1")) {
            assertPanics("val xs = Array<Int>(1)\nxs[0] = 9223372036854775807\n$use", 3)
        }
        // 途中の値を積んだまま抜ける
        assertPrints("0\n6\n", "val xs = Array<Int>(1)\nwhile true { xs[0] = 5 + (if xs[0] == 0 { break } else { 1 }) }\nprintln(xs[0])\nvar n = 0\nwhile true { xs[0] += if n > 3 { break } else { n++; n - 1 } }\nprintln(xs[0])")
        assertPrints("0\n", "val xs = Array<Int>(1)\nwhile true { xs[if true { break } else { 0 }] = 1 }\nwhile true { println(xs[if true { break } else { 0 }]) }\nwhile true { xs[if true { break } else { 0 }]++ }\nprintln(xs[0])")
    }

    @Test
    fun `配列の誤り`() {
        val xs = "val xs = Array<Int>(3)\n"
        assertError("${xs}xs[\"a\"] = 1", "\"a\"", "is String, but Int is expected")
        assertError("${xs}xs[0] = \"a\"", "\"a\"", "is String, but Int is expected")
        assertError("${xs}xs[0] += \"a\"", "xs[0] += \"a\"", "'+=' cannot be applied to Int and String")
        assertError("${xs}println(xs[true])", "true", "is Boolean, but Int is expected")
        assertError("${xs}println(xs[9223372036854775808])", "9223372036854775808", "does not fit in Int")
        assertError("${xs}println(xs[0, 1])", "xs[0, 1]", "exactly one index")
        assertError("${xs}xs[0]", "xs[0]", "not used")
        assertError("${xs}xs.size", "xs.size", "not used")
        for (use in listOf("xs.size = 3", "xs.size += 1", "xs.size++", "(xs.size) = 3")) assertError("$xs$use", "xs.size", "cannot be changed")
        assertError("val b = Array<Boolean>(1)\nb[0]++", "b[0]++", "'++' cannot be applied to Boolean")
        assertError("val b = Array<Boolean>(1)\nb[0] += true", "b[0] += true", "cannot be applied to Boolean and Boolean")
        assertError("val s = \"abc\"\ns[0] = \"x\"", "s[0]", "String cannot be changed")
        assertError("val n = 1\nprintln(n[0])", "n[0]", "no elements to index")
        assertError("${xs}xs = Array<Int>(1)", "xs", "declare it with 'var'")
        assertError("val ys: Array<Int>\nys[0] = 1", "ys", "not been assigned")
        assertError("val ys: Array<Boolean> = Array<Int>(1)", "Array<Int>(1)", "Array<Int>, but Array<Boolean> is expected")
        assertError("${xs}println(xs == Array<Boolean>(1))", "xs == Array<Boolean>(1)", "Array<Int> and Array<Boolean>")
        assertError("${xs}println(xs + 1)", "xs + 1", "cannot be applied to Array<Int> and Int")
        assertError("val a = Array<Int>()", "Array<Int>()", "no argument for the size")
        assertError("val a = Array<Int, Int>(1)", "Array<Int, Int>(1)", "one type parameter")
        assertError("val a = Array<out Int>(1)", "out Int", "projection")
        assertError("val a = Array<*>(1)", "*", "projection")
        assertError("val a = Array<Int>(\"a\")", "\"a\"", "is String, but Int is expected")
        assertError("nope[0] = 1", "nope", "cannot be found")
        assertError("nope[0] += 1", "nope", "cannot be found")
        assertError("println(nope[0][1])", "nope", "cannot be found")
        assertError("${xs}xs[0] = nope", "nope", "cannot be found")
        assertError("val a = nope[0]\nprintln(a + 1)\nfor x in a { println(x + 1) }", "nope", "cannot be found")
        // 誤りの後も、残りの部分を調べる
        for (creation in listOf("Array<*>", "Array<Int, Int>")) assertEquals(2, compile("fun main() { val a = $creation(nope) }").errors.size, creation)
        for (use in listOf("Array<out Int>(@)", "Array<Int, Int>(@)", "nope[0].size[@]")) {
            val index = "if true { x = 1; 1 } else { return }"
            assertEquals(1, compile("fun main() {\nval x: Int\nval a = ${use.replace("@", index)}\nprintln(x)\n}").errors.size, use)
        }
        // 対応していない演算子の関数があれば、それだけを報告する
        for ((operator, use) in listOf("set(i: Int, v: Int) { }" to "n[0] = 1", "get(i: Int): Int = 1" to "println(n[0])", "set(i: Int, v: Int) { }" to "n[0] += 1", "get(i: Int): Int = 1" to "n[0]++")) {
            assertFileError("operator fun Int.$operator\nfun main() { val n = 1; $use }", "Int", "not yet supported")
        }
        assertEquals(2, compile("operator fun Int.get(i: Int): Int = 1\nfun main() { val n = 1; n[0] = 1 }").errors.size)
        for (declaration in listOf("fun main(args: Array<String>): Int = 1", "fun main(args: Array<String>) { }\nfun main() { }")) assertFileError(declaration, "Array<String>", "not yet supported")
        assertTrue(compile("fun main() {\n${xs}println(xs" + "[0]".repeat(20_000) + ")\n}").errors.size == 1)
    }

    @Test
    fun `6_5_1 範囲の for`() {
        assertPrints("0\n1\n2\n", "for i in 0 ..< 3 { println(i) }")
        assertPrints("0\n1\n2\n", "for i in (0 .. 2) { println(i) }")
        assertPrints("end\n", "for i in 0 ..< 0 { println(i) }\nfor i in 1 .. 0 { println(i) }\nfor i in 5 ..< -5 { println(i) }\nfor i in 9223372036854775807 .. -9223372036854775808 { println(i) }\nprintln(\"end\")")
        assertPrints("-1\n0\n5\n", "for i: Int in -1 .. 0 { println(i) }\nfor i in 5 .. 5 { println(i) }")
        assertPrints("hi\nhi\nhi\n", "for _ in 0 ..< 2 { println(\"hi\") }\nfor _ in 0 .. 0 { println(\"hi\") }")
        // 端の値で終わる
        assertPrints("9223372036854775806\n9223372036854775807\n9223372036854775806\n", "val m = 9223372036854775807\nfor i in m - 1 .. m { println(i) }\nfor i in m - 1 ..< m { println(i) }")
        assertPrints("-9223372036854775808\n-9223372036854775808\n", "val m = -9223372036854775808\nfor i in m .. m { if i == m { println(i); continue } }\nfor i in m ..< m + 1 { println(i) }")
        // 両端は、左から 1 回だけ評価する。後で変数を変えても、回数は変わらない
        assertFilePrints("1\n3\nx\nx\nx\n10\n", "fun t(n: Int): Int { println(n); return n }\nfun main() { for _ in t(1) .. t(3) { println(\"x\") }; var n = 2; for _ in 0 ..< n { n += 4 }; println(n) }")
        assertPrints("0\n2\n", "for i in 0 ..< 10 {\nif i == 1 { continue }\nif i == 3 { break }\nprintln(i)\n}")
        assertPrints("0\n2\n", "for i in 0 .. 9 {\nif i == 1 { continue }\nif i == 3 { break }\nprintln(i)\n}")
        assertPrints("0\n10\n", "outer@ for i in 0 ..< 3 {\nfor j in 0 ..< 3 {\nif j == 1 { continue@outer }\nif i == 2 { break@outer }\nprintln(i * 10 + j)\n}\n}")
        assertPrints("45\n", "var sum = 0\nfor i in 0 ..< 10 { sum += i }\nprintln(sum)")
        assertPrints("7\n", "println(1 + (if true { var s = 0; for i in 0 .. 3 { s = s + (if i == 0 { continue } else { i }) }; s } else { 0 }))")
        assertPrints("1\n2\n8\n", "val i = 8\nfor i in 1 .. 2 { val i = i; println(i) }\nprintln(i)")
        assertPrints("end\n", "while true { for i in 0 ..< (if true { break } else { 1 }) { println(i) } }\nwhile true { for i in (if true { break } else { 0 }) .. 1 { } }\nprintln(\"end\")")
        assertPanics("for i in 0 ..< 3 {\nval m = 9223372036854775807\nprintln(m + (i + 1)) }", 3)
        assertPanics("println(1)\nval m = 9223372036854775807\nfor i in 0 ..< m + 1 { }", 3, "1\n")
    }

    @Test
    fun `6_5_1 配列の for`() {
        val xs = "val xs = Array<Int>(3)\nxs[1] = 1; xs[2] = 2\n"
        assertPrints("0\n1\n9\n", "${xs}for x in xs { if x == 0 { xs[2] = 9 }; println(x) }") // 要素は、各回の始めに読む
        assertPrints("0\n1\n2\n5\n", "var ${xs.substring(4)}for x in xs { xs = Array<Int>(5); println(x) }\nprintln(xs.size)")
        assertPrints("a\n\n", "val s = Array<String>(2); s[0] = \"a\"\nfor x: String in s { println(x) }")
        assertPrints("true\n", "val b = Array<Boolean>(9); b[4] = true\nfor x in b { if x { println(x) } }")
        assertPrints("end\n", "for x in Array<Int>(0) { println(x) }\nprintln(\"end\")")
        assertPrints("1\n", "${xs}for x in xs { if x == 0 { continue }; if x == 2 { break }; println(x) }")
        assertPrints("n\nn\nn\n", "${xs}for _ in xs { println(\"n\") }")
        assertPrints("4\n", "${xs}var n = 0\nouter@ for a in xs { for b in xs { if b > a { continue@outer }; if a + b > 2 { break@outer }; n++ } }\nprintln(n)")
        assertFilePrints("m\n0\n0\n", "fun m(): Array<Int> { println(\"m\"); return Array<Int>(2) }\nfun main() { for x in m() { println(x) } }")
        // ローカル変数が 255 個を超えても、添字を進められる
        assertPrints("0\n1\n2\n", (1..200).joinToString("\n") { "val v$it = $it" } + "\n${xs}for x in xs { println(x) }")
        assertFilePrints("2\n-1\n", "fun find(xs: Array<Int>, x: Int): Int { var i = 0; for a in xs { if a == x { return i }; i++ }; return -1 }\nfun main() { ${xs.replace("\n", ";")} println(find(xs, 2)); println(find(xs, 5)) }")
    }

    @Test
    fun `6_5_1 for の誤りと、代入の有無`() {
        assertError("for i in 0 ..< 3 { i += 1 }", "i", "the variable of a 'for'")
        assertError("for i in 0 ..< 3 { i = 1 }", "i", "the variable of a 'for'")
        assertError("for i in 0 ..< 3 { i++ }", "i", "the variable of a 'for'")
        assertError("for i in 10 { println(i + 1) }", "10", "has no elements")
        assertError("for x: String in Array<Int>(1) { println(x == \"a\") }", "String", "The type of the elements is Int")
        assertError("for i in 0 ..< \"a\" { println(i) }", "0 ..< \"a\"", "cannot be applied to Int and String")
        assertError("for i in 0 ..< 9223372036854775808 { }", "9223372036854775808", "does not fit in Int")
        assertError("for i in 0 ..< 3 { }\nprintln(i)", "i", "cannot be found")
        assertError("for i in 0 ..< i { }", "i", "cannot be found")
        assertError("for i in nope { println(i + 1) }", "nope", "cannot be found")
        assertError("for i in 0 ..< 3 { println(nope) }", "nope", "cannot be found")
        assertError("for i in 0 ..< (if true { break } else { 1 }) { }", "break", "not in the body of a loop")
        assertError("val x: Int\nfor i in 0 ..< 3 { x = i }", "x", "earlier iteration of the loop")
        assertError("var x: Int\nfor i in 0 ..< 3 { x = i }\nprintln(x)", "x", "may not have been assigned")
        assertError("var x: Int\nfor i in 0 ..< 3 { x = i; break }\nprintln(x)", "x", "may not have been assigned")
        assertError("val x: Int\nwhile true { for i in 0 ..< (if true { x = 1; 2 } else { 3 }) { } }", "x", "earlier iteration of the loop")
        assertPrints("1\n", "val x: Int\nfor i in 0 ..< (if true { x = 1; 2 } else { x = 2; 3 }) { if i > 5 { println(i) } }\nprintln(x)") // in の後は 1 回だけ
        assertPrints("0\n0\n", "for i in 0 ..< 2 { val x: Int; x = 0; println(x) }")
        assertPrints("0\n9\n", "val x: Int\nfor i in 0 ..< 3 { if i == 0 { println(i) }; x = 5; break }\nval y = 9\nprintln(y)")
        assertFileError("fun f(): Int { for i in 0 ..< 3 { return i } }", "}", "reach its end")
        assertFileError("fun f(): Int { for i in 0 ..< 3 { while true { } } }", "}", "reach its end")
        assertFilePrints("4\n", "fun f(): Int { for i in 0 ..< (if true { return 4 } else { 5 }) { }; return 6 }\nfun main() { println(f()) }")
    }

    @Test
    fun `範囲の for は、オブジェクトを作らない`() {
        val result = compile("fun f(xs: Array<Int>) {\nfor i in 0 ..< xs.size { xs[i] += i }\nfor i in 0 .. 2 { xs[i]++ }\nfor x in xs { println(x) }\n}\nfun main() { f(Array<Int>(3)) }")
        assertEquals("1\n2\n3\n", run(result))
        val code = ClassFile.of().parse(result.classes.values.single()).methods().single { it.methodName().stringValue() == "f" }.findAttribute(Attributes.code()).get()
        assertTrue(code.elementList().none { it is NewObjectInstruction })
        val calls = code.elementList().filterIsInstance<InvokeInstruction>().map { it.name().stringValue() }.toSet()
        assertEquals(setOf("requireNonNull", "checkIndex", "addExact", "println"), calls)
        val names = code.findAttribute(Attributes.localVariableTable()).get().localVariables().map { it.name().stringValue() }
        assertEquals(listOf("i", "i", "x", "xs"), names.sorted()) // 一時変数は見せない
    }

    /** 引数が `a: Array<Int>, k: Int` の関数 f の本体を [body] にして、`for` の変数の、JVM での型を返す */
    private fun loopVariableTypes(body: String): List<String> {
        val result = compile("fun f(a: Array<Int>, k: Int) {\n$body\n}\nfun main() { }")
        load(result)
        val code = ClassFile.of().parse(result.classes.values.single()).methods().first { it.methodName().stringValue() == "f" }.findAttribute(Attributes.code()).get()
        return code.findAttribute(Attributes.localVariableTable()).get().localVariables()
            .filter { it.name().stringValue() in setOf("i", "j") }.sortedBy { it.name().stringValue() }.map { it.type().stringValue() }
    }

    @Test
    fun `32 ビットに収まると分かる for の変数だけを int にする`() {
        val narrow = listOf(
            "0 ..< a.size", "0 .. a.size - 1", "1 ..< a.size", "0 ..< a.size / 2", "-3 .. 3", "0 ..< Array<Int>(3).size", "a.size - 5 ..< a.size",
            "-2147483648 .. 2147483647", "0 ..< 2147483647", "(0 ..< (a.size))",
        )
        for (range in narrow) assertEquals(listOf("I"), loopVariableTypes("for i in $range { println(i) }"), range)
        val wide = listOf(
            "0 ..< k", "k ..< a.size", "0 .. 2147483648", "0 ..< 2147483648", "-2147483649 .. 0", "0 ..< a.size + 1", "0 ..< a.size * 2", "0 ..< a.size % 5",
            "0 ..< a.size / k", "0 ..< a.size / -1", "0 ..< a[0]", "0 ..< -a.size", "9223372036854775806 .. 9223372036854775807",
        )
        for (range in wide) assertEquals(listOf("J"), loopVariableTypes("for i in $range { println(i) }"), range)
        // 変数を通した長さ。値が後で変わる変数は対象にしない
        assertEquals(listOf("I"), loopVariableTypes("val n = a.size\nfor i in 0 ..< n { println(i) }"))
        assertEquals(listOf("I"), loopVariableTypes("val n: Int = a.size\nval m = n - 1\nfor i in 0 ..< m { println(i) }"))
        assertEquals(listOf("J"), loopVariableTypes("var n = a.size\nn = k\nfor i in 0 ..< n { println(i) }"))
        assertEquals(listOf("J"), loopVariableTypes("val n: Int\nif k > 0 { n = a.size } else { n = k }\nfor i in 0 ..< n { println(i) }"))
        assertEquals(listOf("J"), loopVariableTypes("val n = k\nfor i in 0 ..< n { println(i) }"))
        assertEquals(listOf("I", "I"), loopVariableTypes("for i in 0 ..< a.size { for j in i + 1 ..< a.size { println(j) } }"))
        assertEquals(listOf("J", "J"), loopVariableTypes("for i in 0 ..< k { for j in i + 1 ..< a.size { println(j) } }"))
        assertEquals(listOf("I", "J"), loopVariableTypes("for i in 0 .. 2147483647 { for j in 0 .. i + 1 { println(j) } }")) // i + 1 は収まらないことがある
        // 下の端と、定数でない値の引き算(型は i、j の順)
        assertEquals(listOf("I", "J"), loopVariableTypes("for i in 0 - a.size .. 0 { for j in i - 5 .. 0 { println(j) } }"))
        assertEquals(listOf("J", "I"), loopVariableTypes("for j in -5 .. 0 { for i in 0 ..< a.size - j { println(i) } }"))
    }

    @Test
    fun `int にした for の変数の値`() {
        assertPrints("2147483646\n2147483647\n", "for i in 2147483646 .. 2147483647 { println(i) }")
        assertPrints("2147483646\n", "for i in 2147483646 ..< 2147483647 { println(i) }")
        assertPrints("-2147483648\n", "for i in -2147483648 .. -2147483648 { println(i) }")
        assertPrints("end\n", "for i in 2147483647 ..< -2147483648 { println(i) }\nfor i in 2147483647 .. -2147483648 { println(i) }\nprintln(\"end\")")
        // 変数の型は Int のままなので、計算は 64 ビットでする
        assertPrints("2147483648\n4611686014132420609\n-2147483647\n4294967294\n", "for i in 2147483647 .. 2147483647 { println(i + 1); println(i * i); println(-i); var s = i; s += i; println(s) }")
        assertPrints("2147483648\n", "for i in -2147483648 .. -2147483648 { println(-i) }")
        assertPrints("-2147483649\n", "for i in -2147483648 .. -2147483648 { val j = i - 1; println(j) }")
        // あふれは、ほかの Int と同じく panic する
        assertPanics("val m = 9223372036854775807\nfor i in 1 .. 2 {\nprintln(m + i) }", 3)
        // 関数の引数、戻り値、分岐の値、比較にも使える
        assertFilePrints("1\n12\n1\ntrue\n", "fun f(x: Int, y: Int): Int = x * 10 + y\nfun g(): Int { for i in 1 .. 2 { return i }; return 0 }\nfun main() { println(g()); for i in 2 .. 2 { println(f(y = i, x = i - 1)); println(if i > 1 { i - 1 } else { i }); println(i == 2) } }")
        assertPrints("3\n2\n", "val a = Array<Int>(7)\nfor i in a.size / 2 ..< a.size / 2 + 1 { println(i) }\nfor i in a.size - 5 .. 2 { println(i) }")
        assertPrints("-3\n", "for i in -7 / 2 .. -7 / 2 { println(i) }") // 0 に向けて丸める
        assertPrints("0\n0\n", "while true { for i in 0 .. 0 { println(i); println(1 * (if i == 0 { i } else { break })) }; break }")
    }

    @Test
    fun `int の添字も、範囲を調べる`() {
        val uses = listOf("println(xs[@])", "xs[@] = 1", "xs[@] += 1", "xs[@]++", "println(--xs[@])", "xs[xs[@]] = 0")
        for (use in uses) {
            assertPanics(outOfBounds, "val xs = Array<Int>(3)\nfor i in 3 .. 3 {\n${use.replace("@", "i")} }", 3, "Index 3 out of bounds for length 3")
            assertPanics(outOfBounds, "val xs = Array<Int>(3)\nfor i in 0 .. 0 {\n${use.replace("@", "i - 1")} }", 3, "Index -1 out of bounds for length 3")
            assertPanics(outOfBounds, "val xs = Array<Int>(3)\nfor i in 0 .. xs.size {\n${use.replace("@", "i + 3")} }", 3, "Index 3 out of bounds for length 3")
            // 32 ビットの計算ではあふれる添字
            assertPanics(outOfBounds, "val xs = Array<Int>(3)\nfor i in 2147483647 .. 2147483647 {\n${use.replace("@", "i + i + 2")} }", 3, "4294967296")
            assertPanics(outOfBounds, "val xs = Array<Int>(3)\nfor i in -2147483648 .. -2147483648 {\n${use.replace("@", "i + i")} }", 3, "-4294967296")
            // 途中だけがあふれ、結果は 32 ビットに収まる添字
            assertPanics(outOfBounds, "val xs = Array<Int>(3)\nfor i in 2147483647 .. 2147483647 {\n${use.replace("@", "(i + 1) - 2")} }", 3, "2147483646")
        }
        assertPrints("0\n1\n3\n6\n", "val xs = Array<Int>(4)\nfor i in 1 ..< xs.size { xs[i] = xs[i - 1] + i }\nfor x in xs { println(x) }")
        assertPrints("3\n2\n1\n0\n", "val xs = Array<Int>(4)\nval n = xs.size\nfor i in 0 ..< n { xs[n - 1 - i] = i }\nfor x in xs { println(x) }")
        assertPrints("1\n0\nb\n", "val xs = Array<Int>(2)\nval s = Array<String>(2)\nfor i in 0 .. 0 { println(xs[i]++ + 1); println(xs[i + 1]); s[i] = \"b\"; println(s[i]) }")
        // 代入では、右辺を評価した後に添字を調べる(6.4.2)。右辺から外に出ることもある
        assertPrints("0\nend\n", "val xs = Array<Int>(1)\nfor i in 0 .. 1 { xs[i] = if i == 0 { println(i); 5 } else { break } }\nprintln(\"end\")")
        // int の値がスタックに残っている間に、外に出る
        assertPrints("0\n1\n2\nend\n", "var c = 0\nwhile true { for i in 0 ..< Array<Int>(if c == 1 { break } else { 3 }).size { println(i) }; c++ }\nprintln(\"end\")")
        assertPrints("0\nend\n", "var c = 0\nval xs = Array<Int>(9)\nwhile true { println(xs[3 - Array<Int>(if c == 1 { break } else { 3 }).size]); c++ }\nprintln(\"end\")")
        // 添字でたどれる深さを超える式も、同じ結果になる
        assertPrints("7\n", "val xs = Array<Int>(50)\nxs[40] = 7\nfor i in 0 .. 0 { println(xs[i" + " + 1".repeat(40) + "]) }")
    }

    @Test
    fun `32 ビットに収まると分かる while の変数だけを int にする`() {
        val narrow = listOf(
            "var i = 0\nwhile i < a.size { println(a[i]); i++ }",
            "var i = a.size - 1\nwhile i >= 0 && a[i] > k { i -= 1 }",
            "var i = a.size\nwhile 0 < i { i = i - 1 }",
            "val n = a.size - 3\nvar i = 0\nwhile k > 0 && (n > i && k < 9) { if k == 1 { i += 2; continue }; i++; println(i++) }",
            "var i = 0\nwhile i < a.size { if k == 1 { i++ } else if k == 2 { println(i++) } else { if k == 3 { i++ } } }", // どれか 1 つだけを実行する
            "var i = 0\nwhile true { while i < a.size { i++ }; i = 0; if k > 0 { break } }",
            "var i = 0\nwhile i < 2147483647 { i++ }",
            "var i = 0\nwhile i <= 2147483645 { i += 2 }",
            "var i = 0\nwhile i < a.size { println(\"\${i++}\") }",
            "var i = 0\nwhile i < a.size { println(\"\" + ++i) }",
            "var i = 0\nwhile i > -2147483648 { i -= 1 }",
            "var i = 0\nwhile i < a.size { while k > 0 { if k == 5 { break } }; i -= -1 }",
            "var i = 0\nfor x in a { if x > k { i = 3 } }\nprintln(i)", // 足し引きがない
        )
        for (body in narrow) assertEquals(listOf("I"), loopVariableTypes(body), body)
        val wide = listOf(
            "var i = 0\nwhile i < k { i++ }",
            "var i = k\nwhile i < a.size { i++ }",
            "var i = 0\nwhile i < k { println(\"\${i++}\") }",
            "var i = 0\nwhile i < k { println(\"\" + ++i) }",
            "var i = 0\nwhile i < a.size { i = k }",
            "var i = 0\nwhile i < a.size { i += k }",
            "var i = 1\nwhile i < a.size { i = i * 2 }",
            "var i = 0\nwhile i < a.size { i++ }\ni++", // while の外
            "var i = 0\nwhile i < a.size { i-- }", // 限界の向きが逆
            "var i = 0\nwhile i < a.size { i++; i -= 2 }",
            "var i = 0\nwhile i != a.size { i++ }",
            "var i = 0\nwhile i < a.size || k > 0 { i++ }",
            "var i = 0\ndo { i++ } while i < a.size",
            "var i = 0\nwhile i < a.size { while k > 0 { i++ } }", // すぐ外側の while に限界がない
            "var i = 0\nwhile i < a.size { do { i++ } while k > 0 }",
            "var i = 0\nwhile i < a.size { for _ in 0 ..< k { i++ } }",
            "var i = 0\nwhile i < a.size { for x in a { i++ } }",
            "var i = 0\nwhile i < a.size && a[i++] > 0 { }", // 本体でなく条件の中
            "var i = 0\nwhile i < a.size { while (if true { i++; false } else { true }) { } }",
            "var i = 0\nwhile i <= 2147483647 { i++ }",
            "var i = 0\nwhile i < 2147483647 { i += 2 }",
            "var i = 0\nwhile i < 2147483647 { i++; i++ }",
            "var i = 0\nwhile i < a.size { if k > 0 { i++ }; if k < 9 { i++ } }", // 両方を実行することがある
            "var i = 0\nwhile i < a.size { if k > 0 { i++; if k > 1 { i++ } } else { i-- } }",
            "var i = 0\nwhile i >= -2147483648 { i-- }",
            "var i = 0\nwhile i > -5 { i++ }",
            "var i = 0\nwhile i > -2147483648 { i -= 2 }",
            "var i = 0\nwhile i < 2147483647 { if k > 0 { i += 2 } else { i++ } }", // 大きいほうの分岐で決まる
            "var i = 0\nwhile i < 2147483647 { if i++ < k { println(0) } else { i++ } }", // if の条件は、どの分岐でも実行する
            "var i = 0\nwhile i < 5 { i = 2147483647; i++ }",
        )
        for (body in wide) assertEquals(listOf("J"), loopVariableTypes(body), body)
        // 互いを限界にする変数
        assertEquals(listOf("I", "I"), loopVariableTypes("var i = 0\nvar j = a.size - 1\nwhile i < j { val x = a[i]; a[i] = a[j]; a[j] = x; i++; j-- }"))
        assertEquals(listOf("I", "I"), loopVariableTypes("var i = 0\nvar j = a.size - 1\nwhile i < j { if a[i] < k { i++ } else if a[i] > k { j-- } else { i++; j-- } }"))
        assertEquals(listOf("J", "J"), loopVariableTypes("var i = 0\nvar j = 0\nwhile i < j + 1 { i++; j++ }"))
        assertEquals(listOf("J", "J"), loopVariableTypes("var i = 0\nvar j = 0\nwhile i <= j { i++; j++ }"))
        // 挿入ソートの形と、while の変数を使う for
        assertEquals(listOf("I", "I"), loopVariableTypes("for i in 1 ..< a.size { var j = i - 1; while j >= 0 && a[j] > k { a[j + 1] = a[j]; j -= 1 }; a[j + 1] = k }"))
        assertEquals(listOf("I", "I"), loopVariableTypes("var j = a.size\nwhile j > 0 { for i in 0 ..< j { println(i) }; j-- }"))
    }

    @Test
    fun `int にした while の変数の値`() {
        assertPrints("2147483646\n2147483647\n2147483648\n", "var i = 2147483645\nwhile i < 2147483647 { i++; println(i) }\nprintln(i + 1)")
        assertPrints("-2147483648\n-2147483649\n2147483648\n", "var i = -2147483647\nwhile i > -2147483648 { i--; println(i) }\nprintln(i - 1)\nprintln(-i)")
        assertPrints("0\n2\n2\n4\n4\n", "var i = 0\nwhile i < 3 { println(i++); println(++i); if i == 2 { continue } }\nprintln(i)")
        assertPrints("5\n4\n1\n", "var i = 5\nwhile i > 1 { println(i--); println(i); i -= 3 }\nprintln(i)")
        assertPrints("0\n40000\n80000\n-40000\n", "var i = 0\nwhile i < 80000 { println(i); i += 40000 }\nprintln(i)\nwhile i > 0 { i -= 120000 }\nprintln(i)") // 1 命令で足せない大きさ
        // 初めての代入が分岐の中にある変数
        assertPrints("4\n5\n", "var i: Int\nif true { i = 4 } else { i = 1 }\nwhile i < 6 { println(i); i++ }")
        // 条件は毎回調べる。変数のほかの計算は 64 ビットでする
        assertPrints("3\n4\n", "var a = Array<Int>(9)\nvar i = 0\nwhile i < a.size { if i == 2 { a = Array<Int>(3) }; i++ }\nprintln(i)\nprintln(i + a[0] + 1)")
        assertPrints("4294967294\n4611686014132420609\n", "var i = 2147483646\nwhile i < 2147483647 { i++; println(i + i); println(i * i) }")
        // 連結の中でだけ変わる変数
        assertPrints("a21474836472147483648\n2147483648\n2147483648\n", "var i = 2147483647\nprintln(\"a\${i++}\" + i)\nvar j = 2147483647\nprintln(\"\" + ++j)\nvar k = 2147483647\nval xs = Array<String>(1)\nxs[0] += \"\${++k}\"\nprintln(xs[0])")
        // while の外でも足す変数は、32 ビットを超える
        assertPrints("2147483648\n", "var i = 2147483646\nwhile i < 2147483647 { i++ }\ni++\nprintln(i)")
        assertPrints("1\n2\n3\n", "val xs = Array<Int>(3)\nxs[0] = 3; xs[1] = 1; xs[2] = 2\nfor i in 1 ..< xs.size { val x = xs[i]; var j = i - 1; while j >= 0 && xs[j] > x { xs[j + 1] = xs[j]; j -= 1 }; xs[j + 1] = x }\nfor x in xs { println(x) }")
        assertPanics(outOfBounds, "val xs = Array<Int>(2)\nvar i = 0\nwhile i < 9 {\nxs[i] = 1\ni++ }", 4, "Index 2 out of bounds for length 2")
        assertPanics(outOfBounds, "val xs = Array<Int>(2)\nvar i = 1\nwhile i >= -5 {\nxs[i] += 1\ni-- }", 4, "Index -1 out of bounds for length 2")
        // int の値がスタックに残っている間に、外に出る
        assertPrints("1\n", "var i = 0\nwhile i < 5 { i++; i = 3 - Array<Int>(if i == 1 { break } else { 2 }).size }\nprintln(i)")
    }

    @Test
    fun `8_4 Java から見た配列の引数`() {
        val type = load(compile("fun f(a: Array<Int>, b: Array<Boolean>, c: Array<String>): Array<String> = c\nfun main() { }"))
        val method = type.declaredMethods.single { it.name == "f" }
        val strings = Array<String>::class.java
        assertEquals(listOf(LongArray::class.java, BooleanArray::class.java, strings, strings), method.parameterTypes.toList() + method.returnType)
        val error = assertFailsWith<InvocationTargetException> { method.invoke(null, longArrayOf(), booleanArrayOf(), null) }
        assertIs<NullPointerException>(error.targetException)
        assertTrue("'c'" in error.targetException.message!!)
    }

    /** main の行番号の表 */
    private fun linesOf(result: Compiler.Result): List<Int> {
        val table = codeOf(result).findAttribute(Attributes.lineNumberTable()).get()
        return table.lineNumbers().map { it.lineNumber() }
    }

    private fun codeOf(result: Compiler.Result): CodeAttribute {
        val method = ClassFile.of().parse(result.classes.values.single()).methods().first { it.methodType().stringValue() == "()V" }
        return method.findAttribute(Attributes.code()).get()
    }

    /** 今の範囲で検査できる事例。期待値は事例集にある。対応する範囲が広がったら足す */
    private val supportedCases = setOf(
        "01-lexical-structure/bom-at-start", "01-lexical-structure/line-terminators", "01-lexical-structure/nested-block-comment",
        "01-lexical-structure/comment-markers-in-string", "01-lexical-structure/block-comment-acts-as-line-terminator",
        "01-lexical-structure/quoted-underscore", "01-lexical-structure/quoted-same-as-plain", "01-lexical-structure/explicit-semicolons",
        "01-lexical-structure/operator-at-line-start", "01-lexical-structure/return-at-line-end", "01-lexical-structure/soft-keywords-as-names",
        "01-lexical-structure/integer-literals", "01-lexical-structure/label-before-loop", "01-lexical-structure/ranges-of-literals", "02-syntax/no-block-statement", "02-syntax/double-negation", "02-syntax/postfix-on-next-line", "02-syntax/when-forms",
        "03-types/int-is-64-bit", "03-types/array-size", "03-types/array-size-too-large", "03-types/array-member-size", "03-types/array-member-size-is-a-val",
        "04-conversions/smallest-int-literal", "04-conversions/literal-arithmetic-rounds-toward-zero",
        "04-conversions/division-by-zero-at-run-time", "04-conversions/index-is-checked-in-64-bits", "04-conversions/negative-index",
        "04-conversions/index-check-in-assignment", "04-conversions/index-check-in-compound-assignment", "04-conversions/index-check-in-increment",
        "05-expressions/operands-left-to-right", "05-expressions/named-arguments-in-written-order",
        "05-expressions/return-in-an-operand", "05-expressions/index-checked-after-evaluation", "05-expressions/block-ending-with-a-declaration-is-unit",
        "05-expressions/increment-evaluates-the-parts-once", "05-expressions/not-assignable-to-the-expected-type",
        "05-expressions/local-used-before-its-declaration-without-outer", "05-expressions/initializer-uses-the-outer-variable",
        "05-expressions/positional-and-named-arguments", "05-expressions/positional-after-named-at-another-position",
        "05-expressions/logical-operator-errors", "05-expressions/equality-evaluates-both-operands",
        "05-expressions/if-used-as-an-expression-needs-else", "05-expressions/branch-not-assignable-to-the-expected-type",
        "05-expressions/if-used-as-a-statement", "05-expressions/variables-of-the-initializer-in-else-if",
        "05-expressions/subject-is-evaluated-once", "05-expressions/conditions-are-tried-from-left-to-right", "05-expressions/condition-that-can-never-be-equal", "05-expressions/conditions-without-a-subject", "05-expressions/statement-that-need-not-be-exhaustive",
        "05-expressions/return-and-the-return-type", "05-expressions/template-expressions-left-to-right", "05-expressions/template-of-an-array",
        "06-statements/loop-with-the-condition-true",
        "06-statements/loop-with-the-condition-true-and-a-break", "06-statements/unreachable-statement",
        "06-statements/local-variable-without-an-initializer", "06-statements/hiding", "06-statements/variable-in-its-own-initializer",
        "06-statements/val-not-assigned-on-every-path", "06-statements/val-in-a-loop", "06-statements/val-in-a-loop-that-is-left",
        "06-statements/do-while-condition-uses-the-body", "06-statements/continue-that-skips-a-declaration", "06-statements/while-and-do-while",
        "06-statements/conditions-of-loops-must-be-boolean", "06-statements/continue-in-while-and-do-while",
        "06-statements/order-of-an-assignment", "06-statements/index-is-checked-after-the-value", "06-statements/compound-assignment-evaluates-the-target-once",
        "06-statements/range-bounds-are-evaluated-once", "06-statements/local-variable-assigned-later",
        "06-statements/variables-of-if-initializers", "06-statements/labeled-break-and-continue", "06-statements/jumps-in-a-when", "06-statements/val-assigned-on-every-path",
        "10-program-execution/a-file-without-a-main-function", "10-program-execution/main-without-a-parameter", "10-program-execution/main-with-an-expression-body",
    )

    /** 仕様書の規則に合う警告と、その行。ほかの事例では、警告は出ない */
    private val expectedWarnings = mapOf(
        "05-expressions/initializer-uses-the-outer-variable" to listOf(Warning.NAME_SHADOWING to 2),
        "06-statements/unreachable-statement" to listOf(Warning.UNREACHABLE_CODE to 3),
        "06-statements/hiding" to listOf(Warning.NAME_SHADOWING to 2, Warning.NAME_SHADOWING to 9),
        "10-program-execution/a-file-without-a-main-function" to listOf(Warning.NO_MAIN_FUNCTION to 1),
    )

    /**
     * 誤りの事例のうち、「対応していない」というエラーを含むものは、拒むことだけを見る。
     * 含まないものは、すべての文を検査できているので、エラーの行が印と一致することまで見る
     */
    @Test
    fun `対応済みの事例を実行し、対応していない事例は拒む`() {
        val supported = mutableSetOf<String>()
        val warnings = mutableMapOf<String, List<Pair<Warning, Int>>>()
        for (case in CaseReader.readAll()) {
            if (case.javaBefore.isNotEmpty() || case.javaAfter.isNotEmpty()) continue
            val expected = case.garlic.expected
            val source = SourceText(case.garlic.path, case.garlic.text)
            val result = Compiler.compile(source)
            if (expected.errors.isNotEmpty()) {
                assertTrue(result.errors.isNotEmpty(), case.id)
                val isSyntax = Parser.parseFile(source).diagnostics.isNotEmpty() // FileCasesTest で調べる
                if (isSyntax || result.errors.any { "not yet supported" in it.message }) continue
                supported += case.id
                // 複数の行にまたがるエラーは、そのうちの 1 行に印があればよい
                val lines = result.errors.map { source.lineAt(it.start)..source.lineAt(it.end - 1) }
                assertTrue(lines.all { range -> range.any { it in expected.errors } } && expected.errors.all { line -> lines.any { line in it } }, "${case.id}: $lines")
            } else if (result.errors.isEmpty() && result.classes.isNotEmpty()) {
                supported += case.id
                if (result.warnings.isNotEmpty()) warnings[case.id] = result.warnings.map { it.warning!! to source.lineAt(it.start) }
                if (result.mainClass == null) continue
                val (output, panic) = execute(result)
                assertEquals(expected.prints.toSortedMap().values.flatten(), output.lines().dropLast(1), case.id)
                assertEquals(expected.panics, panic?.let(::lineOf), case.id)
            }
        }
        assertEquals(supportedCases, supported)
        assertEquals(expectedWarnings, warnings)
    }
}
