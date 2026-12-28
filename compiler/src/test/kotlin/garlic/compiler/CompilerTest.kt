package garlic.compiler

import garlic.compiler.cases.CaseReader
import garlic.compiler.codegen.FileClass
import garlic.compiler.syntax.SourceText
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.lang.classfile.Attributes
import java.lang.classfile.ClassFile
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ソースからクラスファイルを作り、読み込んで実行する。 */
class CompilerTest {
    private fun compile(text: String, path: String = "hello.grlc") = Compiler.compile(SourceText(path, text))

    private class Loader(private val classes: Map<String, ByteArray>) : ClassLoader(null) {
        override fun findClass(name: String): Class<*> {
            val bytes = classes[name] ?: throw ClassNotFoundException(name)
            return defineClass(name, bytes, 0, bytes.size)
        }
    }

    private fun load(result: Compiler.Result): Class<*> {
        assertEquals(emptyList(), result.diagnostics)
        for (bytes in result.classes.values) assertEquals(emptyList(), ClassFile.of().verify(bytes))
        return Loader(result.classes).loadClass(result.mainClass)
    }

    /** 入口のメソッドを呼び、出力を返す */
    private fun run(result: Compiler.Result): String {
        val main = load(result).getMethod("main", Array<String>::class.java)
        val saved = System.out
        val output = ByteArrayOutputStream()
        System.setOut(PrintStream(output, true, Charsets.UTF_8))
        try {
            main.invoke(null, arrayOf<String>())
        } catch (e: InvocationTargetException) {
            throw e.targetException
        } finally {
            System.setOut(saved)
        }
        return output.toString(Charsets.UTF_8).replace(System.lineSeparator(), "\n")
    }

    private fun assertPrints(expected: String, body: String) = assertEquals(expected, run(compile("fun main() {\n$body\n}")), body)

    /** 本体のエラーがちょうど 1 つで、[at] の範囲にあり、[message] を含むこと */
    private fun assertError(body: String, at: String, message: String) = assertFileError("fun main() {\n$body\n}", at, message)

    private fun assertFileError(text: String, at: String, message: String) {
        val result = compile(text)
        val error = result.diagnostics.singleOrNull() ?: throw AssertionError("$text: エラーは 1 つのはず: ${result.diagnostics}")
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
            assertEquals("The value of this expression is not used", compile("fun main() {\n$body\n}").diagnostics.single().message)
        }
    }

    @Test
    fun `まだ対応していないもの`() {
        for (statement in listOf(
            "val x = 1", "x = 1", "for x in a { }", "if a { }", "x++", "a ?: return", "Unit", "return", "a to b", "a.f()", "main()", "foo(1)", "print(1)", "run { println(1) }",
            "println()", "println(1, 2)", "println(x = 1)", "println(*a)", "println<Int>(1)", "println { }", "fun f() { }",
        )) assertError(statement, statement, "not yet supported")
        for (argument in listOf("\"\$x\"", "-1", "1n", "1.0", "'a'", "true", "null", "(1)", "x")) assertError("println($argument)", argument, "not yet supported")
        for (declaration in listOf(
            "fun main(args: Array<String>) { }", "private fun main() { }", "fun <T> main() { }", "fun A.main() { }", "fun main() = f()", "fun main(): Unit { }",
            "fun main()", "fun f() { }", "val x = 1", "class A", "test \"a\" { }", "package a", "import a.b", "@file:A",
        )) assertFileError(declaration, declaration, "not yet supported")
        assertFileError("fun println(x: Int) { }\nfun main() { println(1) }", "fun println(x: Int) { }", "not yet supported")
    }

    @Test
    fun `main は 1 つだけ`() {
        val result = compile("fun main() { }\nfun main() { }")
        assertEquals(19, result.diagnostics.single().start) // 2 つ目の名前
        assertTrue("already declared" in result.diagnostics.single().message)
        assertNull(compile("").mainClass)
        assertEquals(emptyList(), compile("").diagnostics)
    }

    @Test
    fun `構文の誤りがあれば、それだけを報告する`() {
        assertFileError("fun main() { println(1 }\nval x = 1", "}", "')'")
    }

    @Test
    fun `大きすぎる main はエラーにする`() {
        val fits = compile("fun main() {\n" + "println(1)\n".repeat(9_000) + "}")
        assertEquals(9_000, run(fits).lines().size - 1)
        val result = compile("fun main() {\n" + "println(1)\n".repeat(10_000) + "}")
        assertTrue("too large" in result.diagnostics.single().message)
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

    /** main の行番号の表 */
    private fun linesOf(result: Compiler.Result): List<Int> {
        val method = ClassFile.of().parse(result.classes.values.single()).methods().first { it.methodType().stringValue() == "()V" }
        val table = method.findAttribute(Attributes.code()).get().findAttribute(Attributes.lineNumberTable()).get()
        return table.lineNumbers().map { it.lineNumber() }
    }

    /** 今の範囲で実行できる事例。期待値は事例集にある。対応する範囲が広がったら足す */
    private val supportedCases = setOf(
        "bom-at-start", "nested-block-comment", "comment-markers-in-string", "integer-literals",
    ).map { "01-lexical-structure/$it" }.toSet()

    /** 誤りの事例は、エラーになることだけを見る。今はほとんどが「対応していない」というエラーで、目的の誤りを見つけたとは限らない */
    @Test
    fun `対応済みの事例を実行し、対応していない事例は拒む`() {
        val supported = mutableSetOf<String>()
        for (case in CaseReader.readAll()) {
            if (case.javaBefore.isNotEmpty() || case.javaAfter.isNotEmpty()) continue
            val result = compile(case.garlic.text, case.garlic.path)
            if (case.garlic.expected.errors.isNotEmpty()) {
                assertTrue(result.diagnostics.isNotEmpty(), case.id)
            } else if (result.mainClass != null) {
                supported += case.id
                val prints = case.garlic.expected.prints.toSortedMap().values.flatten()
                assertEquals(prints, run(result).lines().dropLast(1), case.id)
            }
        }
        assertEquals(supportedCases, supported)
    }
}
