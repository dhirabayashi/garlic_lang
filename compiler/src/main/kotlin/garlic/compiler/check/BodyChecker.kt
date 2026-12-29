package garlic.compiler.check

import garlic.compiler.syntax.*
import garlic.compiler.syntax.TokenKind.*
import java.math.BigInteger

/**
 * 関数 1 つの本体を検査する。
 *
 * 式の検査は、誤りがあれば報告して null を返す。null を受け取った側は、同じ誤りから生まれるエラーを重ねて出さない。
 */
internal class BodyChecker(private val tree: SyntaxTree, private val file: SourceFile, private val diagnostics: MutableList<Diagnostic>) {
    /** @property variable 型が分からなければ null */
    private class Local(val isVar: Boolean, val variable: LocalVariable?, var isAssigned: Boolean)

    private val locals = mutableMapOf<String, Local>()

    /** 対応していない文や式があったか。その中で代入や `return` をしたかもしれないので、後は代入の有無を判定しない */
    private var assignmentsAreUnknown = false

    fun check(body: Block): List<Statement> {
        val statements = body.statements
        return statements.mapIndexedNotNull { i, statement -> statement(statement, previous = statements.getOrNull(i - 1)) }
    }

    // ---- 文 ----

    /** @return 誤りがあるか、実行するものがなければ null */
    private fun statement(statement: StatementSyntax, previous: StatementSyntax?): Statement? = when (statement) {
        is VariableDeclaration -> variableDeclaration(statement)
        is Assignment -> assignment(statement)
        is ExpressionSyntax -> expressionStatement(statement, previous)
        else -> {
            unsupported(statement.node, "This statement is")
            null
        }
    }

    private fun variableDeclaration(declaration: VariableDeclaration): Statement? {
        val name = declaration.name
        if (name == null || declaration.modifiers.node != null) {
            unsupported(declaration.node, "This declaration is")
            val names = if (name != null) listOf(name) else declaration.destructuring.orEmpty().mapNotNull { it?.name }
            for (each in names) locals[each.value as String] = Local(declaration.isVar, null, isAssigned = true)
            return null
        }
        val declaredType = declaration.type?.let(::type)
        val initializer = declaration.initializer
        // 型が分からなければ、初期化子の整数リテラルが収まるかも分からない(4.2.2)ので、初期化子を調べない
        val value = if (initializer == null || declaration.type != null && declaredType == null) null else expression(initializer, declaredType)
        if (declaration.type == null && initializer == null) { // 6.2.1 の規則 2
            report(declaration.node, "The variable '${name.value}' needs a type or an initializer")
        }

        // 初期化子の中では、この変数はまだ見えない(6.2.2)
        if (name.value in locals) {
            report(name, "The variable '${name.value}' is already declared in this block")
            // どちらの宣言のつもりか分からないので、後の使い方は調べない
            locals[name.value as String] = Local(isVar = true, variable = null, isAssigned = true)
            return null
        }
        val variable = (declaredType ?: value?.type)?.let { LocalVariable(name.value as String, it) }
        locals[name.value as String] = Local(declaration.isVar, variable, isAssigned = initializer != null)
        return if (variable != null && value != null) Statement.Assign(variable, value, declaration.node.start) else null
    }

    private fun assignment(assignment: Assignment): Statement? {
        val operatorToken = assignment.operator
        val local = target(assignment.target!!)
        if (operatorToken.kind == ASSIGN) { // 6.4.2
            val value = if (local?.variable == null) {
                checkWithoutType(assignment.value!!)
                null
            } else {
                expression(assignment.value!!, local.variable.type)
            }
            if (local == null || !canAssign(assignment.target!!, local)) return null
            local.isAssigned = true
            return if (local.variable != null && value != null) Statement.Assign(local.variable, value, assignment.node.start) else null
        }

        // 6.4.4。対象を読んでから、右辺を評価する
        val operator = arithmeticOperator(operatorToken.kind)
        if (operator == null) {
            unsupported(assignment.node, "This assignment is")
            return null
        }
        if (local == null || !canUpdate(assignment.target!!, local)) {
            checkWithoutType(assignment.value!!)
            return null
        }
        val current = local.variable?.let { Operand.Typed(Expression.Read(it)) }
        val result = arithmetic(assignment.node, operator, operatorToken, current, operand(assignment.value!!), assignment.value!!) ?: return null
        return Statement.Assign(local.variable!!, result, assignment.node.start)
    }

    /** 代入の対象にする変数を探す(6.4.1)。変数でなければ、報告して null を返す */
    private fun target(target: ExpressionSyntax): Local? = when (target) {
        is ParenthesizedExpression -> target(target.expression!!)
        is NameExpression -> lookUp(target)
        is IndexExpression, is MemberExpression -> {
            unsupported(target.node, "Assigning to this expression is")
            null
        }
        else -> throw IllegalArgumentException("${target.node.kind} は代入の対象にならない。構文解析で拒んでいるはず")
    }

    /** `=` で代入できるか */
    private fun canAssign(target: ExpressionSyntax, local: Local): Boolean {
        if (local.isVar || !local.isAssigned || assignmentsAreUnknown) return true
        report(target.node, "This variable is a 'val' that already has a value; to assign it again, declare it with 'var'")
        return false
    }

    /** 複合代入や `++` のように、読んでから代入できるか */
    private fun canUpdate(target: ExpressionSyntax, local: Local): Boolean {
        val canUpdate = canRead(target, local) && canAssign(target, local)
        local.isAssigned = true // 誤りがあっても、代入のつもりだったとみなす
        return canUpdate
    }

    private fun canRead(at: ExpressionSyntax, local: Local): Boolean { // 6.2.3
        if (local.isAssigned || assignmentsAreUnknown) return true
        report(at.node, "This variable has not been assigned a value yet")
        return false
    }

    /** 見つからなければ、報告して null を返す */
    private fun lookUp(expression: NameExpression): Local? {
        val name = expression.name.value as String
        locals[name]?.let { return it }
        // 対応していない宣言が表す名前かもしれない。その宣言は報告済み
        val isDeclaredElsewhere = file.packageName != null || file.imports.isNotEmpty() || file.declarations.any {
            it is PropertyDeclaration && it.name?.value == name || it is ClassDeclaration && it.name?.value == name
        }
        if (!isDeclaredElsewhere) report(expression.node, "The name '$name' cannot be found")
        return null
    }

    // ---- 式の文(6.3.1) ----

    private fun expressionStatement(expression: ExpressionSyntax, previous: StatementSyntax?): Statement? {
        if (hasNoEffect(expression)) {
            report(expression.node, noEffectMessage(expression, previous))
            return null
        }
        return when (expression) {
            is ParenthesizedExpression -> expressionStatement(expression.expression!!, previous = null)
            is CallExpression -> call(expression)
            is PrefixExpression -> increment(expression.node, expression.operand!!, expression.operator, isPrefix = true)?.let { update(it, expression) }
            is PostfixExpression ->
                if (expression.operator.kind == QUESTION) unsupportedExpression(expression)
                else increment(expression.node, expression.operand!!, expression.operator, isPrefix = false)?.let { update(it, expression) }
            else -> unsupportedExpression(expression)
        }
    }

    /** 値を使わない `x++` は `x = x + 1` と同じ */
    private fun update(increment: Expression.Increment, expression: ExpressionSyntax): Statement {
        val variable = increment.variable
        val value = Expression.Arithmetic(increment.operator, Expression.Read(variable), Expression.Int64(1), increment.operatorStart)
        return Statement.Assign(variable, value, expression.node.start)
    }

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

    private fun call(call: CallExpression): Statement? {
        val name = (call.callee as? NameExpression)?.name
        if (name?.value != "println") { // 関数の解決がまだないので、存在しない関数とは区別できない
            unsupported(call.node, "Calling anything other than 'println' is")
            return null
        }
        val argument = call.arguments.singleOrNull()
        if (argument == null || argument.name != null || argument.isSpread || call.trailingLambda != null || call.typeArguments.isNotEmpty()) {
            unsupported(call.node, "Calling 'println' with anything other than one argument is")
            return null
        }
        return expression(argument.expression!!)?.let { Statement.Println(it, call.node.start) }
    }

    // ---- 式 ----

    /** 演算の途中の値。整数リテラル式は、全体の値が決まるまで型を決めない(4.2.1) */
    private sealed interface Operand {
        class IntegerLiteral(val value: BigInteger) : Operand
        class Typed(val expression: Expression) : Operand
    }

    /** @param expected 期待される型。なければ null */
    private fun expression(syntax: ExpressionSyntax, expected: Type? = null): Expression? {
        val expression = typed(syntax, operand(syntax), canBeBigInt = expected == null) ?: return null
        if (expected == null || expression.type == expected) return expression
        report(syntax.node, "The type of this expression is ${expression.type}, but $expected is expected")
        return null
    }

    /** 期待される型が分からない式の中の誤りを探す。式全体が整数リテラル式なら、収まるかは分からないので調べない */
    private fun checkWithoutType(syntax: ExpressionSyntax) {
        operand(syntax)
    }

    /** これより大きな整数リテラル式の一部ではない [operand] の型を決める(4.2.2) */
    private fun typed(syntax: ExpressionSyntax, operand: Operand?, canBeBigInt: Boolean = true): Expression? = when (operand) {
        null -> null
        is Operand.Typed -> operand.expression
        is Operand.IntegerLiteral ->
            if (operand.value.bitLength() < Long.SIZE_BITS) {
                Expression.Int64(operand.value.toLong())
            } else {
                val hint = if (syntax is LiteralExpression && canBeBigInt) "; for a BigInt, add the suffix 'n'" else ""
                report(syntax.node, "The value does not fit in Int$hint")
                null
            }
    }

    private fun operand(syntax: ExpressionSyntax): Operand? = when (syntax) {
        is ParenthesizedExpression -> operand(syntax.expression!!)
        is LiteralExpression ->
            if (syntax.literal.kind == INT_LITERAL) Operand.IntegerLiteral(syntax.literal.value as BigInteger) else unsupportedExpression(syntax)
        is StringLiteral ->
            if (syntax.parts.all { it is StringLiteral.Text }) {
                Operand.Typed(Expression.Text(syntax.parts.joinToString("") { (it as StringLiteral.Text).value!! }))
            } else {
                unsupported(syntax.node, "A string template is")
                null
            }
        is NameExpression -> read(syntax)
        is PrefixExpression -> prefix(syntax)
        is PostfixExpression -> when (syntax.operator.kind) {
            PLUS_PLUS, MINUS_MINUS -> increment(syntax.node, syntax.operand!!, syntax.operator, isPrefix = false)?.let { Operand.Typed(it) }
            else -> unsupportedExpression(syntax)
        }
        is BinaryExpression -> binary(syntax)
        else -> unsupportedExpression(syntax)
    }

    private fun read(syntax: NameExpression): Operand? {
        if (syntax.name.value == "Unit" && "Unit" !in locals) return unsupportedExpression(syntax)
        val local = lookUp(syntax) ?: return null
        if (!canRead(syntax, local)) return null
        return local.variable?.let { Operand.Typed(Expression.Read(it)) }
    }

    /** `- - - a` の入れ子は、いくらでも深くなるので、再帰せずに内側から順に計算する */
    private fun prefix(syntax: PrefixExpression): Operand? {
        when (syntax.operator.kind) {
            PLUS_PLUS, MINUS_MINUS -> return increment(syntax.node, syntax.operand!!, syntax.operator, isPrefix = true)?.let { Operand.Typed(it) }
            PLUS, MINUS -> {}
            else -> return unsupportedExpression(syntax)
        }
        val chain = generateSequence(syntax) { (it.operand as? PrefixExpression)?.takeIf { inner -> inner.operator.kind == PLUS || inner.operator.kind == MINUS } }.toList()
        var operand = operand(chain.last().operand!!)
        for (expression in chain.asReversed()) operand = sign(expression, operand ?: return null)
        return operand
    }

    private fun sign(syntax: PrefixExpression, operand: Operand): Operand? {
        val operator = syntax.operator
        return when (operand) {
            is Operand.IntegerLiteral -> if (operator.kind == MINUS) Operand.IntegerLiteral(operand.value.negate()) else operand
            is Operand.Typed -> when {
                operand.expression.type != Type.INT -> {
                    report(syntax.node, "The operator '${operator.kind.text}' cannot be applied to ${operand.expression.type}")
                    null
                }
                operator.kind == MINUS -> Operand.Typed(Expression.Negate(operand.expression, operator.start))
                else -> operand
            }
        }
    }

    /** `a + b + c` の左への入れ子は、いくらでも深くなるので、再帰せずに内側から順に計算する */
    private fun binary(syntax: BinaryExpression): Operand? {
        if (arithmeticOperator(syntax.operator!!.kind) == null) return unsupportedExpression(syntax)
        val chain = generateSequence(syntax) { (it.left as? BinaryExpression)?.takeIf { left -> arithmeticOperator(left.operator!!.kind) != null } }.toList()
        var left = operand(chain.last().left!!)
        for (expression in chain.asReversed()) {
            val operator = arithmeticOperator(expression.operator!!.kind)!!
            val right = operand(expression.right!!)
            left = if (left is Operand.IntegerLiteral && right is Operand.IntegerLiteral) {
                literalArithmetic(expression, operator, left.value, right.value)
            } else {
                // 右の型が分からなければ、左の整数リテラルが収まるかも分からない
                val typedLeft = if (right == null) null else typed(expression.left!!, left)?.let { Operand.Typed(it) }
                arithmetic(expression.node, operator, expression.operator!!, typedLeft, right, expression.right!!)?.let { Operand.Typed(it) }
            }
        }
        return left
    }

    /** 整数リテラル式の値を、桁の制限なしで計算する(4.2.1) */
    private fun literalArithmetic(syntax: BinaryExpression, operator: ArithmeticOperator, left: BigInteger, right: BigInteger): Operand? {
        if ((operator == ArithmeticOperator.DIVIDE || operator == ArithmeticOperator.REMAINDER) && right.signum() == 0) {
            report(syntax.node, "This expression divides by zero")
            return null
        }
        return Operand.IntegerLiteral(
            when (operator) {
                ArithmeticOperator.PLUS -> left + right
                ArithmeticOperator.MINUS -> left - right
                ArithmeticOperator.TIMES -> left * right
                ArithmeticOperator.DIVIDE -> left.divide(right)
                ArithmeticOperator.REMAINDER -> left.remainder(right) // 符号は left に合わせる。mod とは違う
            },
        )
    }

    /** @param left 型が分からなければ null。そのときは、[right] の整数リテラルが収まるかも分からない */
    private fun arithmetic(
        at: SyntaxNode, operator: ArithmeticOperator, operatorToken: Token, left: Operand.Typed?, right: Operand?, rightSyntax: ExpressionSyntax,
    ): Expression? {
        if (left == null || right == null) return null
        val a = left.expression
        if (a.type == Type.STRING && operator == ArithmeticOperator.PLUS) { // 5.7.2
            unsupported(at, "String concatenation is")
            return null
        }
        val b = typed(rightSyntax, right) ?: return null
        if (a.type != Type.INT || b.type != Type.INT) {
            report(at, "The operator '${operatorToken.kind.text}' cannot be applied to ${a.type} and ${b.type}")
            return null
        }
        return Expression.Arithmetic(operator, a, b, operatorToken.start)
    }

    private fun increment(at: SyntaxNode, operand: ExpressionSyntax, operatorToken: Token, isPrefix: Boolean): Expression.Increment? {
        val local = target(operand) ?: return null
        if (!canUpdate(operand, local)) return null
        val variable = local.variable ?: return null
        if (variable.type != Type.INT) {
            report(at, "The operator '${operatorToken.kind.text}' cannot be applied to ${variable.type}")
            return null
        }
        val operator = if (operatorToken.kind == PLUS_PLUS) ArithmeticOperator.PLUS else ArithmeticOperator.MINUS
        return Expression.Increment(variable, operator, isPrefix, operatorToken.start)
    }

    /** 対応していない演算子なら null */
    private fun arithmeticOperator(kind: TokenKind): ArithmeticOperator? = when (kind) {
        PLUS, PLUS_ASSIGN -> ArithmeticOperator.PLUS
        MINUS, MINUS_ASSIGN -> ArithmeticOperator.MINUS
        STAR, STAR_ASSIGN -> ArithmeticOperator.TIMES
        SLASH, SLASH_ASSIGN -> ArithmeticOperator.DIVIDE
        PERCENT, PERCENT_ASSIGN -> ArithmeticOperator.REMAINDER
        else -> null
    }

    // ---- 型 ----

    /** 対応していない型なら、報告して null を返す */
    private fun type(type: TypeSyntax): Type? {
        if (type is ParenthesizedType) return type(type.type!!)
        val part = (type as? UserType)?.parts?.singleOrNull()?.takeIf { it.typeArguments.isEmpty() }
        return when (part?.name?.value) {
            "Int" -> Type.INT
            "String" -> Type.STRING
            else -> {
                unsupported(type.node, "This type is")
                null
            }
        }
    }

    // ---- 報告 ----

    private fun report(at: SyntaxElement, message: String) {
        diagnostics += Diagnostic(at.start, at.end, message)
    }

    private fun unsupported(at: SyntaxElement, what: String) {
        diagnostics += unsupportedDiagnostic(at, what)
        assignmentsAreUnknown = true
    }

    private fun unsupportedExpression(expression: ExpressionSyntax): Nothing? {
        unsupported(expression.node, "This expression is")
        return null
    }
}
