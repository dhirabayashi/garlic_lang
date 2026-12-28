package garlic.compiler.cli

import garlic.compiler.Compiler
import garlic.compiler.syntax.Diagnostic
import garlic.compiler.syntax.SourceText
import java.io.IOException
import java.io.PrintStream
import java.lang.reflect.InvocationTargetException
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import kotlin.system.exitProcess

/** `garlic` コマンドの入口 */
fun main(args: Array<String>) = endAfter { Cli(System.err).execute(args.toList()) }

/**
 * [action] を実行し、それが返した終了コードで終わる。0 なら普通に戻る。プログラムが始めたスレッドが残っていれば、
 * JVM はその終わりを待つ(仕様書 10.1.2)
 */
internal inline fun endAfter(action: () -> Int) {
    val status = action()
    if (status != 0) exitProcess(status)
}

/** @param err 使い方の誤りとコンパイルエラーの出力先 */
internal class Cli(private val err: PrintStream) {
    /**
     * @return 終了コード
     * @throws Throwable 実行したプログラムの main から出た例外。そのまま JVM に任せると、
     * スタックトレースが出て、残ったスレッドの終わりを待ってから、終了コード 1 で終わる
     */
    fun execute(args: List<String>): Int {
        if (args.size < 2 || args[0] != "run" || args[1].isEmpty() || args[1].startsWith("-")) {
            err.println("usage: garlic run <file> [<argument>...]")
            return WRONG_USAGE
        }
        return run(args[1], args.drop(2))
    }

    private fun run(path: String, args: List<String>): Int {
        val bytes = read(path) ?: return WRONG_USAGE
        val diagnostics = mutableListOf<Diagnostic>()
        val source = SourceText.decode(path, bytes, diagnostics)
        if (diagnostics.isNotEmpty()) return failure(source, diagnostics)
        val result = Compiler.compile(source)
        if (result.diagnostics.isNotEmpty()) return failure(source, result.diagnostics)
        if (result.mainClass == null) {
            err.println("$path: error: The file has no main function")
            return FAILURE
        }
        launch(result.classes, result.mainClass, args)
        return 0
    }

    private fun read(path: String): ByteArray? {
        val reason = try {
            val file = Path.of(path)
            if (!Files.isDirectory(file)) return Files.readAllBytes(file)
            "It is a directory"
        } catch (_: NoSuchFileException) {
            "No such file"
        } catch (_: AccessDeniedException) {
            "Permission denied"
        } catch (e: InvalidPathException) {
            e.reason
        } catch (e: IOException) {
            (e as? FileSystemException)?.reason ?: e.toString()
        }
        err.println("garlic: cannot read '$path': $reason")
        return null
    }

    private fun failure(source: SourceText, diagnostics: List<Diagnostic>): Int {
        for (diagnostic in diagnostics.sortedBy { it.start }) {
            val line = source.lineAt(diagnostic.start)
            err.println("${source.path}:$line:${source.columnAt(diagnostic.start)}: error: ${diagnostic.message}")
        }
        return FAILURE
    }

    companion object {
        /** コンパイルエラーか、main 関数がない */
        const val FAILURE = 1

        /** 使い方の誤りか、読めないファイル */
        const val WRONG_USAGE = 2

        /** クラスをこの JVM に読み込み、[mainClass] の入口(10.1.3)を今のスレッドで呼ぶ */
        fun launch(classes: Map<String, ByteArray>, mainClass: String, args: List<String>) {
            val loader = MemoryClassLoader(classes)
            Thread.currentThread().contextClassLoader = loader
            val main = loader.loadClass(mainClass).getMethod("main", Array<String>::class.java)
            try {
                main.invoke(null, args.toTypedArray())
            } catch (e: InvocationTargetException) {
                throw e.targetException
            }
        }
    }
}

/**
 * メモリの中のクラスファイルを読み込む。プログラムがコンパイラのクラスを誤って使わないように、親は JDK のクラスだけにする。
 * 同じ JVM で動かすので、システムクラスローダーを直接使えば見える。
 */
internal class MemoryClassLoader(private val classes: Map<String, ByteArray>) : ClassLoader(getPlatformClassLoader()) {
    override fun findClass(name: String): Class<*> {
        val bytes = classes[name] ?: throw ClassNotFoundException(name)
        return defineClass(name, bytes, 0, bytes.size)
    }
}
