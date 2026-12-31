package garlic.compiler.check

import garlic.compiler.syntax.*

/**
 * 型検査。構文の誤りのない木だけを受け取る。
 *
 * 今は、トップレベルの関数だけに対応する。関数は [Functions] が検査する。
 * 対応していないものは、黙って無視せずに、まだ対応していないというエラーにする。
 */
class Checker private constructor(private val tree: SyntaxTree) {
    private val file = SourceFile(tree.root)
    private val diagnostics = mutableListOf<Diagnostic>()
    private val warnings = mutableListOf<Diagnostic>()
    private val functions = Functions(tree, file, diagnostics, warnings)

    private fun check(): CheckedFile {
        for (node in tree.root.nodes) {
            when (node.kind) {
                NodeKind.FILE_ANNOTATION -> unsupported(node, "Annotations are")
                NodeKind.PACKAGE_HEADER -> unsupported(node, "The package header is")
                NodeKind.IMPORT_DIRECTIVE -> unsupported(node, "Imports are")
                else -> {}
            }
        }
        for (declaration in file.declarations) {
            if (declaration is FunctionDeclaration) {
                functions.add(declaration)
                continue
            }
            unsupported(declaration.node, "Declarations other than functions are")
            if (declaration is PropertyDeclaration) functions.addUnknown(declaration.name)
            if (declaration is ClassDeclaration) functions.addUnknown(declaration.name)
        }
        return functions.checkAll()
    }

    private fun unsupported(at: SyntaxElement, what: String) {
        diagnostics += unsupportedDiagnostic(at, what)
    }

    /**
     * @property file エラーがあれば、分かった所までの内容
     */
    class Result(val file: CheckedFile, val errors: List<Diagnostic>, val warnings: List<Diagnostic>)

    companion object {
        fun check(tree: SyntaxTree): Result {
            require(tree.diagnostics.isEmpty()) { "構文の誤りがある木は検査できない" }
            val checker = Checker(tree)
            val file = checker.check()
            return Result(file, checker.diagnostics.sortedBy { it.start }, checker.warnings.sortedBy { it.start })
        }
    }
}

/** @param what 文の主語と be 動詞 */
internal fun unsupportedDiagnostic(at: SyntaxElement, what: String) = Diagnostic(at.start, at.end, "$what not yet supported")
