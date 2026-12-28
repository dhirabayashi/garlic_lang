package garlic.compiler.syntax

import garlic.compiler.syntax.TokenKind.END_OF_FILE
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 木がソースを完全に復元できることと、節の範囲が子の範囲と合うことを確かめる */
internal fun checkLossless(tree: SyntaxTree) {
    val text = StringBuilder()
    val stack = ArrayDeque<SyntaxElement>(listOf(tree.root))
    while (stack.isNotEmpty()) {
        when (val element = stack.removeLast()) {
            is Token -> {
                assertEquals(text.length, element.start, "すき間か重なりがある: $element")
                text.append(tree.textOf(element))
            }
            is SyntaxNode -> {
                assertEquals(element.start, element.children.firstOrNull()?.start ?: element.end)
                assertEquals(element.end, element.children.lastOrNull()?.end ?: element.start)
                assertEquals(element.kind == NodeKind.MISSING || element.kind == NodeKind.MISSING_TOKEN, element.children.isEmpty())
                if (element.kind != NodeKind.FRAGMENT) {
                    val first = element.children.firstOrNull() as? Token
                    assertTrue(first?.kind?.isSkipped != true, "節が空白から始まる: ${element.kind}")
                }
                stack.addAll(element.children.asReversed())
            }
        }
    }
    assertEquals(tree.source.text, text.toString())
    assertEquals(END_OF_FILE, (tree.root.children.last() as Token).kind)
}

/** 型付きの読み取り口を通して、構造が分かる文字列にする。欠けた部分は `<?>`、誤った部分は `<!>` */
internal class SyntaxRenderer(private val tree: SyntaxTree) {
    private fun text(token: Token?) = token?.let(tree::textOf)

    fun render(e: ExpressionSyntax?): String = when (e) {
        null -> "<?>"
        is ErrorExpression -> "<!>"
        is BinaryExpression -> "(${render(e.left)} ${text(e.operator) ?: "<!>"} ${render(e.right)})"
        is InfixCallExpression -> "(${render(e.left)} ${text(e.function)} ${render(e.right)})"
        is IsExpression -> "(${render(e.operand)} ${if (e.isNegated) "!is" else "is"} ${render(e.type)})"
        is AsExpression -> "(${render(e.operand)} ${if (e.isSafe) "as?" else "as"} ${render(e.type)})"
        is PrefixExpression -> "(${text(e.operator)}${render(e.operand)})"
        is PostfixExpression -> "(${render(e.operand)}${text(e.operator)})"
        is CallExpression -> render(e.callee) + render(e.typeArguments) + e.arguments.joinToString(", ", "(", ")") {
            if (it == null) "<?>" else {
                (it.name?.let { name -> "${text(name)} = " } ?: "") + (if (it.isSpread) "*" else "") + render(it.expression)
            }
        }
        is IndexExpression -> render(e.receiver) + e.indices.joinToString(", ", "[", "]") { render(it) }
        is MemberExpression -> render(e.receiver) + (if (e.isSafe) "?." else ".") + (text(e.name) ?: "<?>")
        is ReferenceExpression ->
            (e.receiver?.let(::render) ?: "") + render(e.typeArguments) + "::" + if (e.isClass) "class" else text(e.name) ?: "<?>"
        is ParenthesizedExpression -> "paren(${render(e.expression)})"
        is NameExpression -> text(e.name)!!
        is LiteralExpression -> text(e.literal)!!
        is StringLiteral -> e.parts.joinToString("", "\"", "\"") {
            when (it) {
                is StringLiteral.Text -> it.value ?: "<!>"
                is StringLiteral.Template -> "\${${render(it.expression)}}"
            }
        }
        is ThisExpression -> "this" + (text(e.label) ?: "")
        is SuperExpression -> "super" + (e.type?.let { "<${render(it)}>" } ?: "") + (text(e.label) ?: "")
        is ReturnExpression -> "(return${text(e.label) ?: ""}${e.value?.let { " " + render(it) } ?: ""})"
        is BreakExpression -> "break" + (text(e.label) ?: "")
        is ContinueExpression -> "continue" + (text(e.label) ?: "")
    }

    fun render(t: TypeSyntax?): String = when (t) {
        null -> "<?>"
        is ErrorType -> "<!>"
        is UserType -> t.parts.joinToString(".") { (text(it.name) ?: "<?>") + render(it.typeArguments) }
        is NullableType -> render(t.type) + "?"
        is ParenthesizedType -> "paren(${render(t.type)})"
        is FunctionType -> "(" + (t.receiver?.let { render(it) + "." } ?: "") + t.parameters.joinToString(", ", "(", ")") {
            if (it == null) "<?>" else (it.name?.let { name -> "${text(name)}: " } ?: "") + render(it.type)
        } + " -> ${render(t.result)})"
    }

    private fun render(arguments: List<TypeProjection?>): String =
        if (arguments.isEmpty()) "" else arguments.joinToString(", ", "<", ">") {
            if (it == null) "<?>" else if (it.isStar) "*" else (it.variance?.let { v -> "${text(v)} " } ?: "") + render(it.type)
        }
}
