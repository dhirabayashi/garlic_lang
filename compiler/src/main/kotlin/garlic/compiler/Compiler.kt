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
     * @property errors あれば [classes] は空
     * @property warnings 型検査で誤りの見つかった関数については出さない
     * @property classes クラスの名前(`HelloGarlic` など)と、クラスファイルの中身
     * @property mainClass main 関数のあるクラスの名前。なければ null
     */
    class Result(val errors: List<Diagnostic>, val warnings: List<Diagnostic>, val classes: Map<String, ByteArray>, val mainClass: String?) {
        /** エラーと警告を、ソースでの順に並べたもの */
        val diagnostics: List<Diagnostic> get() = (errors + warnings).sortedBy { it.start }
    }

    /** @param source UTF-8 として正しいこと。正しくなければ、呼び出す側が [SourceText.decode] のエラーを報告して終える */
    fun compile(source: SourceText): Result {
        require(!source.isMalformed) { "UTF-8 として正しくないソースはコンパイルできない" }
        val tree = Parser.parseFile(source)
        if (tree.diagnostics.isNotEmpty()) return failure(tree.diagnostics)
        val checked = Checker.check(tree)
        if (checked.errors.isNotEmpty()) return failure(checked.errors, checked.warnings)
        if (checked.file.functions.isEmpty()) return Result(emptyList(), checked.warnings, emptyMap(), null) // 8.4.1 の規則 3
        val fileClass = FileClass(source)
        val bytes = try {
            fileClass.build(checked.file)
        } catch (_: MethodTooLargeException) {
            val functions = fileClass.tooLarge(checked.file)
            if (functions.isEmpty()) return failure(listOf(Diagnostic(0, 0, "The file is too large for a class file; split it into smaller files")), checked.warnings)
            val errors = functions.map {
                Diagnostic(it.nameStart, it.nameEnd, "The function '${it.function.name}' is too large for a class file; split it into smaller functions")
            }
            return failure(errors, checked.warnings)
        }
        return Result(emptyList(), checked.warnings, mapOf(fileClass.name to bytes), fileClass.name.takeIf { checked.file.main != null })
    }

    private fun failure(errors: List<Diagnostic>, warnings: List<Diagnostic> = emptyList()) = Result(errors, warnings, emptyMap(), null)
}
