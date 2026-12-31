package garlic.compiler.check

import garlic.compiler.syntax.*
import garlic.compiler.syntax.Block as SyntaxBlock
import garlic.compiler.syntax.TokenKind.*
import java.math.BigInteger

/**
 * 関数 1 つの本体を検査する。
 *
 * 式の検査は、誤りがあれば報告して null を返す。null を受け取った側は、同じ誤りから生まれるエラーを重ねて出さない。
 */
internal class BodyChecker(
    private val tree: SyntaxTree, private val functions: Functions, private val diagnostics: MutableList<Diagnostic>,
    private val warnings: MutableList<Diagnostic>,
    private val function: FunctionContext,
) {
    private var scope = Scope(parent = null)
    private var localCount = 0

    /** 外側から順に並ぶ */
    private val loops = ArrayList<OpenLoop>()

    /** 検査している地点に、どの経路で届くか。検査は、実行と同じ順に進む */
    private var flow = Flow()

    /** 対応していない文や式があったか。その中で代入やジャンプをしたかもしれないので、後は代入の有無も、届くかどうかも判定しない */
    private var isFlowUnknown = false

    /** 届かない文として報告した範囲の中か。同じ範囲の文を、重ねて報告しない */
    private var isInUnreachable = false

    /** @param parameters 名前と、それが表す変数 */
    fun check(parameters: List<Pair<Token, LocalVariable>>, body: SyntaxBlock): Block {
        parameters.forEach { (name, variable) -> parameter(name, variable) }
        val block = block(body)
        if (function.returnType != Type.UNIT && flow.isReachable && !isFlowUnknown) { // 6.1.2
            val end = body.node.end
            diagnostics += Diagnostic(end - 1, end, "The function '${function.name}' can reach its end without returning a value of the type ${function.returnType}")
        }
        return block
    }

    /** `= 式` の本体。型が決まらなければ null */
    fun check(parameters: List<Pair<Token, LocalVariable>>, body: ExpressionSyntax): Block? {
        parameters.forEach { (name, variable) -> parameter(name, variable) }
        return result(body, function.returnType)?.let { Block(emptyList(), emptyList(), it, body.node.start) }
    }

    /** 引数の有効範囲は、本体のブロックの外側になる(6.2.2) */
    private fun parameter(name: Token, variable: LocalVariable) {
        // 同じ名前の引数が 2 つあれば、どちらのつもりか分からないので、使い方は調べない
        val local = Local(isVar = false, variable.takeUnless { name.value in scope.locals }, localCount++, loopDepth = 0, fixedAs = Local.PARAMETER)
        scope.locals[name.value as String] = local
        flow.declare(local, isAssigned = true)
    }

    /** 関数の結果になる式。ほかの式と違い、型は [Type.UNIT] でもよい */
    private fun result(syntax: ExpressionSyntax, expected: Type?): Expression? {
        val value = blockValue(syntax, if (expected == null) Expectation.None else Expectation.Of(expected)) ?: return null
        return if (expected == null) value else assignable(syntax, value, expected)
    }

    // ---- 文 ----

    /** 値を使わないブロック */
    private fun block(block: SyntaxBlock): Block = block(block.statements)

    private fun block(statements: List<StatementSyntax>): Block = inScope { Block(statements(statements), scope.variables) }

    private inline fun <T> inScope(check: () -> T): T {
        val outer = scope
        scope = Scope(outer)
        return unreachableRange { check() }.also { scope = outer }
    }

    /** [check] の中で見つけた届かない範囲を、[check] の終わりまでとする */
    private inline fun <T> unreachableRange(check: () -> T): T {
        val outer = isInUnreachable
        return check().also { isInUnreachable = outer }
    }

    /** [start] の始まりに届かなければ、[end] の終わりまでを報告する(6.1.2) */
    private fun warnIfUnreachable(start: SyntaxNode, end: SyntaxNode) {
        if (flow.isReachable || isFlowUnknown || isInUnreachable) return
        isInUnreachable = true
        warnings += Diagnostic(start.start, end.end, "This code cannot be reached", Warning.UNREACHABLE_CODE)
    }

    /** @param last [statements] の後に続く最後の式も含めた、ブロックの最後の文 */
    private fun statements(statements: List<StatementSyntax>, last: StatementSyntax? = statements.lastOrNull()): List<Statement> =
        statements.mapIndexedNotNull { i, statement ->
            warnIfUnreachable(statement.node, last!!.node)
            val next = statements.getOrNull(i + 1)
            if (next is ExpressionSyntax && isSplitReturn(statement, next) && hasNoEffect(next)) splitReturn = statement.node
            if (next is ParenthesizedExpression && hasNoEffect(next)) splitCallee = splitCallee(statement, next)
            statement(statement, previous = statements.getOrNull(i - 1))
        }

    /** 値を次の行に書いた `return`。値の側で報告するので、`return` では報告しない */
    private var splitReturn: SyntaxNode? = null

    /** `(` を次の行に書いた呼び出しの、関数の名前。`(` の側で報告するので、名前では報告しない */
    private var splitCallee: Token? = null

    /** [statement] が関数の名前で終わり、その次の行に [next] があれば、その名前 */
    private fun splitCallee(statement: StatementSyntax, next: ParenthesizedExpression): Token? {
        val name = lastToken(statement.node)
        val isSplit = name.kind == IDENTIFIER && scope.find(name.value as String) == null && functions.named(name.value).isNotEmpty() &&
            tree.source.lineAt(name.start) < tree.source.lineAt(next.node.start)
        return if (isSplit) name else null
    }

    /** 値の要る `return` のすぐ次の行に、[next] があるか */
    private fun isSplitReturn(statement: StatementSyntax?, next: ExpressionSyntax): Boolean =
        statement is ReturnExpression && statement.value == null && function.returnType != null && function.returnType != Type.UNIT &&
            tree.source.lineAt(statement.node.end - 1) < tree.source.lineAt(next.node.start)

    /** @return 誤りがあるか、実行するものがなければ null */
    private fun statement(statement: StatementSyntax, previous: StatementSyntax?): Statement? = when (statement) {
        is VariableDeclaration -> variableDeclaration(statement)
        is Assignment -> assignment(statement)
        is ForLoop -> forLoop(statement)
        is WhileLoop -> whileLoop(statement)
        is DoWhileLoop -> doWhileLoop(statement)
        is ExpressionSyntax -> expressionStatement(statement, previous)
        else -> {
            unsupported(statement.node, "This statement is")
            val name = (statement as? FunctionDeclaration)?.name ?: (statement as? ClassDeclaration)?.name
            if (name != null) scope.unknownNames += name.value as String
            null
        }
    }

    private fun variableDeclaration(declaration: VariableDeclaration): Statement? {
        val name = declaration.name
        if (name == null || declaration.modifiers.node != null) {
            unsupported(declaration.node, "This declaration is")
            val names = if (name != null) listOf(name) else declaration.destructuring.orEmpty().mapNotNull { it?.name }
            for (each in names) declare(each, declaration.isVar, variable = null, isAssigned = true)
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
        if (name.value in scope.locals) {
            report(name, "The variable '${name.value}' is already declared in this block")
            // どちらの宣言のつもりか分からないので、後の使い方は調べない
            declare(name, isVar = true, variable = null, isAssigned = true)
            return null
        }
        val variable = (declaredType ?: value?.type)?.let { LocalVariable(name.value as String, it, fixedValue = value.takeIf { !declaration.isVar }) }
        if (declaration.type == null && initializer == null) { // 報告済みなので、後の使い方は調べない
            declare(name, isVar = true, variable = null, isAssigned = true)
            return null
        }
        declare(name, declaration.isVar, variable, isAssigned = initializer != null)
        return if (variable != null && value != null) Statement.Assign(variable, value, declaration.node.start) else null
    }

    private fun declare(name: Token, isVar: Boolean, variable: LocalVariable?, isAssigned: Boolean, fixedAs: String? = null) {
        scope.parent?.find(name.value as String)?.let { // 6.2.2
            val hidden = if (it.isParameter) "a parameter" else "an outer variable"
            warnings += Diagnostic(name.start, name.end, "The variable '${name.value}' hides $hidden with the same name", Warning.NAME_SHADOWING)
        }
        val local = Local(isVar, variable, localCount++, loops.size, fixedAs)
        scope.locals[name.value as String] = local
        if (variable != null) scope.variables += variable
        flow.declare(local, isAssigned)
    }

    private fun assignment(assignment: Assignment): Statement? {
        (withoutParentheses(assignment.target!!) as? IndexExpression)?.let { return elementAssignment(assignment, it) }
        val operatorToken = assignment.operator
        val local = target(assignment.target!!)
        if (operatorToken.kind == ASSIGN) { // 6.4.2
            val value = if (local?.variable == null) {
                checkWithoutType(assignment.value!!)
                null
            } else {
                expression(assignment.value!!, local.variable.type)
            }
            if (local == null) return null
            if (!canAssign(assignment.target!!, local)) {
                flow.assign(local) // どの経路でも、もう代入済み
                return null
            }
            assign(assignment.target!!, local)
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

    private fun elementAssignment(assignment: Assignment, target: IndexExpression): Statement? {
        val operatorToken = assignment.operator
        val isPlain = operatorToken.kind == ASSIGN
        val operator = arithmeticOperator(operatorToken.kind)
        if (!isPlain && operator == null) {
            unsupported(assignment.node, "This assignment is")
            return null
        }
        val element = elementTarget(target, isRead = !isPlain)
        val valueSyntax = assignment.value!!
        if (isPlain) { // 6.4.2
            if (element == null) {
                checkWithoutType(valueSyntax)
                return null
            }
            return expression(valueSyntax, element.type)?.let { Statement.AssignElement(element, it, assignment.node.start) }
        }
        // 6.4.4
        val result = arithmetic(assignment.node, operator!!, operatorToken, element?.let { Operand.Typed(it) }, operand(valueSyntax), valueSyntax)
        return if (element == null || result == null) null else Statement.UpdateElement(element, operator, result.right, operatorToken.start, assignment.node.start)
    }

    /**
     * 代入の対象にする、配列の要素
     *
     * @param isRead 代入の前に読むか
     */
    private fun elementTarget(target: IndexExpression, isRead: Boolean): Expression.Element? {
        val receiver = target.receiver!!
        val value = operand(receiver)?.let { typed(receiver, it) }
        if (value?.type == Type.STRING) { // 6.4.1
            target.indices.forEach { checkWithoutType(it!!) }
            report(target.node, "A String cannot be changed")
            return null
        }
        return element(target, value, if (isRead) listOf("get", "set") else listOf("set"))
    }

    private tailrec fun withoutParentheses(syntax: ExpressionSyntax): ExpressionSyntax =
        if (syntax is ParenthesizedExpression) withoutParentheses(syntax.expression!!) else syntax

    /** 代入の対象にする変数を探す(6.4.1)。変数でなければ、報告して null を返す */
    private fun target(target: ExpressionSyntax): Local? = when (target) {
        is ParenthesizedExpression -> target(target.expression!!)
        is NameExpression -> lookUp(target)
        is MemberExpression -> {
            val receiver = if (isSizeOfValue(target)) operand(target.receiver!!) else null
            if (receiver is Operand.Typed && receiver.expression.type is Type.Array) report(target.node, "The 'size' of an array cannot be changed") // 3.4.6
            else unsupported(target.node, "Assigning to this expression is")
            null
        }
        else -> throw IllegalArgumentException("${target.node.kind} は代入の対象にならない。構文解析で拒んでいるはず")
    }

    /** `=` で代入できるか */
    private fun canAssign(target: ExpressionSyntax, local: Local): Boolean {
        if (local.fixedAs != null) { // 6.4.1
            report(target.node, "This is ${local.fixedAs}, and cannot be assigned; copy it to a 'var'")
            return false
        }
        if (local.isVar || isFlowUnknown || !flow.mayBeAssigned(local)) return true
        val has = if (flow.isAssigned(local)) "already has" else "may already have"
        report(target.node, "This variable is a 'val' that $has a value; to assign it again, declare it with 'var'")
        return false
    }

    private fun assign(target: ExpressionSyntax, local: Local) {
        if (!local.isVar && flow.isReachable && local.loopDepth < loops.size) loops.last().assignments += local to target
        flow.assign(local)
    }

    /** 複合代入や `++` のように、読んでから代入できるか */
    private fun canUpdate(target: ExpressionSyntax, local: Local): Boolean {
        val canUpdate = canRead(target, local) && canAssign(target, local)
        flow.assign(local) // 誤りがあっても、代入のつもりだったとみなす
        return canUpdate
    }

    private fun canRead(at: ExpressionSyntax, local: Local): Boolean { // 6.2.3
        if (isFlowUnknown || flow.isAssigned(local)) return true
        val hasNot = if (flow.mayBeAssigned(local) || local.loopDepth < loops.size) "may not have" else "has not"
        report(at.node, "This variable $hasNot been assigned a value yet")
        return false
    }

    /** 見つからなければ、報告して null を返す */
    private fun lookUp(expression: NameExpression): Local? {
        val name = expression.name.value as String
        scope.find(name)?.let { return it }
        // 対応していない宣言が表す名前かもしれない。その宣言は報告済み
        if (scope.isUnknown(name) || functions.isUnknown(name) || expression.name.start == splitCallee?.start) return null
        val isFunction = functions.named(name).isNotEmpty()
        report(expression.node, if (isFunction) "'$name' is a function, not a variable; to call it, write '$name(...)'" else "The name '$name' cannot be found")
        return null
    }

    // ---- ループ(6.5) ----

    private fun forLoop(syntax: ForLoop): Statement? {
        // `in` の後の式は、ループに入る前に 1 回だけ評価する。その中の break は、外側のループを指す(6.5.3)
        val iterable = withoutParentheses(syntax.iterable!!)
        val range = rangeSyntax(iterable)
        val bounds = range?.let(::bounds)
        val array = if (range == null) array(iterable) else null
        val elementType = if (range == null) (array?.type as Type.Array?)?.element else Type.INT.takeIf { bounds != null }
        val afterHeader = flow.copy()
        return loop(syntax.label) { loop ->
            inScope {
                val variable = forVariable(syntax.variable!!, elementType)
                val body = loopBody(loop) { block(syntax.body!!) }
                endOfIteration(loop)
                flow = afterHeader.merge(flow).merge(loop.breaks) // 要素がなければ、本体は実行しない
                val start = syntax.node.start
                when {
                    bounds != null -> Statement.ForRange(loop.id, variable, bounds.first, bounds.second, range.operator!!.kind == RANGE, body, start)
                    array != null -> Statement.ForArray(loop.id, variable, array, body, start)
                    else -> null
                }
            }
        }
    }

    /** 範囲の両端(5.7.4) */
    private fun bounds(range: BinaryExpression): Pair<Expression, Expression>? {
        val left = operand(range.left!!)
        val right = operand(range.right!!)
        if (left == null || right == null) return null
        val from = typed(range.left!!, left)
        val to = typed(range.right!!, right)
        if (from == null || to == null) return null
        if (from.type == Type.INT && to.type == Type.INT) return from to to
        if (from.type == to.type && from.type != Type.NOTHING) unsupported(range.node, "A range of ${from.type} values is")
        else cannotApply(range.node, range.operator!!, from.type, to.type)
        return null
    }

    /** `for` で回す配列 */
    private fun array(iterable: ExpressionSyntax): Expression? {
        val value = operand(iterable)?.let { typed(iterable, it) } ?: return null
        when {
            value.type is Type.Array -> return value
            value.type == Type.STRING || value.type == Type.NOTHING -> unsupported(iterable.node, "A 'for' over a value of the type ${value.type} is")
            isUnknownFunction("iterator") -> {}
            else -> report(iterable.node, "A value of the type ${value.type} has no elements for a 'for'")
        }
        return null
    }

    /** @param elementType 分からなければ null */
    private fun forVariable(syntax: Variable, elementType: Type?): LocalVariable? {
        val names = syntax.destructuring
        if (names != null) {
            unsupported(syntax.node, "Destructuring is")
            for (each in names) each?.name?.let { declare(it, isVar = false, variable = null, isAssigned = true) }
            return null
        }
        val typeSyntax = syntax.type
        val declaredType = typeSyntax?.let(::type)
        if (declaredType != null && elementType != null && declaredType != elementType) {
            report(typeSyntax.node, "The type of the elements is $elementType, but $declaredType is written here")
        }
        val name = syntax.name ?: return null
        val type = if (typeSyntax == null) elementType else declaredType
        val variable = type?.let { LocalVariable(name.value as String, it) }
        declare(name, isVar = false, variable, isAssigned = true, fixedAs = "the variable of a 'for'")
        return variable
    }

    private fun whileLoop(syntax: WhileLoop): Statement? = loop(syntax.label) { loop ->
        val condition = expression(syntax.condition!!, Type.BOOLEAN)
        val afterCondition = flow.copy()
        val body = loopBody(loop) { block(syntax.body!!) }
        endOfIteration(loop)
        // 条件が false になるのは、最初の回か、本体を実行した後
        val end = if (isTrue(syntax.condition!!)) Flow.unreachable() else afterCondition.merge(flow)
        flow = end.merge(loop.breaks)
        condition?.let { Statement.Loop(loop.id, isDoWhile = false, it, syntax.condition!!.node.start, body, syntax.node.start) }
    }

    private fun doWhileLoop(syntax: DoWhileLoop): Statement? = loop(syntax.label) { loop ->
        inScope { // 本体で宣言した変数は、条件でも使える(6.2.2)
            val body = loopBody(loop) { unreachableRange { Block(statements(syntax.body!!.statements), scope.variables) } }
            val condition = unreachableRange {
                warnIfUnreachable(syntax.condition!!.node, syntax.condition!!.node)
                expression(syntax.condition!!, Type.BOOLEAN)
            }
            endOfIteration(loop)
            val end = if (isTrue(syntax.condition!!)) Flow.unreachable() else flow
            flow = end.merge(loop.breaks)
            condition?.let { Statement.Loop(loop.id, isDoWhile = true, it, syntax.condition!!.node.start, body, syntax.node.start) }
        }
    }

    private inline fun loop(label: Token?, check: (OpenLoop) -> Statement?): Statement? {
        val loop = OpenLoop(label?.value as String?)
        loops += loop
        return check(loop).also { loops.removeLast() }
    }

    /** 終わった時点の [flow] は、本体の終わりと `continue` が合流した地点になる */
    private inline fun loopBody(loop: OpenLoop, check: () -> Block): Block {
        loop.isInBody = true
        val body = check()
        loop.isInBody = false
        flow = flow.merge(loop.continues)
        return body
    }

    /** [flow] が、次の回の始まりに続く地点であるときに呼ぶ。前の回に代入したかもしれない `val` への代入を、誤りにする */
    private fun endOfIteration(loop: OpenLoop) {
        for ((local, target) in loop.assignments) {
            if (flow.mayBeAssigned(local)) {
                if (isFlowUnknown) continue
                report(target.node, "This variable is a 'val' that may already have a value from an earlier iteration of the loop; to assign it again, declare it with 'var'")
            } else if (local.loopDepth < loops.size - 1) {
                loops[loops.size - 2].assignments += local to target
            }
        }
    }

    /** リテラルの `true` か(6.1.2 の規則 3) */
    private fun isTrue(condition: ExpressionSyntax): Boolean = when (condition) {
        is ParenthesizedExpression -> isTrue(condition.expression!!)
        is LiteralExpression -> condition.literal.kind == TRUE
        else -> false
    }

    /** `break` か `continue`(6.5.3) */
    private fun jump(at: ExpressionSyntax, label: Token?, isBreak: Boolean): Expression? {
        val loop = loops.lastOrNull { it.isInBody && (label == null || it.label == label.value) }
        if (loop == null) {
            val word = if (isBreak) "break" else "continue"
            report(at.node, if (label == null) "'$word' is not in the body of a loop" else "'$word' is not in the body of a loop with the label '${label.value}'")
        } else if (isBreak) {
            loop.breaks = loop.breaks.merge(flow)
        } else {
            loop.continues = loop.continues.merge(flow)
        }
        flow = Flow.unreachable()
        return loop?.let { Expression.Jump(it.id, isBreak) }
    }

    /** 5.13 */
    private fun returnExpression(syntax: ReturnExpression): Expression? {
        val label = syntax.label
        val value = syntax.value
        val expected = function.returnType
        val result = when {
            label != null && label.value != function.name -> {
                report(syntax.node, "'return' is not in a function or lambda with the label '${label.value}'")
                value?.let(::checkWithoutType)
                null
            }
            expected == null -> {
                report(syntax.node, "'return' cannot be used in a function whose return type is inferred; write the return type")
                value?.let(::checkWithoutType)
                null
            }
            value != null -> result(value, expected)?.let { Expression.Return(it) }
            expected == Type.UNIT -> Expression.Return(null)
            else -> {
                if (syntax.node !== splitReturn) report(syntax.node, "This 'return' needs a value of the type $expected")
                null
            }
        }
        flow = Flow.unreachable()
        return result
    }

    // ---- if(5.11) ----

    /**
     * `else if` の連鎖は、いくらでも長くなるので、再帰しない。
     *
     * @param expectation 値を使わなければ null。そのときの型は [Type.UNIT] になる
     */
    private fun conditional(syntax: IfExpression, expectation: Expectation?): Expression.If? {
        val outer = scope
        val variables = mutableListOf<LocalVariable>()
        val branches = mutableListOf<Expression.If.Branch?>()
        val types = mutableListOf<Type?>()
        var end = Flow.unreachable()
        // else がなければ、それだけを報告する。分岐の値の型は調べない
        val lacksElse = generateSequence(syntax) { it.elseIf }.last().elseBlock == null
        val branchExpectation = if (expectation != null && lacksElse) Expectation.Unknown else expectation

        fun body(block: SyntaxBlock): Block {
            val (body, type) = if (branchExpectation == null) block(block) to Type.UNIT else valueBlock(block, branchExpectation)
            types += type
            end = end.merge(flow)
            return body
        }

        var link = syntax
        while (true) {
            var initializer: Statement? = null
            link.initializer?.let {
                scope = Scope(scope, variables) // すべての分岐で使える(6.2.2)
                if (it.name != null && it.initializer == null) { // 6.2.1 の規則 3
                    report(it.node, "A variable declared in an 'if' needs an initializer")
                    declare(it.name!!, isVar = true, variable = null, isAssigned = true)
                } else {
                    initializer = variableDeclaration(it)
                }
            }
            val condition = expression(link.condition!!, Type.BOOLEAN)
            val otherwise = flow.copy()
            val body = body(link.thenBlock!!)
            branches += condition?.let { Expression.If.Branch(initializer, it, link.condition!!.node.start, body) }
            flow = otherwise
            link = link.elseIf ?: break
        }
        val otherwise = link.elseBlock?.let(::body)
        flow = if (otherwise == null) end.merge(flow) else end
        scope = outer

        if (expectation != null && lacksElse) {
            report(link.node, "An 'if' whose value is used needs an 'else' branch")
            return null
        }
        if (null in branches || null in types) return null
        val type = typeOfBranches(syntax, "An 'if' with branches", types.filterNotNull(), expectation) ?: return null
        return Expression.If(branches.filterNotNull(), otherwise, variables, type)
    }

    /**
     * `if` か `when` の型
     *
     * @param types 分岐の値の型。値を使わなければ [Type.UNIT]
     * @param expectation [conditional] と同じ
     * @return 決まらなければ null
     */
    private fun typeOfBranches(syntax: ExpressionSyntax, what: String, types: List<Type>, expectation: Expectation?): Type? {
        val distinct = types.distinct() - Type.NOTHING
        return when {
            expectation == null -> Type.UNIT
            distinct.isEmpty() -> Type.NOTHING
            expectation == Expectation.Unknown -> null
            distinct.size == 1 -> distinct.single()
            else -> { // 3.13
                unsupported(syntax.node, "$what of the types ${distinct.joinToString(" and ")} is")
                null
            }
        }
    }

    /** 値を使うブロック(5.1.2)と、その型。誤りがあるか、[expectation] から型が決まらなければ、型は null */
    private fun valueBlock(block: SyntaxBlock, expectation: Expectation) = valueBlock(block.statements, block.node, expectation)

    private fun valueBlock(all: List<StatementSyntax>, node: SyntaxNode, expectation: Expectation): Pair<Block, Type?> = inScope {
        val isStartReachable = flow.isReachable
        val last = all.lastOrNull() as? ExpressionSyntax
        val statements = statements(if (last == null) all else all.dropLast(1), all.lastOrNull())
        if (last != null) warnIfUnreachable(last.node, last.node)
        val value = last?.let { blockValue(it, expectation) }
        val valueType = (if (last == null) Type.UNIT else value?.type).takeUnless { it == Type.UNIT && isFlowUnknown }
        // 始まりにも届かないブロックは、どれも Nothing とせずに、値の型を使う。その後の式も、ふつうに検査できる
        val type = if (!flow.isReachable && (isStartReachable || valueType == Type.UNIT)) Type.NOTHING else valueType
        if (type == Type.UNIT && expectation is Expectation.Of && expectation.type != Type.UNIT) {
            report(all.lastOrNull()?.node ?: node, "The type of this branch is Unit, but ${expectation.type} is expected")
            return@inScope Block(statements, scope.variables) to null
        }
        Block(statements, scope.variables, value, last?.node?.start ?: 0) to type
    }

    /** ブロックの最後の式。[operand] と違い、型は [Type.UNIT] でもよい */
    private fun blockValue(syntax: ExpressionSyntax, expectation: Expectation): Expression? = when (syntax) {
        is ParenthesizedExpression -> blockValue(syntax.expression!!, expectation)
        is IfExpression -> conditional(syntax, expectation)
        is WhenExpression -> whenExpression(syntax, expectation)
        is CallExpression -> call(syntax)?.let {
            // 値のない呼び出しは、valueBlock と result が調べる
            if (expectation is Expectation.Of && it.type != Type.UNIT) assignable(syntax, it, expectation.type) else it
        }
        else ->
            if (expectation == Expectation.Unknown) (operand(syntax, expectation) as? Operand.Typed)?.expression
            else expression(syntax, (expectation as? Expectation.Of)?.type)
    }

    // ---- when(5.12) ----

    /** @param expectation [conditional] と同じ */
    private fun whenExpression(syntax: WhenExpression, expectation: Expectation?): Expression.If? {
        val outer = scope
        val variables = mutableListOf<LocalVariable>()
        val subject = if (syntax.hasSubject) whenSubject(syntax, variables) else null
        val entries = syntax.entries
        val hasElse = entries.any { it.isElse }
        val covered = entries.filter { it.guard == null }.flatMap { it.conditions }.mapNotNull(::booleanLiteral).toSet()
        val isExhaustive = hasElse || subject?.type == Type.BOOLEAN && covered.size == 2 // 5.12.2。今ある型では、これだけ
        val branchExpectation = if (expectation != null && !isExhaustive) Expectation.Unknown else expectation

        val branches = mutableListOf<Expression.If.Branch>()
        val types = mutableListOf<Type?>()
        var otherwise: Block? = null
        var hasInvalidCondition = false
        var end = Flow.unreachable()
        val uncovered = hashSetOf(true, false)
        for (entry in entries) {
            val condition = if (entry.isElse) null else entryCondition(entry, syntax.hasSubject, subject, uncovered)
            val next = flow
            flow = condition?.matched ?: flow
            val (body, type) = entryBody(entry, branchExpectation)
            types += type
            end = end.merge(flow)
            flow = next
            when {
                condition == null -> otherwise = body
                condition.expression == null -> hasInvalidCondition = true
                else -> branches += Expression.If.Branch(initializer = null, condition.expression, entry.node.start, body)
            }
        }
        val isSubjectInvalid = syntax.hasSubject && subject == null
        val mustBeExhaustive = expectation != null || subject?.type == Type.BOOLEAN
        flow = if (isExhaustive) end else end.merge(flow)
        // 枝が足りないか、対象の誤りのために足りないかどうかが分からなければ、後の地点への届き方も分からない
        if (!isExhaustive && (mustBeExhaustive || isSubjectInvalid)) isFlowUnknown = true
        scope = outer

        if (isSubjectInvalid || hasInvalidCondition) return null
        if (mustBeExhaustive && !isExhaustive) {
            val message = if (subject?.type == Type.BOOLEAN) {
                "This 'when' does not cover ${listOf(true, false).filter { it !in covered }.joinToString(" and ") { "'$it'" }}; add the missing entries, or an 'else' entry"
            } else {
                "A 'when' whose value is used needs an 'else' entry"
            }
            report(syntax.node, message)
            return null
        }
        if (null in types) return null
        val type = typeOfBranches(syntax, "A 'when' with entries", types.filterNotNull(), expectation) ?: return null
        val initializer = subject?.let { Statement.Assign(it, it.fixedValue!!, syntax.node.start) }
        // 条件のある枝がなくても、対象は評価する
        if (branches.isEmpty()) {
            val body = otherwise ?: Block(emptyList(), emptyList())
            return Expression.If(listOf(Expression.If.Branch(initializer, Expression.Bool(true), syntax.node.start, body)), otherwise = null, variables, type)
        }
        val first = branches[0]
        branches[0] = Expression.If.Branch(initializer, first.condition, first.conditionStart, first.body)
        return Expression.If(branches, otherwise, variables, type)
    }

    /** 対象を入れる変数。[scope] を、枝の外側の有効範囲に変える。誤りがあれば null */
    private fun whenSubject(syntax: WhenExpression, variables: MutableList<LocalVariable>): LocalVariable? {
        val subject = syntax.subject!!
        val typeSyntax = syntax.subjectType
        val declaredType = typeSyntax?.let(::type)
        // 型が分からなければ調べないのは、変数の宣言と同じ
        val value = if (typeSyntax != null && declaredType == null) null else expression(subject, declaredType)
        if (value?.type == Type.NOTHING) unsupported(subject.node, "A 'when' with a subject of the type Nothing is")
        val name = syntax.subjectName
        val type = (declaredType ?: value?.type).takeUnless { value?.type == Type.NOTHING }
        val variable = type?.let { LocalVariable(name?.value as String? ?: "subject", it, fixedValue = value, isHidden = name == null) }
        scope = Scope(scope, variables)
        if (name != null) declare(name, isVar = false, variable, isAssigned = true, fixedAs = "the variable of a 'when'")
        else if (variable != null) variables += variable
        return variable.takeIf { value != null }
    }

    /**
     * 枝の条件とガード
     *
     * @property expression 誤りがあれば null
     * @property matched 枝の本体の始まり。合わなかったときの続きは [flow] にある
     */
    private class EntryCondition(val expression: Expression?, val matched: Flow)

    /** @param uncovered これまでの枝で網羅していない `Boolean` の値。この枝の分を除く */
    private fun entryCondition(entry: WhenEntry, hasSubject: Boolean, subject: LocalVariable?, uncovered: MutableSet<Boolean>): EntryCondition {
        val guard = entry.guard
        var matched = Flow.unreachable()
        val conditions = entry.conditions.map { condition ->
            val checked = if (hasSubject) subjectCondition(condition, subject) else plainCondition(condition)
            matched = matched.merge(flow.copy())
            val literal = booleanLiteral(condition)
            val isLast = guard == null && subject?.type == Type.BOOLEAN && literal != null && uncovered.remove(literal) && uncovered.isEmpty()
            // ほかの値は前の条件に合っているので、必ず合う。どれにも合わない経路のコードを出力しないように、true に変える
            if (isLast) Expression.Bool(true) else checked
        }
        var result = if (null in conditions) null else conditions.filterNotNull().reduce { a, b -> Expression.Logical(isAnd = false, a, b) }
        if (guard != null) {
            val unmatched = flow
            flow = matched
            val checked = expression(guard, Type.BOOLEAN)
            matched = flow.copy()
            flow = unmatched.merge(flow)
            result = if (result == null || checked == null) null else Expression.Logical(isAnd = true, result, checked)
        }
        return EntryCondition(result, matched)
    }

    /** 対象のある `when` の条件 1 つ(5.12.1 の表) */
    private fun subjectCondition(condition: WhenCondition, subject: LocalVariable?): Expression? {
        val operator = condition.operator
        val syntax = condition.expression
        if (syntax == null) {
            unsupported(condition.node, "This condition is")
            return null
        }
        if (operator != null) {
            val range = rangeAfterIn(syntax)
            return if (subject == null || range == null) null else membership(condition.node, operator, Expression.Read(subject), range)
        }
        if (subject == null) {
            checkWithoutType(syntax)
            return null
        }
        val value = expression(syntax) ?: return null
        if (value.type == subject.type) return Expression.Compare(ComparisonOperator.EQUAL, Expression.Read(subject), value, condition.node.start)
        if (value.type == Type.NOTHING) {
            unsupported(syntax.node, "A condition of the type Nothing is")
        } else {
            val hint = if (value.type == Type.BOOLEAN) "; to use conditions of the type Boolean, omit the subject" else ""
            report(syntax.node, "The subject of this 'when' is of the type ${subject.type}, and is never equal to a value of the type ${value.type}$hint")
        }
        return null
    }

    /** 対象のない `when` の条件 1 つ */
    private fun plainCondition(condition: WhenCondition): Expression? {
        val operator = condition.operator ?: return expression(condition.expression!!, Type.BOOLEAN)
        report(condition.node, "A condition that begins with '${operator.kind.text}' needs a 'when' with a subject")
        val syntax = condition.expression ?: return null
        val range = rangeSyntax(syntax)
        if (range != null) bounds(range) else checkWithoutType(syntax)
        return null
    }

    /** 条件がリテラルの `true` か `false` なら、その値 */
    private fun booleanLiteral(condition: WhenCondition): Boolean? {
        val literal = condition.expression?.takeIf { condition.operator == null }?.let(::withoutParentheses) as? LiteralExpression
        return when (literal?.literal?.kind) {
            TRUE -> true
            FALSE -> false
            else -> null
        }
    }

    /** 枝の本体と、値の型。文 1 つの本体は、その文だけのブロックと同じに扱う */
    private fun entryBody(entry: WhenEntry, expectation: Expectation?): Pair<Block, Type?> {
        val block = entry.body
        val statements = block?.statements ?: listOf(entry.statement!!)
        return if (expectation == null) block(statements) to Type.UNIT else valueBlock(statements, block?.node ?: entry.statement!!.node, expectation)
    }

    // ---- 式の文(6.3.1) ----

    private fun expressionStatement(expression: ExpressionSyntax, previous: StatementSyntax?): Statement? {
        if (hasNoEffect(expression)) {
            if (expression is NameExpression && expression.name.start == splitCallee?.start) return null
            report(expression.node, noEffectMessage(expression, previous))
            return null
        }
        return when (expression) {
            is ParenthesizedExpression -> expressionStatement(expression.expression!!, previous = null)
            is CallExpression -> call(expression)?.let { Statement.Evaluate(it, expression.node.start) }
            is IfExpression -> conditional(expression, expectation = null)?.let { Statement.Evaluate(it, expression.node.start) }
            is WhenExpression -> whenExpression(expression, expectation = null)?.let { Statement.Evaluate(it, expression.node.start) }
            is BreakExpression, is ContinueExpression, is ReturnExpression -> (operand(expression) as? Operand.Typed)?.let { Statement.Evaluate(it.expression, expression.node.start) }
            is PrefixExpression -> increment(expression.node, expression.operand!!, expression.operator, isPrefix = true)?.let { update(it, expression) }
            is PostfixExpression ->
                if (expression.operator.kind == QUESTION) unsupportedExpression(expression)
                else increment(expression.node, expression.operand!!, expression.operator, isPrefix = false)?.let { update(it, expression) }
            else -> unsupportedExpression(expression)
        }
    }

    /** 値を使わない `x++` は `x = x + 1` と同じ */
    private fun update(increment: Expression, expression: ExpressionSyntax): Statement = when (increment) {
        is Expression.Increment -> {
            val variable = increment.variable
            val value = Expression.Arithmetic(increment.operator, Expression.Read(variable), Expression.Int64(1), increment.operatorStart)
            Statement.Assign(variable, value, expression.node.start)
        }
        is Expression.IncrementElement ->
            Statement.UpdateElement(increment.element, increment.operator, Expression.Int64(1), increment.operatorStart, expression.node.start)
        else -> throw IllegalArgumentException("++ でも -- でもない")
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
        if (isSplitReturn(previous, expression)) return "The value of this expression is not used; to return it, put it on the same line as 'return'"
        if (previous != null && expression is ParenthesizedExpression) {
            splitCallee(previous, expression)?.let { return "The value of this expression is not used; to call '${it.value}', put '(' on the same line as its name" }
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

    private tailrec fun lastToken(node: SyntaxNode): Token = when (val last = node.children.last()) {
        is Token -> last
        is SyntaxNode -> lastToken(last)
    }

    // ---- 呼び出し(5.5) ----

    private fun call(call: CallExpression): Expression? {
        val name = (call.callee as? NameExpression)?.name?.value as String?
        if (name == null) {
            unsupported(call.node, "This call is")
            return null
        }
        val local = scope.find(name)
        // 型の分からない変数は、関数型かもしれない
        if (scope.isUnknown(name) || functions.isUnknown(name) || local != null && local.variable == null) { // 報告済み
            isFlowUnknown = true
            return null
        }
        if (name == "Array" && call.typeArguments.isNotEmpty()) return newArray(call) // 同じ名前の関数には、型引数がないので当てはまらない
        val candidates = functions.named(name)
        if (name == "Array" && candidates.isEmpty()) {
            unsupported(call.node, "Creating an array without a type argument is")
            return null
        }
        val isPrintln = name == "println"
        if (candidates.isEmpty() && !isPrintln) { // 標準ライブラリの関数かもしれない
            report(call.node, "The function '$name' cannot be found; functions of the standard library other than 'println' are not yet supported")
            isFlowUnknown = true
            return null
        }

        val arguments = call.arguments.map { it!! }
        val matches = candidates.map { it to match(call, name, it.function.parameters, arguments) }
        val single = matches.singleOrNull()
        if (single != null && !isPrintln) { // 引数の型が決まっているので、引数の中の誤りを詳しく報告できる
            val (candidate, match) = single
            if (match is Match.Failure) {
                report(match.at, match.message)
                arguments.forEach { checkWithoutType(it.expression!!) }
                return null
            }
            val indices = (match as Match.Success).indices
            val values = arguments.zip(indices) { argument, index -> expression(argument.expression!!, candidate.function.parameters[index].type) }
            return callOf(call, candidate, values, indices)
        }

        val matching = matches.mapNotNull { (candidate, match) -> (match as? Match.Success)?.let { candidate to it.indices } }
        // 標準の println は、値を 1 つだけ受け取る
        val fitsPrintln = isPrintln && arguments.size == 1 && arguments[0].name == null && !hasUnusualArguments(call, arguments)
        if (matching.isEmpty() && !fitsPrintln) {
            if (isPrintln) {
                unsupported(call.node, "Calling 'println' with anything other than one argument is")
            } else {
                report(call.node, "None of the functions '$name' accepts these arguments")
                arguments.forEach { checkWithoutType(it.expression!!) }
            }
            return null
        }
        val values = arguments.map { typed(it.expression!!, operand(it.expression!!), canBeBigInt = isPrintln) }
        if (null in values) return null
        val types = values.map { it!!.type }
        // 型の間に変換も部分型もないので、当てはまる候補が 2 つ以上あれば、どちらも優先されない(5.5.4)
        val applicable = matching.filter { (candidate, indices) ->
            types.withIndex().all { (i, type) -> type == Type.NOTHING || type == candidate.function.parameters[indices[i]].type }
        }
        return when {
            applicable.size == 1 -> callOf(call, applicable[0].first, values, applicable[0].second)
            applicable.size > 1 -> {
                report(call.node, "This call is ambiguous: more than one function '$name' accepts these arguments")
                null
            }
            fitsPrintln && types[0] == Type.NOTHING -> {
                unsupported(call.node, "Calling 'println' with an argument of the type Nothing is")
                null
            }
            fitsPrintln -> Expression.Println(values[0]!!, call.node.start)
            isPrintln -> {
                unsupported(call.node, "Calling 'println' with anything other than one argument is")
                null
            }
            else -> {
                report(call.node, "None of the functions '$name' accepts arguments of the types ${types.joinToString()}")
                null
            }
        }
    }

    /** 3.4.4 */
    private fun newArray(call: CallExpression): Expression? {
        val typeArgument = call.typeArguments.singleOrNull()
        if (typeArgument == null) {
            report(call.node, "'Array' has one type parameter")
            call.arguments.forEach { checkWithoutType(it!!.expression!!) }
            return null
        }
        if (typeArgument.isStar || typeArgument.variance != null) {
            report(typeArgument.node, "The element type of a new array cannot be a projection")
            call.arguments.forEach { checkWithoutType(it!!.expression!!) }
            return null
        }
        val element = elementType(typeArgument)
        if (element == null) {
            unsupported(typeArgument.node, "This element type is")
            return null
        }
        val argument = call.arguments.singleOrNull()
        if (call.arguments.isEmpty() && call.trailingLambda == null) {
            report(call.node, "This call has no argument for the size of the array")
            return null
        }
        if (argument == null || argument.name != null || argument.isSpread || call.trailingLambda != null) {
            unsupported(call.node, "Creating an array with anything other than its size is")
            return null
        }
        return expression(argument.expression!!, Type.INT)?.let { Expression.NewArray(Type.Array(element), it, call.node.start) }
    }

    /** @param values 誤りのあった引数は null */
    private fun callOf(call: CallExpression, called: Functions.Declared, values: List<Expression?>, indices: List<Int>): Expression? {
        val type = functions.returnType(called)
        if (type == null) { // 報告済み。Nothing かもしれない
            isFlowUnknown = true
            return null
        }
        return if (null in values) null else Expression.Call(called.function, values.filterNotNull(), indices, type, call.node.start)
    }

    private fun hasUnusualArguments(call: CallExpression, arguments: List<ValueArgument>) =
        call.trailingLambda != null || call.typeArguments.isNotEmpty() || arguments.any { it.isSpread }

    /** 書いた引数を、関数の引数に割り当てた結果 */
    private sealed interface Match {
        /** @property indices 書いた引数のそれぞれに対する、関数の引数の番号 */
        class Success(val indices: List<Int>) : Match
        class Failure(val at: SyntaxElement, val message: String) : Match
    }

    /** 5.5.1。型は調べない */
    private fun match(call: CallExpression, name: String, parameters: List<LocalVariable>, arguments: List<ValueArgument>): Match {
        if (call.typeArguments.isNotEmpty()) return Match.Failure(call.node, "The function '$name' has no type parameters")
        val indices = ArrayList<Int>()
        val given = BooleanArray(parameters.size)
        var isInOrder = true
        for ((i, argument) in arguments.withIndex()) {
            val argumentName = argument.name
            if (argument.isSpread) return Match.Failure(argument.node, "'*' can be used only for a 'vararg' parameter")
            val index = if (argumentName == null) i else parameters.indexOfFirst { it.name == argumentName.value }
            when {
                argumentName == null && !isInOrder ->
                    return Match.Failure(argument.node, "This argument needs a name, because an argument before it is not at the position of its parameter")
                argumentName == null && index >= parameters.size ->
                    return Match.Failure(argument.node, "Too many arguments: the function '$name' has ${parameters.size} parameter${if (parameters.size == 1) "" else "s"}")
                index < 0 -> return Match.Failure(argumentName!!, "The function '$name' has no parameter '${argumentName.value}'")
                given[index] -> return Match.Failure(argument.node, "The parameter '${parameters[index].name}' already has an argument")
            }
            given[index] = true
            indices += index
            if (index != i) isInOrder = false
        }
        call.trailingLambda?.let { return Match.Failure(it.node, "The function '$name' has no parameter for a lambda") }
        val missing = parameters.indices.filter { !given[it] }.map { "'${parameters[it].name}'" }
        if (missing.isNotEmpty()) return Match.Failure(call.node, "This call has no argument for ${missing.joinToString()}")
        return Match.Success(indices)
    }

    // ---- 式 ----

    /** 演算の途中の値。整数リテラル式は、全体の値が決まるまで型を決めない(4.2.1) */
    private sealed interface Operand {
        class IntegerLiteral(val value: BigInteger) : Operand
        class Typed(val expression: Expression) : Operand
    }

    /** 期待される型(5.1.3) */
    private sealed interface Expectation {
        data object None : Expectation
        class Of(val type: Type) : Expectation

        /** 誤りなどのために、期待される型が分からない */
        data object Unknown : Expectation
    }

    /** @param expected 期待される型。なければ null */
    private fun expression(syntax: ExpressionSyntax, expected: Type? = null): Expression? {
        val operand = operand(syntax, if (expected == null) Expectation.None else Expectation.Of(expected))
        val expression = typed(syntax, operand, canBeBigInt = expected == null) ?: return null
        return if (expected == null) expression else assignable(syntax, expression, expected)
    }

    private fun assignable(syntax: ExpressionSyntax, expression: Expression, expected: Type): Expression? {
        if (expression.type == expected || expression.type == Type.NOTHING) return expression
        report(syntax.node, "The type of this expression is ${expression.type}, but $expected is expected")
        return null
    }

    /** 期待される型が分からない式の中の誤りを探す。式全体が整数リテラル式なら、収まるかは分からないので調べない */
    private fun checkWithoutType(syntax: ExpressionSyntax) {
        operand(syntax, Expectation.Unknown)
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

    private fun operand(syntax: ExpressionSyntax, expectation: Expectation = Expectation.None): Operand? = when (syntax) {
        is ParenthesizedExpression -> operand(syntax.expression!!, expectation)
        is LiteralExpression ->
            when (syntax.literal.kind) {
                INT_LITERAL -> Operand.IntegerLiteral(syntax.literal.value as BigInteger)
                TRUE, FALSE -> Operand.Typed(Expression.Bool(syntax.literal.kind == TRUE))
                else -> unsupportedExpression(syntax)
            }
        is StringLiteral -> string(syntax)?.let { Operand.Typed(it) }
        is NameExpression -> read(syntax)
        is PrefixExpression -> prefix(syntax)
        is PostfixExpression -> when (syntax.operator.kind) {
            PLUS_PLUS, MINUS_MINUS -> increment(syntax.node, syntax.operand!!, syntax.operator, isPrefix = false)?.let { Operand.Typed(it) }
            else -> unsupportedExpression(syntax)
        }
        is BinaryExpression -> binary(syntax)
        is IndexExpression, is MemberExpression -> access(syntax)
        is IfExpression -> conditional(syntax, expectation)?.let { value(syntax, it, expectation) }
        is WhenExpression -> whenExpression(syntax, expectation)?.let { value(syntax, it, expectation) }
        is CallExpression -> call(syntax)?.let { value(syntax, it, expectation) }
        is ReturnExpression -> returnExpression(syntax)?.let { Operand.Typed(it) }
        is BreakExpression -> jump(syntax, syntax.label, isBreak = true)?.let { Operand.Typed(it) }
        is ContinueExpression -> jump(syntax, syntax.label, isBreak = false)?.let { Operand.Typed(it) }
        else -> unsupportedExpression(syntax)
    }

    private fun string(syntax: StringLiteral): Expression? {
        val syntaxParts = syntax.parts
        if (syntaxParts.all { it is StringLiteral.Text }) return Expression.Text(syntaxParts.joinToString("") { (it as StringLiteral.Text).value!! })
        val parts = syntaxParts.map { // 5.3。誤りがあっても、残りの式を調べる
            when (it) {
                is StringLiteral.Text -> Expression.Text(it.value!!)
                is StringLiteral.Template -> expression(it.expression!!)
            }
        }
        return if (null in parts) null else Expression.Template(parts.filterNotNull(), syntax.node.start)
    }

    /** 値として使う [expression]。`Unit` の値には、まだ対応していない */
    private fun value(syntax: ExpressionSyntax, expression: Expression, expectation: Expectation): Operand? {
        if (expression.type != Type.UNIT) return Operand.Typed(expression)
        when (expectation) {
            is Expectation.Of -> assignable(syntax, expression, expectation.type)
            Expectation.None -> unsupported(syntax.node, "Using a value of the type Unit is")
            Expectation.Unknown -> {}
        }
        return null
    }

    private fun read(syntax: NameExpression): Operand? {
        if (syntax.name.value == "Unit" && scope.find("Unit") == null) return unsupportedExpression(syntax)
        val local = lookUp(syntax) ?: return null
        if (!canRead(syntax, local)) return null
        return local.variable?.let { Operand.Typed(Expression.Read(it)) }
    }

    /** `a[i].size[j]` のような入れ子は、いくらでも深くなるので、再帰せずに内側から順に調べる */
    private fun access(syntax: ExpressionSyntax): Operand? {
        val chain = generateSequence(syntax) { receiverOf(it)?.takeIf { inner -> receiverOf(inner) != null } }.toList()
        val innermost = receiverOf(chain.last())!!
        chain.firstOrNull { it is MemberExpression && !isSizeOfValue(it) }?.let { return unsupportedExpression(it) }
        var value = operand(innermost)?.let { typed(innermost, it) }
        for (expression in chain.asReversed()) {
            value = if (expression is IndexExpression) element(expression, value) else value?.let { size(expression, it) }
        }
        return value?.let { Operand.Typed(it) }
    }

    private fun receiverOf(syntax: ExpressionSyntax): ExpressionSyntax? = when (syntax) {
        is IndexExpression -> syntax.receiver
        is MemberExpression -> syntax.receiver
        else -> null
    }

    /** `a.size` の形で、`a` が、対応していないクラスやパッケージの名前ではないか */
    private fun isSizeOfValue(syntax: MemberExpression): Boolean {
        val receiver = syntax.receiver
        return syntax.name?.value == "size" && !syntax.isSafe && receiver !is MemberExpression && (receiver !is NameExpression || scope.find(receiver.name.value as String) != null)
    }

    private fun size(syntax: ExpressionSyntax, receiver: Expression): Expression? =
        if (receiver.type is Type.Array) Expression.Size(receiver) else unsupportedExpression(syntax)

    /**
     * @param receiver 誤りがあれば null。そのときも、添字の中の誤りを探す
     * @param operators 配列でなければ使う演算子の関数の名前(5.4.5、6.4.1)
     */
    private fun element(syntax: IndexExpression, receiver: Expression?, operators: List<String> = listOf("get")): Expression.Element? {
        val indices = syntax.indices.map { it!! }
        if (receiver?.type is Type.Array && indices.size == 1) { // 5.4.5
            return expression(indices[0], Type.INT)?.let { Expression.Element(receiver, it, syntax.node.token(LEFT_BRACKET)!!.start) }
        }
        indices.forEach(::checkWithoutType)
        when {
            receiver == null || receiver.type !is Type.Array && operators.any(::isUnknownFunction) -> {}
            receiver.type is Type.Array -> report(syntax.node, "An array takes exactly one index")
            receiver.type == Type.STRING || receiver.type == Type.NOTHING -> unsupported(syntax.node, "Indexing a value of the type ${receiver.type} is")
            else -> report(syntax.node, "A value of the type ${receiver.type} has no elements to index")
        }
        return null
    }

    /** [name] という、対応していない関数があるかもしれないか */
    private fun isUnknownFunction(name: String) = scope.isUnknown(name) || functions.isUnknown(name)

    /** `- - - a` や `! ! a` の入れ子は、いくらでも深くなるので、再帰せずに内側から順に計算する */
    private fun prefix(syntax: PrefixExpression): Operand? {
        when (syntax.operator.kind) {
            PLUS_PLUS, MINUS_MINUS -> return increment(syntax.node, syntax.operand!!, syntax.operator, isPrefix = true)?.let { Operand.Typed(it) }
            PLUS, MINUS, NOT -> {}
            else -> return unsupportedExpression(syntax)
        }
        val chain = generateSequence(syntax) { (it.operand as? PrefixExpression)?.takeIf { inner -> inner.operator.kind == PLUS || inner.operator.kind == MINUS || inner.operator.kind == NOT } }.toList()
        var operand = operand(chain.last().operand!!)
        for (expression in chain.asReversed()) operand = sign(expression, operand ?: return null)
        return operand
    }

    private fun sign(syntax: PrefixExpression, operand: Operand): Operand? {
        val operator = syntax.operator
        if (operator.kind == NOT) { // 5.7.5
            val value = typed(syntax.operand!!, operand) ?: return null
            if (value.type == Type.BOOLEAN) return Operand.Typed(Expression.Not(value))
            cannotApply(syntax.node, operator, value.type)
            return null
        }
        return when (operand) {
            is Operand.IntegerLiteral -> if (operator.kind == MINUS) Operand.IntegerLiteral(operand.value.negate()) else operand
            is Operand.Typed -> when {
                operand.expression.type != Type.INT -> {
                    cannotApply(syntax.node, operator, operand.expression.type)
                    null
                }
                operator.kind == MINUS -> Operand.Typed(Expression.Negate(operand.expression, operator.start))
                else -> operand
            }
        }
    }

    /** `a + b + c` の左への入れ子は、いくらでも深くなるので、再帰せずに内側から順に計算する */
    private fun binary(syntax: BinaryExpression): Operand? {
        if (!isSupported(syntax.operator!!.kind)) return unsupportedExpression(syntax)
        val chain = generateSequence(syntax) { (it.left as? BinaryExpression)?.takeIf { left -> isSupported(left.operator!!.kind) } }.toList()
        val innermost = chain.last()
        var left = operand(innermost.left!!, if (isLogical(innermost.operator!!.kind)) Expectation.Of(Type.BOOLEAN) else Expectation.None)
        for (expression in chain.asReversed()) left = binary(expression, left)
        return left
    }

    /** @param left 検査済みの左の値 */
    private fun binary(syntax: BinaryExpression, left: Operand?): Operand? {
        val operatorToken = syntax.operator!!
        if (isLogical(operatorToken.kind)) return logical(syntax, left)?.let { Operand.Typed(it) }
        if (isMembership(operatorToken.kind)) {
            val range = rangeAfterIn(syntax.right!!)
            // 右に誤りがあれば、左の整数リテラルが収まるかは調べない。ほかの二項演算と同じ
            val value = if (range == null) null else typed(syntax.left!!, left)
            return if (range == null || value == null) null else membership(syntax.node, operatorToken, value, range)?.let { Operand.Typed(it) }
        }
        val operator = arithmeticOperator(operatorToken.kind)
        val right = operand(syntax.right!!)
        if (operator != null && left is Operand.IntegerLiteral && right is Operand.IntegerLiteral) {
            return literalArithmetic(syntax, operator, left.value, right.value)
        }
        // 右の型が分からなければ、左の整数リテラルが収まるかも分からない
        val typedLeft = if (right == null) null else typed(syntax.left!!, left)?.let { Operand.Typed(it) }
        val result = if (operator != null) arithmetic(syntax.node, operator, operatorToken, typedLeft, right, syntax.right!!) else comparison(syntax, typedLeft, right)
        return result?.let { Operand.Typed(it) }
    }

    /** 5.7.5。右は、評価しない経路もある */
    private fun logical(syntax: BinaryExpression, left: Operand?): Expression? {
        val a = typed(syntax.left!!, left)?.let { assignable(syntax.left!!, it, Type.BOOLEAN) }
        val withoutRight = flow.copy()
        val b = expression(syntax.right!!, Type.BOOLEAN)
        flow = withoutRight.merge(flow)
        return if (a == null || b == null) null else Expression.Logical(syntax.operator!!.kind == AND_AND, a, b)
    }

    /** `in` の直後に書いた範囲。[from] と [to] の型は [Type.INT] */
    private class Range(val from: Expression, val to: Expression, val isInclusive: Boolean)

    /** `in` か `!in` の右側。範囲を直接書いた形だけに対応している */
    private fun rangeAfterIn(syntax: ExpressionSyntax): Range? {
        val range = rangeSyntax(syntax)
        if (range == null) {
            unsupported(syntax.node, "An 'in' with anything other than a range written directly after it is")
            return null
        }
        return bounds(range)?.let { (from, to) -> Range(from, to, isInclusive = range.operator!!.kind == RANGE) }
    }

    private fun rangeSyntax(syntax: ExpressionSyntax): BinaryExpression? =
        (withoutParentheses(syntax) as? BinaryExpression)?.takeIf { it.operator!!.kind == RANGE || it.operator!!.kind == RANGE_UNTIL }

    /** `value in range` か `value !in range` */
    private fun membership(at: SyntaxNode, operator: Token, value: Expression, range: Range): Expression? {
        if (value.type != Type.INT) {
            when {
                value.type == Type.NOTHING -> cannotApply(at, operator, value.type)
                isUnknownFunction("contains") -> {}
                else -> report(at, "A value of the type ${value.type} cannot be in a range of Int values")
            }
            return null
        }
        val test = Expression.InRange(value, range.from, range.to, range.isInclusive, operator.start)
        return if (operator.kind == NOT_IN) Expression.Not(test) else test
    }

    /** 4.6 と 5.8.1。引数の意味は [arithmetic] と同じ */
    private fun comparison(syntax: BinaryExpression, left: Operand.Typed?, right: Operand?): Expression? {
        if (left == null || right == null) return null
        val a = left.expression
        val b = typed(syntax.right!!, right) ?: return null
        val operatorToken = syntax.operator!!
        val operator = comparisonOperator(operatorToken.kind)!!
        if (a.type != b.type || a.type == Type.NOTHING) {
            cannotApply(syntax.node, operatorToken, a.type, b.type)
            return null
        }
        if (!operator.isEquality && a.type != Type.INT) { // Comparable の compareTo(5.7.1)
            unsupported(syntax.node, "Comparing values of the type ${a.type} with '${operatorToken.kind.text}' is")
            return null
        }
        return Expression.Compare(operator, a, b, operatorToken.start)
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
    ): Expression.Operation? {
        if (left == null || right == null) return null
        val a = left.expression
        val b = typed(rightSyntax, right) ?: return null
        if (a.type == Type.STRING && operator == ArithmeticOperator.PLUS) return Expression.Concatenation(a, b, operatorToken.start) // 5.7.2
        if (a.type != Type.INT || b.type != Type.INT) {
            cannotApply(at, operatorToken, a.type, b.type)
            return null
        }
        return Expression.Arithmetic(operator, a, b, operatorToken.start)
    }

    private fun increment(at: SyntaxNode, operand: ExpressionSyntax, operatorToken: Token, isPrefix: Boolean): Expression? {
        val operator = if (operatorToken.kind == PLUS_PLUS) ArithmeticOperator.PLUS else ArithmeticOperator.MINUS
        (withoutParentheses(operand) as? IndexExpression)?.let { target ->
            val element = elementTarget(target, isRead = true) ?: return null
            if (element.type == Type.INT) return Expression.IncrementElement(element, operator, isPrefix, operatorToken.start)
            cannotApply(at, operatorToken, element.type)
            return null
        }
        val local = target(operand) ?: return null
        if (!canUpdate(operand, local)) return null
        val variable = local.variable ?: return null
        if (variable.type != Type.INT) {
            cannotApply(at, operatorToken, variable.type)
            return null
        }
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

    /** 対応していない演算子なら null */
    private fun comparisonOperator(kind: TokenKind): ComparisonOperator? = when (kind) {
        EQUAL -> ComparisonOperator.EQUAL
        NOT_EQUAL -> ComparisonOperator.NOT_EQUAL
        LESS -> ComparisonOperator.LESS
        LESS_EQUAL -> ComparisonOperator.LESS_EQUAL
        GREATER -> ComparisonOperator.GREATER
        GREATER_EQUAL -> ComparisonOperator.GREATER_EQUAL
        else -> null
    }

    private fun isLogical(kind: TokenKind) = kind == AND_AND || kind == OR_OR

    private fun isMembership(kind: TokenKind) = kind == IN || kind == NOT_IN

    private fun isSupported(kind: TokenKind) = isLogical(kind) || isMembership(kind) || arithmeticOperator(kind) != null || comparisonOperator(kind) != null

    // ---- 型 ----

    /** 対応していない型なら、報告して null を返す */
    private fun type(type: TypeSyntax): Type? {
        val result = builtInType(type)
        if (result != null && result != Type.UNIT) return result
        unsupported(type.node, "This type is")
        return null
    }

    // ---- 報告 ----

    private fun cannotApply(at: SyntaxElement, operator: Token, vararg types: Type) {
        if (Type.NOTHING in types) unsupported(at, "Applying an operator to a value of the type Nothing is") // 仕様書に規則がない
        else report(at, "The operator '${operator.kind.text}' cannot be applied to ${types.joinToString(" and ")}")
    }

    private fun report(at: SyntaxElement, message: String) {
        diagnostics += Diagnostic(at.start, at.end, message)
    }

    private fun unsupported(at: SyntaxElement, what: String) {
        diagnostics += unsupportedDiagnostic(at, what)
        isFlowUnknown = true
    }

    private fun unsupportedExpression(expression: ExpressionSyntax): Nothing? {
        unsupported(expression.node, "This expression is")
        return null
    }
}
