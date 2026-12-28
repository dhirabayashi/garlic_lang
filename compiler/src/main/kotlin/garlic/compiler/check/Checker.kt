package garlic.compiler.check

import garlic.compiler.syntax.*
import garlic.compiler.syntax.TokenKind.*
import java.math.BigInteger

/**
 * 型検査。構文の誤りのない木だけを受け取る。
 *
 * 今は、引数のない `fun main() { ... }` と、文字列か整数のリテラルを渡す `println` だけに対応する。
 * それ以外は、黙って無視せずに、まだ対応していないというエラーにする。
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
            val function = mainFunction(declaration)
            if (main != null) report(declaration.name!!, "The function 'main' is already declared in this file") // 7.2.5
            main = function
        }
        return CheckedFile(main)
    }

    private fun isSupportedMain(function: FunctionDeclaration): Boolean =
        function.name?.value == "main" && function.modifiers.node == null && function.typeParameters.isEmpty() &&
            function.receiver == null && function.parameters.isEmpty() && function.returnType == null &&
            function.constraints.isEmpty() && function.body != null

    private fun mainFunction(function: FunctionDeclaration): MainFunction {
        val body = function.body!!
        return MainFunction(statements(body.statements), body.node.end - 1)
    }

    private fun statements(statements: List<StatementSyntax>): List<PrintlnCall> =
        statements.mapIndexedNotNull { i, statement -> statement(statement, previous = statements.getOrNull(i - 1)) }

    private fun statement(statement: StatementSyntax, previous: StatementSyntax?): PrintlnCall? {
        if (statement !is ExpressionSyntax) {
            unsupported(statement.node, "This statement is")
            return null
        }
        if (statement is CallExpression) return call(statement)
        if (hasNoEffect(statement)) {
            report(statement.node, noEffectMessage(statement, previous))
        } else {
            unsupported(statement.node, "This expression is")
        }
        return null
    }

    // ---- 式の文(6.3.1) ----

    /** 値を使わない文として書けない式か。型が決まらないと分からないものは false */
    private fun hasNoEffect(expression: ExpressionSyntax): Boolean = when (expression) {
        is LiteralExpression, is StringLiteral, is LambdaExpression, is AnonymousFunction, is IndexExpression,
        is MemberExpression, is ReferenceExpression, is IsExpression, is AsExpression, is ThisExpression -> true
        is NameExpression -> expression.name.value != "Unit"
        is BinaryExpression -> expression.operator?.kind != ELVIS
        is PrefixExpression -> expression.operator.kind != PLUS_PLUS && expression.operator.kind != MINUS_MINUS
        is PostfixExpression -> expression.operator.kind == NOT_NULL
        is ParenthesizedExpression -> expression.expression?.let(::hasNoEffect) ?: false
        else -> false
    }

    private fun noEffectMessage(expression: ExpressionSyntax, previous: StatementSyntax?): String {
        if (expression is LambdaExpression && expression.label == null && expression.parameters == null) {
            return "Garlic has no block statement, and this lambda is never called; if you need a scope, use 'run { ... }'"
        }
        val sign = firstToken(expression.node)
        val isOnNextLine = previous != null && tree.source.lineAt(previous.node.end - 1) < tree.source.lineAt(sign.start)
        if (isOnNextLine && (sign.kind == PLUS || sign.kind == MINUS)) { // 1.9
            return "The value of this expression is not used; to continue the previous line, put '${sign.kind.text}' at the end of that line"
        }
        return "The value of this expression is not used"
    }

    private tailrec fun firstToken(node: SyntaxNode): Token = when (val first = node.children.first()) {
        is Token -> first
        is SyntaxNode -> firstToken(first)
    }

    // ---- 呼び出し ----

    private fun call(call: CallExpression): PrintlnCall? {
        val name = (call.callee as? NameExpression)?.name
        if (name?.value != "println") { // 名前の解決がまだないので、存在しない関数とは区別できない
            unsupported(call.node, "Calling anything other than 'println' is")
            return null
        }
        val argument = call.arguments.singleOrNull()
        if (argument == null || argument.name != null || argument.isSpread || call.trailingLambda != null || call.typeArguments.isNotEmpty()) {
            unsupported(call.node, "Calling 'println' with anything other than one argument is")
            return null
        }
        return constant(argument.expression!!)?.let { PrintlnCall(it, call.node.start) }
    }

    private fun constant(expression: ExpressionSyntax): Constant? {
        val literal = (expression as? LiteralExpression)?.literal
        if (literal?.kind == INT_LITERAL) {
            val value = literal.value as BigInteger
            if (value.bitLength() < Long.SIZE_BITS) return Constant.Int64(value.toLong())
            report(literal, "The value does not fit in Int; for a BigInt, write '${tree.textOf(literal)}n'") // 4.2.2
            return null
        }
        if (expression is StringLiteral && expression.parts.all { it is StringLiteral.Text }) {
            return Constant.Text(expression.parts.joinToString("") { (it as StringLiteral.Text).value!! })
        }
        unsupported(expression.node, "An argument other than an integer literal or a string literal without templates is")
        return null
    }

    // ---- 報告 ----

    private fun report(at: SyntaxElement, message: String) {
        diagnostics += Diagnostic(at.start, at.end, message)
    }

    /** @param what 文の主語と be 動詞 */
    private fun unsupported(at: SyntaxElement, what: String) = report(at, "$what not yet supported")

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
