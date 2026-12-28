package garlic.compiler.syntax

import garlic.compiler.syntax.TokenKind.END_OF_FILE
import java.lang.management.ManagementFactory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 今のスレッドが使った CPU 時間(ナノ秒)。経過時間と違い、ほかの処理でマシンが混んでいても大きく変わらない */
internal fun cpuTime(): Long = ManagementFactory.getThreadMXBean().currentThreadCpuTime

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
                if (element.kind != NodeKind.FRAGMENT && element.kind != NodeKind.SOURCE_FILE) {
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
        is CallExpression -> render(e.callee) + renderTypeArguments(e.typeArguments) + renderArguments(e.node.valueArguments()) + (e.trailingLambda?.let { " " + render(it) } ?: "")
        is IndexExpression -> render(e.receiver) + e.indices.joinToString(", ", "[", "]") { render(it) }
        is MemberExpression -> render(e.receiver) + (if (e.isSafe) "?." else ".") + (text(e.name) ?: "<?>")
        is ReferenceExpression ->
            (e.receiver?.let(::render) ?: "") + renderTypeArguments(e.typeArguments) + "::" + if (e.isClass) "class" else text(e.name) ?: "<?>"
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
        is ElseExpression -> "(${render(e.operand)} else ${render(e.block)})"
        is IfExpression -> "if " + (e.initializer?.let { render(it) + "; " } ?: "") + render(e.condition) + " " +
            render(e.thenBlock) + if (e.hasElse) " else " + (e.elseIf?.let(::render) ?: render(e.elseBlock)) else ""
        is WhenExpression -> "when " + (if (e.hasSubject) {
            (e.subjectName?.let { "val ${text(it)}${typed(e.subjectType)} = " } ?: "") + render(e.subject) + " "
        } else "") + e.entries.joinToString("; ", "{", "}", transform = ::render)
        is LambdaExpression -> (text(e.label) ?: "") + "{" + (e.parameters?.let { p -> p.joinToString(", ") { render(it) } + " -> " } ?: "") +
            render(e.statements) + "}"
        is AnonymousFunction -> "fun " + (e.receiver?.let { render(it) + "." } ?: "") + renderParameters(e.parameters) + typed(e.returnType) + (e.expression?.let { " = " + render(it) } ?: (" " + render(e.body)))
    }

    private fun renderArguments(arguments: List<ValueArgument?>?): String = arguments?.joinToString(", ", "(", ")") {
        if (it == null) "<?>" else {
            (it.name?.let { name -> "${text(name)} = " } ?: "") + (if (it.isSpread) "*" else "") + render(it.expression)
        }
    } ?: ""

    private fun renderParameters(parameters: List<FunctionParameter?>) = parameters.joinToString(", ", "(", ")") {
        if (it == null) "<?>" else render(it.modifiers) + (text(it.name) ?: "<?>") + ": " + render(it.type) + initializer(it.default)
    }

    private fun initializer(e: ExpressionSyntax?) = if (e == null) "" else " = " + render(e)

    // ---- 宣言。アノテーションは `@A`、修飾子は並びの順、クラスの本体は `{メンバー; ...}` ----

    fun render(file: SourceFile): String = (
        file.annotations.map { "@file:" + render(it).removePrefix("@") } +
            listOfNotNull(file.packageName?.let { "package " + render(it) }) +
            file.imports.map { "import ${render(it.name)}${if (it.isAll) ".*" else ""}${it.alias?.let { a -> " as " + text(a) } ?: ""}" } +
            file.declarations.map { render(it) }
        ).joinToString("; ")

    private fun render(name: QualifiedName?) = name?.names?.joinToString(".") { text(it) ?: "<?>" } ?: "<?>"

    private fun render(a: Annotation): String = "@" + render(a.name) + renderArguments(a.arguments)

    private fun render(m: Modifiers): String = (m.annotations.map(::render) + m.keywords.map { text(it)!! }).joinToString("") { "$it " }

    private fun renderTypeParameters(parameters: List<TypeParameter?>) = if (parameters.isEmpty()) "" else
        parameters.joinToString(", ", "<", ">") { if (it == null) "<?>" else render(it.modifiers) + (text(it.name) ?: "<?>") + typed(it.bound) }

    private fun renderConstraints(constraints: List<TypeConstraint>) = if (constraints.isEmpty()) "" else
        constraints.joinToString(", ", " where ") { (text(it.name) ?: "<?>") + ": " + render(it.bound) }

    private fun renderBody(body: Block?, expression: ExpressionSyntax?) = initializer(expression) + (body?.let { " " + render(it) } ?: "")

    private fun renderName(typeParameters: List<TypeParameter?>, receiver: TypeSyntax?, name: Token?) =
        renderTypeParameters(typeParameters).let { if (it.isEmpty()) it else "$it " } + (receiver?.let { render(it) + "." } ?: "") + (text(name) ?: "<?>")

    private fun render(a: Accessor?, keyword: String): String = if (a == null) "" else " " + render(a.modifiers) + keyword +
        (a.parameter?.let { "(" + render(it.modifiers) + (text(it.name) ?: "_") + typed(it.type) + ")" } ?: "") + typed(a.returnType) + renderBody(a.body, a.expression)

    private fun render(d: DeclarationSyntax): String = render(d.modifiers) + when (d) {
        is VariableDeclaration -> (if (d.isVar) "var " else "val ") + (d.destructuring?.let(::renderDestructuring) ?: text(d.name) ?: "<?>") +
            typed(d.type) + initializer(d.initializer)
        is FunctionDeclaration -> "fun " + renderName(d.typeParameters, d.receiver, d.name) + renderParameters(d.parameters) +
            typed(d.returnType) + renderConstraints(d.constraints) + renderBody(d.body, d.expression)
        is PropertyDeclaration -> (if (d.isVar) "var " else "val ") + renderName(d.typeParameters, d.receiver, d.name) +
            typed(d.type) + renderConstraints(d.constraints) + initializer(d.initializer) + render(d.getter, "get") + render(d.setter, "set")
        is ClassDeclaration -> (if (d.isInterface) "interface " else "class ") + (text(d.name) ?: "<?>") + renderTypeParameters(d.typeParameters) +
            (d.primaryConstructor?.let { c ->
                (if (c.modifiers.node == null) "" else " " + render(c.modifiers) + "constructor") + c.parameters.joinToString(", ", "(", ")") {
                    if (it == null) "<?>" else render(it.modifiers) + (it.propertyKeyword?.let { k -> text(k) + " " } ?: "") +
                        (text(it.name) ?: "<?>") + ": " + render(it.type) + initializer(it.default)
                }
            } ?: "") +
            (if (d.supertypes.isEmpty()) "" else d.supertypes.joinToString(", ", " : ") { render(it.type) + renderArguments(it.arguments) }) +
            renderConstraints(d.constraints) + if (d.hasBody) " {" + (d.entries.map(::render) + d.members.map(::render)).joinToString("; ") + "}" else ""
        is SecondaryConstructor -> "constructor" + renderParameters(d.parameters) +
            (d.delegation?.let { " : " + (if (it.isSuper) "super" else "this") + renderArguments(it.arguments) } ?: "") + renderBody(d.body, null)
        is Initializer -> "init " + render(d.body)
        is TestDeclaration -> "test ${render(d.name)} ${render(d.body)}"
    }

    private fun render(e: EnumEntry): String = e.annotations.joinToString("") { render(it) + " " } + (text(e.name) ?: "<?>") + renderArguments(e.arguments) +
        if (e.hasBody) e.members.joinToString("; ", " {", "}") { render(it) } else ""

    private fun typed(type: TypeSyntax?) = if (type == null) "" else ": ${render(type)}"

    private fun render(entry: WhenEntry): String =
        (if (entry.isElse) "else" else entry.conditions.joinToString(", ") {
            (it.operator?.let { o -> text(o) + " " } ?: "") + if (it.type != null) render(it.type) else render(it.expression)
        }) + (entry.guard?.let { " if " + render(it) } ?: "") + " -> " + (entry.body?.let(::render) ?: render(entry.statement))

    fun render(block: Block?): String = if (block == null) "<?>" else "{" + render(block.statements) + "}"

    fun render(statements: List<StatementSyntax>): String = statements.joinToString("; ") { render(it) }

    private fun render(v: Variable?): String = if (v == null) "<?>" else
        (v.destructuring?.let(::renderDestructuring) ?: if (v.isUnderscore) "_" else text(v.name) ?: "<?>") + typed(v.type)

    private fun renderDestructuring(entries: List<Variable?>) = entries.joinToString(", ", "(", ")") { render(it) }

    fun render(s: StatementSyntax?): String = when (s) {
        null -> "<?>"
        is ExpressionSyntax -> render(s as ExpressionSyntax?)
        is DeclarationSyntax -> render(s as DeclarationSyntax)
        is Assignment -> "${render(s.target)} ${text(s.operator)} ${render(s.value)}"
        is ForLoop -> "${text(s.label) ?: ""}for ${render(s.variable)} in ${render(s.iterable)} ${render(s.body)}"
        is WhileLoop -> "${text(s.label) ?: ""}while ${render(s.condition)} ${render(s.body)}"
        is DoWhileLoop -> "${text(s.label) ?: ""}do ${render(s.body)} while ${render(s.condition)}"
    }

    fun render(t: TypeSyntax?): String = when (t) {
        null -> "<?>"
        is ErrorType -> "<!>"
        is UserType -> t.parts.joinToString(".") { (text(it.name) ?: "<?>") + renderTypeArguments(it.typeArguments) }
        is NullableType -> render(t.type) + "?"
        is ParenthesizedType -> "paren(${render(t.type)})"
        is FunctionType -> "(" + (t.receiver?.let { render(it) + "." } ?: "") + t.parameters.joinToString(", ", "(", ")") {
            if (it == null) "<?>" else (it.name?.let { name -> "${text(name)}: " } ?: "") + render(it.type)
        } + " -> ${render(t.result)})"
    }

    private fun renderTypeArguments(arguments: List<TypeProjection?>): String =
        if (arguments.isEmpty()) "" else arguments.joinToString(", ", "<", ">") {
            if (it == null) "<?>" else if (it.isStar) "*" else (it.variance?.let { v -> "${text(v)} " } ?: "") + render(it.type)
        }
}
