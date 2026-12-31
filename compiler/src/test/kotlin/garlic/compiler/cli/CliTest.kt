package garlic.compiler.cli

import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.lang.classfile.ClassFile
import java.lang.constant.ClassDesc
import java.lang.constant.ConstantDescs
import java.lang.constant.MethodTypeDesc
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CliTest {
    @TempDir
    lateinit var dir: Path

    private fun write(name: String, text: String): String = Files.writeString(dir.resolve(name), text).toString()

    /** 終了コードと、標準エラーに出た行 */
    private fun execute(vararg args: String): Pair<Int, List<String>> {
        val err = ByteArrayOutputStream()
        val status = Cli(PrintStream(err, true, Charsets.UTF_8)).execute(args.toList())
        return status to err.toString(Charsets.UTF_8).lines().dropLast(1)
    }

    private fun assertErrors(path: String, vararg positions: String) {
        val (status, lines) = execute("run", path)
        assertEquals(1, status)
        assertEquals(positions.map { "$path:$it: error: " }, lines.map { it.substringBefore("error: ") + "error: " }, lines.toString())
    }

    @Test
    fun `コンパイルエラーは、位置を付けて 1 で終わる`() {
        assertErrors(write("a.grlc", "fun main() {\n    1\n  println(x)\n}\n"), "2:5", "3:11")
        assertErrors(write("syntax.grlc", "fun main() {\r\n  println(1 }\r\n"), "2:13")
        assertErrors(write("bom.grlc", "\uFEFFval x = 1"), "1:1")
        assertErrors(write("tab.grlc", "fun main() {\n\t\"😀\"; 1\n}"), "2:2", "2:8")
    }

    @Test
    fun `UTF-8 として正しくないファイルはコンパイルエラー`() {
        val file = Files.write(dir.resolve("bad.grlc"), "fun main() {\n".toByteArray() + byteArrayOf(0x20, 0xFF.toByte()) + "\n}".toByteArray())
        assertErrors(file.toString(), "2:2")
    }

    @Test
    fun `main 関数のないファイル`() {
        val path = write("empty.grlc", "// なし\n")
        assertEquals(1 to listOf("$path: error: The file has no main function"), execute("run", path))
    }

    @Test
    fun `警告は、エラーと合わせて位置の順に出す`() {
        val path = write("mixed.grlc", "fun f() {\n    return\n    f()\n}\nfun g() { nope }\nfun h(x: Int) {\n    val x = 1\n}\n")
        val unreachable = "$path:3:5: warning: This code cannot be reached [UNREACHABLE_CODE]"
        val (status, lines) = execute("run", path)
        assertEquals(1, status)
        assertEquals(unreachable, lines[0])
        assertTrue(lines[1].startsWith("$path:5:11: error: "), lines[1])
        assertTrue(lines[2].startsWith("$path:7:9: warning: ") && lines[2].endsWith(" [NAME_SHADOWING]"), lines[2])
        assertEquals(3, lines.size)
    }

    @Test
    fun `使える main 関数がなければ、警告の後にエラーを出して 1 で終わる`() {
        val path = write("int.grlc", "fun main(): Int = 3\n")
        val (status, lines) = execute("run", path)
        assertEquals(1, status)
        assertTrue(lines[0].startsWith("$path:1:5: warning: ") && lines[0].endsWith(" [NO_MAIN_FUNCTION]"), lines[0])
        assertEquals(listOf("$path: error: The file has no main function"), lines.drop(1))
    }

    @Test
    fun `使い方の誤りと読めないファイルは 2 で終わる`() {
        val usage = 2 to listOf("usage: garlic run <file> [<argument>...]")
        assertEquals(usage, execute())
        assertEquals(usage, execute("run"))
        assertEquals(usage, execute("build", "a.grlc"))
        assertEquals(usage, execute("run", "-x", "a.grlc"))
        assertEquals(usage, execute("run", ""))
        val missing = dir.resolve("missing.grlc").toString()
        assertEquals(2 to listOf("garlic: cannot read '$missing': No such file"), execute("run", missing))
        assertEquals(2 to listOf("garlic: cannot read '$dir': It is a directory"), execute("run", dir.toString()))
    }

    /** 今の Garlic のソースでは書けないので、クラスファイルを直接作る */
    @Test
    fun `main から出た例外は、包まずにそのまま出す`() {
        val bytes = ClassFile.of().build(ClassDesc.of("AGarlic")) { builder ->
            val type = MethodTypeDesc.of(ConstantDescs.CD_void, ConstantDescs.CD_String.arrayType())
            builder.withMethodBody("main", type, ClassFile.ACC_PUBLIC or ClassFile.ACC_STATIC) { code ->
                val exception = ClassDesc.of("java.lang.IllegalStateException")
                code.new_(exception).dup().aload(0).iconst_1().aaload()
                code.invokespecial(exception, ConstantDescs.INIT_NAME, MethodTypeDesc.of(ConstantDescs.CD_void, ConstantDescs.CD_String))
                code.athrow()
            }
        }
        val thread = Thread.currentThread()
        val saved = thread.contextClassLoader
        try {
            val e = assertFailsWith<IllegalStateException> { Cli.launch(mapOf("AGarlic" to bytes), "AGarlic", listOf("a", "b")) }
            assertEquals("b", e.message) // 引数も渡る
        } finally {
            thread.contextClassLoader = saved
        }
    }

    @Test
    fun `プログラムからはコンパイラのクラスが見えない`() {
        val loader = MemoryClassLoader(emptyMap())
        assertFailsWith<ClassNotFoundException> { loader.loadClass(Cli::class.java.name) }
        assertFailsWith<ClassNotFoundException> { loader.loadClass("kotlin.Unit") }
        assertEquals("java.sql.Connection", loader.loadClass("java.sql.Connection").name)
    }

    /** [mainClass] を別の JVM で動かし、終了コード、標準出力、標準エラーを返す */
    private fun process(mainClass: String, vararg args: String): Triple<Int, String, String> {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val out = dir.resolve("out").toFile()
        val err = dir.resolve("err").toFile()
        val builder = ProcessBuilder(
            java, "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-cp", System.getProperty("java.class.path"), mainClass, *args,
        )
        builder.environment() -= setOf("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS") // 標準エラーに余分な行が出る
        val process = builder.redirectOutput(out).redirectError(err).start()
        try {
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), "終わらない")
        } finally {
            process.destroyForcibly()
        }
        return Triple(process.exitValue(), out.readText(), err.readText())
    }

    @Test
    fun `コマンドとして実行する`() {
        val command = "garlic.compiler.cli.MainKt"
        val newline = System.lineSeparator()
        val hello = write("hello.grlc", "fun main() {\n    println(\"Hello\")\n    println(42)\n}\n")
        assertEquals(Triple(0, "Hello${newline}42$newline", ""), process(command, "run", hello, "extra"))
        val warned = write("warned.grlc", "fun main() {\n    println(1)\n    return\n    println(2)\n}\n")
        assertEquals(Triple(0, "1$newline", "$warned:4:5: warning: This code cannot be reached [UNREACHABLE_CODE]$newline"), process(command, "run", warned))
        val (status, out, err) = process(command, "run", write("wrong.grlc", "fun main() {\n    println(\"Hello\")\n    42\n}\n"))
        assertEquals(1 to "", status to out)
        assertTrue("wrong.grlc:3:5: error: " in err && err.trim().lines().size == 1, err)
        assertEquals(2, process(command, "run", dir.resolve("missing.grlc").toString()).first)
    }

    @Test
    fun `10_1_2 プログラムの終わり方`() {
        val launcher = "garlic.compiler.cli.EndingLauncher"
        val (status, out, err) = process(launcher, "exception", "message")
        assertEquals(1 to "", status to out)
        assertTrue("java.lang.IllegalStateException: message" in err && "EndingProgram.java:" in err, err)
        assertEquals(Triple(7, "", ""), process(launcher, "exit"))
        assertEquals(Triple(0, "done", ""), process(launcher, "thread"))
        assertEquals(Triple(0, "true", ""), process(launcher, "loader"))
    }
}
