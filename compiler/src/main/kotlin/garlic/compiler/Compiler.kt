package garlic.compiler

import garlic.compiler.check.Checker
import garlic.compiler.codegen.FileClass
import garlic.compiler.codegen.MethodTooLargeException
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
        if (checked.file.functions.isEmpty()) return Result(emptyList(), emptyMap(), null) // 8.4.1 の規則 3
        val fileClass = FileClass(source)
        val bytes = try {
            fileClass.build(checked.file)
        } catch (_: MethodTooLargeException) {
            val functions = fileClass.tooLarge(checked.file)
            if (functions.isEmpty()) return failure(listOf(Diagnostic(0, 0, "The file is too large for a class file; split it into smaller files")))
            return failure(functions.map {
                Diagnostic(it.nameStart, it.nameEnd, "The function '${it.function.name}' is too large for a class file; split it into smaller functions")
            })
        }
        return Result(emptyList(), mapOf(fileClass.name to bytes), fileClass.name.takeIf { checked.file.main != null })
    }

    private fun failure(diagnostics: List<Diagnostic>) = Result(diagnostics, emptyMap(), null)
}
