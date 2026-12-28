package garlic.compiler

import garlic.compiler.check.Checker
import garlic.compiler.codegen.FileClass
import garlic.compiler.syntax.Diagnostic
import garlic.compiler.syntax.Parser
import garlic.compiler.syntax.SourceText

/** ソースファイル 1 つを、クラスファイルに変換する。 */
object Compiler {
    /**
     * @property diagnostics エラー。あれば [classes] は空
     * @property classes クラスの名前(`HelloGarlic` など)と、クラスファイルの中身
     * @property mainClass main 関数のあるクラスの名前。なければ null
     */
    class Result(val diagnostics: List<Diagnostic>, val classes: Map<String, ByteArray>, val mainClass: String?)

    /** @param source UTF-8 として正しいこと。正しくなければ、呼び出す側が [SourceText.decode] のエラーを報告して終える */
    fun compile(source: SourceText): Result {
        require(!source.isMalformed) { "UTF-8 として正しくないソースはコンパイルできない" }
        val tree = Parser.parseFile(source)
        if (tree.diagnostics.isNotEmpty()) return failure(tree.diagnostics)
        val checked = Checker.check(tree)
        if (checked.diagnostics.isNotEmpty()) return failure(checked.diagnostics)
        val main = checked.file.main ?: return Result(emptyList(), emptyMap(), null)
        val fileClass = FileClass(source)
        val bytes = try {
            fileClass.build(main)
        } catch (e: IllegalArgumentException) {
            // 専用の例外がないので、メッセージで見分ける。ほかの原因なら、コンパイラの誤りとしてそのまま投げる
            if (e.message?.startsWith("Code length") != true) throw e
            return failure(listOf(Diagnostic(main.end, main.end + 1, "The function 'main' is too large for a class file; split it into smaller functions")))
        }
        return Result(emptyList(), mapOf(fileClass.name to bytes), fileClass.name)
    }

    private fun failure(diagnostics: List<Diagnostic>) = Result(diagnostics, emptyMap(), null)
}
