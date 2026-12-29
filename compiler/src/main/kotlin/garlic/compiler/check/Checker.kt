package garlic.compiler.check

import garlic.compiler.syntax.*

/**
 * 型検査。構文の誤りのない木だけを受け取る。
 *
 * 今は、引数のない `fun main() { ... }` だけに対応する。本体は [BodyChecker] が検査する。
 * 対応していないものは、黙って無視せずに、まだ対応していないというエラーにする。
 */
class Checker private constructor(private val tree: SyntaxTree) {
    private val file = SourceFile(tree.root)
    private val diagnostics = mutableListOf<Diagnostic>()

    private fun check(): CheckedFile {
        for (node in tree.root.nodes) {
            when (node.kind) {
                NodeKind.FILE_ANNOTATION -> unsupported(node, "Annotations are")
                NodeKind.PACKAGE_HEADER -> unsupported(node, "The package header is")
                NodeKind.IMPORT_DIRECTIVE -> unsupported(node, "Imports are")
                else -> {}
            }
        }
        var main: MainFunction? = null
        for (declaration in file.declarations) {
            if (declaration !is FunctionDeclaration || !isSupportedMain(declaration)) {
                unsupported(declaration.node, "Declarations other than 'fun main() { ... }' are")
                continue
            }
            val body = declaration.body!!
            val function = MainFunction(BodyChecker(tree, file, diagnostics).check(body), body.node.end - 1)
            if (main != null) { // 7.2.5
                val name = declaration.name!!
                diagnostics += Diagnostic(name.start, name.end, "The function 'main' is already declared in this file")
            }
            main = function
        }
        return CheckedFile(main)
    }

    private fun isSupportedMain(function: FunctionDeclaration): Boolean =
        function.name?.value == "main" && function.modifiers.node == null && function.typeParameters.isEmpty() &&
            function.receiver == null && function.parameters.isEmpty() && function.returnType == null &&
            function.constraints.isEmpty() && function.body != null

    private fun unsupported(at: SyntaxElement, what: String) {
        diagnostics += unsupportedDiagnostic(at, what)
    }

    /** @property file エラーがあれば、分かった所までの内容 */
    class Result(val file: CheckedFile, val diagnostics: List<Diagnostic>)

    companion object {
        fun check(tree: SyntaxTree): Result {
            require(tree.diagnostics.isEmpty()) { "構文の誤りがある木は検査できない" }
            val checker = Checker(tree)
            val file = checker.check()
            return Result(file, checker.diagnostics.sortedBy { it.start })
        }
    }
}

/** @param what 文の主語と be 動詞 */
internal fun unsupportedDiagnostic(at: SyntaxElement, what: String) = Diagnostic(at.start, at.end, "$what not yet supported")
