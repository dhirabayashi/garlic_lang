package garlic.compiler.syntax

import garlic.compiler.syntax.NodeKind.*
import garlic.compiler.syntax.TokenKind.*

/**
 * 構文解析(仕様書第 2 章)。誤りがあっても止まらず、ソースを完全に復元できる木を作る。
 *
 * ここには、式・文・ファイル全体がある。型は [TypeParser]、宣言は [DeclarationParser] が読む。
 */
internal class Parser private constructor(lexed: LexedSource) : DeclarationParser(lexed) {

    private fun fragment(parse: () -> Unit): SyntaxTree {
        parse()
        while (at(SEMICOLON)) bump()
        if (!at(END_OF_FILE)) {
            if (invalidBeforeCurrent() == null) reportCurrent("Unexpected ${describeCurrent().removePrefix("a ")}")
            skipRest()
        }
        return finish(FRAGMENT)
    }

    // ---- 式(2.6.4) ----

    override fun canBeginExpression(): Boolean = canBeginExpression(current.kind) && !isAfterUnclosedBracket() && when (current.kind) {
        LABEL -> atLambda()
        FUN -> !(isAtLineStart() && lookahead.isNamedFunction()) // ( の閉じ忘れの後の、次の宣言
        AT -> !isAtLineStart()
        IDENTIFIER -> !(isAtLineStart() && atModifiersOfDeclaration())
        else -> true
    }

    /** [kind] の字句から式が始まるか。条件式の最上位では、`{` は本体の始まりになる(2.7.1) */
    private fun canBeginExpression(kind: TokenKind): Boolean =
        kind in EXPRESSION_START && !(isInCondition && (kind == LEFT_BRACE || kind == LABEL))

    /** 式を読む。式の後の代入は文にしか書けないので、ここで誤りにする(2.6.2) */
    override fun expression() = nested {
        if (isAtLineStart() && (at(FUN) || at(AT) || at(IDENTIFIER) || at(OBJECT)) && !canBeginExpression()) {
            expected("an expression") // val x = の次の行の宣言
            missing()
            return@nested
        }
        val start = mark()
        expressionWithoutAssignment()
        if (current.kind !in ASSIGNMENT_OPERATORS || atFatArrow()) return@nested
        reportCurrent("An assignment is a statement and cannot be used as an expression")
        while (current.kind in ASSIGNMENT_OPERATORS) {
            bump()
            binary(LOWEST)
        }
        wrap(start, ERROR)
    }

    private fun expressionWithoutAssignment() {
        val start = mark()
        binary(LOWEST)
        var count = 0
        while (mode != Mode.UNBRACED_BODY && at(ELSE) && peek(1) != ARROW) { // else -> は when の枝
            // if (c) -1 else 1 の else は、条件の else 句ではなく、波括弧を忘れた if のもの
            if (isInCondition && (peek(1) != LEFT_BRACE || peek((closing(1) ?: break) + 1) != LEFT_BRACE)) break
            when {
                count > 0 -> reportCurrent("An expression can have only one 'else' clause")
                isInCondition -> reportCurrent("An 'else' clause in a condition must be enclosed in parentheses")
                lastNode!!.end == blockExpressionEnd ->
                    reportCurrent("To add an 'else' clause to an 'if' or 'when' expression, enclose the expression in parentheses")
            }
            bump()
            body("'else' after an expression must be followed by a block")
            wrap(start, ELSE_EXPRESSION)
            count++
        }
    }

    /** 最後に読んだ `if` か `when` の式の終わり。かっこで囲まずに `else` 句を付けた誤りを見分ける(2.7.4) */
    private var blockExpressionEnd = -1

    /** 優先順位が [min] 以上の演算子だけを読む。数が大きいほど強く結び付く */
    private fun binary(min: Int): Unit = nested {
        val mark = mark()
        prefix()
        val start = skipBlank(mark)
        var max = Int.MAX_VALUE
        while (true) {
            val operator = operator() ?: break
            if (operator.precedence < min) break
            // is の右辺は型なので、右辺を読んでも、より強い演算子が残ることがある。x is A + 1 は文法にない
            if (operator.precedence > max && operator.isValid) {
                reportCurrent("Enclose the type check in parentheses to use it as an operand of ${describeCurrent()}")
            }
            max = operator.precedence
            operator.parse(start)
        }
    }

    /** @property isValid Garlic にある演算子か。なければ、それだけでエラーになる */
    private class Operator(val precedence: Int, val isValid: Boolean = true, val parse: (start: Int) -> Unit)

    private fun operator(): Operator? {
        val kind = current.kind
        if (invalidBeforeCurrent() in INVALID_OPERATORS && canBeginExpression()) {
            // a & b のような誤った演算子は字句解析が報告している。infix 関数の代わりとして読み、エラーを重ねない
            return Operator(INFIX, isValid = false) { start ->
                binary(INFIX + 1)
                wrap(start, BINARY_EXPRESSION)
            }
        }
        if ((kind == LESS || kind == GREATER) && peek(1) == kind) return Operator(INFIX, isValid = false, ::shift)
        BINARY_PRECEDENCE[kind]?.let { precedence ->
            return Operator(precedence) { start ->
                val token = current
                bump()
                joinOperandOnNextLine(token)
                binary(precedence + 1)
                wrap(start, BINARY_EXPRESSION)
                val hasInvalidOperand = lastNode!!.nodes.any { it.kind == BINARY_EXPRESSION && it.tokens.isEmpty() }
                if (precedence == COMPARISON && BINARY_PRECEDENCE[current.kind] == COMPARISON && !hasInvalidOperand) {
                    reportCurrent("Comparisons cannot be chained; combine them with '&&'")
                }
            }
        }
        return when (kind) {
            IDENTIFIER -> if (!isInfixFunction()) null else Operator(INFIX) { start ->
                bump()
                binary(INFIX + 1)
                wrap(start, INFIX_CALL_EXPRESSION)
            }
            IS, NOT_IS -> typeOperator(NAMED_CHECK, IS_EXPRESSION)
            AS, SAFE_AS -> typeOperator(CAST, AS_EXPRESSION)
            else -> null
        }
    }

    /** 今の名前が infix 関数か。違えば、`,` やセミコロンや `{` を書き忘れて次に続いた名前とみなす */
    private fun isInfixFunction(): Boolean {
        if (isAfterUnclosedBracket() || isAtLineStart() && atModifiersOfDeclaration()) return false // ( の閉じ忘れの後の、次の宣言かループ
        val next = peek(1)
        if (next == LEFT_PAREN && peek(2) == RIGHT_PAREN) return false // f() は呼び出し
        if (next !in END_OF_STATEMENT && !canBeginExpression(next)) return false
        // if (c) f(x) と for x in xs f(x) は、後に本体の { がなければ、波括弧を忘れた本体とみなす
        if (!isInCondition || conditionStart < 0) return true
        val left = lastNode!!
        val isAfterParentheses = left.kind == PARENTHESIZED_EXPRESSION && left.start == conditionStart
        return !isAfterParentheses && next != LEFT_PAREN || hasBodyAhead()
    }

    /** 読んでいる条件式の始まり。後に本体が来ない `do`-`while` の条件では -1 */
    private var conditionStart = -1

    /** 条件の後に、かっこの外の `{` があるか。同じ条件の中では結果が変わらないので、覚えておく */
    private fun hasBodyAhead(): Boolean {
        if (bodySearchedFor != conditionStart) {
            hasBody = findBody()
            bodySearchedFor = conditionStart
        }
        return hasBody
    }

    private var bodySearchedFor = -1
    private var hasBody = false

    private fun findBody(): Boolean {
        var depth = 0
        var initializers = 0 // 入れ子の if val x = ...; の数。その ; では条件が終わらない
        var n = 1
        while (true) {
            when (peek(n)) {
                LEFT_BRACE -> if (depth == 0) return true else depth++
                LEFT_PAREN, LEFT_BRACKET, STRING_START, TEMPLATE_START -> depth++
                RIGHT_PAREN, RIGHT_BRACKET, RIGHT_BRACE, STRING_END, TEMPLATE_END -> if (--depth < 0) return false
                IF -> if (depth == 0 && (peek(n + 1) == VAL || peek(n + 1) == VAR)) initializers++
                SEMICOLON -> if (depth == 0 && initializers-- == 0) return false
                ELSE -> if (depth == 0) return false
                END_OF_FILE -> return false
                else -> {}
            }
            n++
        }
    }

    /** 行末の `>` と `*` の後には、セミコロンが挿入される(1.5.3)。報告したうえで、次の行を右辺として読めるようにする */
    private fun joinOperandOnNextLine(operator: Token) {
        if (!at(SEMICOLON) || current.start != current.end || !canBeginExpression(peek(1))) return
        report(
            operator.start, peekToken(1).end,
            "A line that ends with '${textOf(operator)}' ends the statement; to continue the expression, enclose it in parentheses",
        )
        bump()
    }

    private fun typeOperator(precedence: Int, node: NodeKind) = Operator(precedence) { start ->
        bump()
        if (mode == Mode.WHEN_CONDITION) {
            hasReadArrowInCondition = typeBeforeArrow(TypeContext.IN_EXPRESSION_BEFORE_ARROW)
        } else {
            type(TypeContext.IN_EXPRESSION)
        }
        wrap(start, node)
        if (at(QUESTION) && isConditionalOperator()) conditionalOperator(start) // type が読まずに残した ?
    }

    /** `a << b` のように並んだ `<` か `>`。案内を出し、infix 関数の代わりとして読む(1.7.1) */
    private fun shift(start: Int) {
        val kind = current.kind
        val operatorStart = current.start
        val operator = mark()
        var count = 0
        var end = operatorStart
        while (at(kind) && count < 3) {
            end = current.end
            bump()
            count++
        }
        wrap(operator, ERROR)
        val spelling = kind.text!!.repeat(count)
        val name = if (kind == LESS) "shl" else if (count == 2) "shr" else "ushr"
        report(operatorStart, end, "'$spelling' is not an operator in Garlic; use '$name'")
        binary(INFIX + 1)
        wrap(start, BINARY_EXPRESSION)
    }

    private fun prefix() {
        val marks = ArrayList<Int>()
        val operators = ArrayList<Token>()
        while (current.kind in PREFIX_OPERATORS) {
            if (at(NOT_NULL)) reportCurrent("'!!' cannot be used as a prefix operator; to negate twice, write '! !'")
            marks += mark()
            operators += current
            bump()
        }
        postfix()
        for (i in marks.indices.reversed()) {
            checkIncrement(operators[i], lastNode!!)
            wrap(marks[i], PREFIX_EXPRESSION)
        }
    }

    /** `++` と `--` の対象は、代入できる式でなければならない(2.6.2) */
    private fun checkIncrement(operator: Token, operand: SyntaxNode) {
        if (operator.kind != PLUS_PLUS && operator.kind != MINUS_MINUS) return
        if (!isAssignable(operand)) {
            report(operator.start, operator.end, "'${operator.kind.text}' needs a variable, a property, or an indexed element")
        }
    }

    private tailrec fun isAssignable(node: SyntaxNode): Boolean = when (node.kind) {
        NAME_EXPRESSION, MEMBER_EXPRESSION, INDEX_EXPRESSION, MISSING, ERROR -> true
        PARENTHESIZED_EXPRESSION -> isAssignable(node.nodes.first())
        else -> false
    }

    // ---- 後置(2.6.6) ----

    private fun postfix() {
        val mark = mark()
        primary()
        val start = skipBlank(mark)
        if (lastNode!!.kind in WITHOUT_SUFFIX && (current.kind in SUFFIX_START || atLambda())) {
            val keyword = textOf(lastNode!!.tokens.first())
            reportCurrent("'$keyword' cannot be followed by ${describeCurrent()}; enclose the '$keyword' expression in parentheses")
        }
        while (true) {
            when (current.kind) {
                PLUS_PLUS, MINUS_MINUS -> {
                    checkIncrement(current, lastNode!!)
                    bump()
                    wrap(start, POSTFIX_EXPRESSION)
                }
                NOT_NULL -> {
                    bump()
                    wrap(start, POSTFIX_EXPRESSION)
                }
                QUESTION -> if (isConditionalOperator()) {
                    conditionalOperator(start)
                } else {
                    bump()
                    wrap(start, POSTFIX_EXPRESSION)
                }
                DOT, QUESTION_DOT -> {
                    if (at(QUESTION_DOT) && peek(1) == DOT) { // x?..y(1.7.2)
                        reportCurrent("'?..' is read as '?.' and '.'; for a range, put a space after '?'")
                        bump()
                        bump()
                        nested(parse = ::prefix)
                        wrap(start, ERROR)
                        return
                    }
                    bump()
                    nameAfterDot()
                    wrap(start, MEMBER_EXPRESSION)
                }
                LEFT_PAREN -> call(start)
                LEFT_BRACKET -> {
                    index()
                    wrap(start, INDEX_EXPRESSION)
                }
                COLON_COLON -> reference(start)
                LESS -> {
                    if (peek(1) == GREATER && (peek(2) == LEFT_PAREN || peek(2) == COLON_COLON)) { // f<>()
                        typeArguments()
                        if (at(LEFT_PAREN)) call(start) else reference(start)
                        continue
                    }
                    if (!isName(lastNode!!)) {
                        if (lastNode!!.kind == LITERAL_EXPRESSION || !isMisplacedTypeArguments()) return
                        reportCurrent("Type arguments can only follow a name")
                    }
                    if (!attempt(::typeArgumentsInExpression)) return
                    if (at(COLON_COLON)) reference(start) else call(start)
                }
                LEFT_BRACE, LABEL -> {
                    if (!atLambda()) return
                    if (lastNode!!.kind == CALL_EXPRESSION) reportCurrent("A call can have only one trailing lambda")
                    call(start)
                }
                else -> return
            }
        }
    }

    private fun isName(node: SyntaxNode) = node.kind == NAME_EXPRESSION || node.kind == MEMBER_EXPRESSION

    /** `<` が比較でなく型引数の始まりなら読む(2.7.2) */
    private fun typeArgumentsInExpression(): Boolean {
        typeArguments()
        return at(LEFT_PAREN) || at(COLON_COLON) || atLambda()
    }

    /**
     * 名前でない式の後の `<` が、型引数のつもりで書かれたか。
     * 引数が 1 つなら、比較と読んでも連鎖になり必ず誤りなので、案内を出せる。2 つ以上なら `f(1 < b, c > (d))` のように正しいことがある
     */
    private fun isMisplacedTypeArguments(): Boolean {
        var found = false
        attempt {
            found = typeArgumentsInExpression() && lastNode!!.nodes.size == 1
            false
        }
        return found
    }

    /** 今の字句からラムダが始まるか。条件式の最上位には、ラムダを書けない(2.7.1) */
    private fun atLambda(): Boolean =
        !isInCondition && (at(LEFT_BRACE) || at(LABEL) && peek(1) == LEFT_BRACE)

    /** 引数と末尾ラムダのうち、あるものを読む。今の字句から、少なくとも一方が始まること */
    private fun call(start: Int) {
        if (at(LEFT_PAREN)) valueArguments()
        if (atLambda()) lambda()
        wrap(start, CALL_EXPRESSION)
    }

    override fun valueArguments() {
        val start = mark()
        bracketed(LEFT_PAREN, RIGHT_PAREN) {
            commaList(RIGHT_PAREN, "an expression", { canBeginExpression() || at(STAR) }, item = ::valueArgument)
        }
        wrap(start, VALUE_ARGUMENTS)
    }

    private fun valueArgument() {
        val start = mark()
        if (at(IDENTIFIER) && peek(1) == ASSIGN) {
            bump()
            bump()
        }
        eat(STAR)
        expression()
        wrap(start, VALUE_ARGUMENT)
    }

    private fun index() = bracketed(LEFT_BRACKET, RIGHT_BRACKET) {
        if (at(RIGHT_BRACKET)) {
            expected("an expression")
            missing()
        }
        commaList(RIGHT_BRACKET, "an expression", ::canBeginExpression, item = ::expression)
    }

    private fun reference(start: Int) {
        bump()
        if (!eat(CLASS)) name("a name or 'class'")
        wrap(start, REFERENCE_EXPRESSION)
    }

    /**
     * 今の `?` が、Garlic にない `c ? a : b` の `?` か。
     * 後ろに式が続き、同じ入れ子の中に `:` があれば、そうみなす。
     */
    override fun isConditionalOperator(): Boolean {
        if (!canBeginExpression(peek(1)) || current.start in notConditional) return false
        val passed = mutableListOf(current.start)
        return hasColonAhead(passed).also { if (!it) notConditional += passed }
    }

    /** 同じ入れ子の中に `:` がないと分かった `?` の位置。長い式で、`?` のたびに先読みし直さないために使う */
    private val notConditional = HashSet<Int>()

    /** 今の `?` と同じ入れ子の中に `:` があるか。途中の、同じ入れ子の `?` の位置を [passed] に加える */
    private fun hasColonAhead(passed: MutableList<Int>): Boolean {
        var depth = 0
        var n = 1
        while (true) {
            when (peek(n)) {
                QUESTION -> if (depth == 0) passed += peekToken(n).start
                LEFT_BRACE -> if (depth == 0 && isInCondition) return false else depth++
                LEFT_PAREN, LEFT_BRACKET, STRING_START, TEMPLATE_START -> depth++
                RIGHT_PAREN, RIGHT_BRACKET, RIGHT_BRACE, STRING_END, TEMPLATE_END -> if (--depth < 0) return false
                COLON -> if (depth == 0) return true
                COMMA, ASSIGN, ARROW, SEMICOLON, FUN, VAL, VAR -> if (depth == 0) return false
                END_OF_FILE -> return false
                else -> {}
            }
            n++
        }
    }

    private fun conditionalOperator(start: Int) {
        reportCurrent("Garlic has no 'c ? a : b'; use 'if c { a } else { b }'")
        bump()
        expression()
        if (eat(COLON)) expression()
        wrap(start, ERROR)
    }

    // ---- 一次式(2.6.7、2.6.10、2.6.12) ----

    private fun primary() {
        val start = mark()
        when (current.kind) {
            IDENTIFIER -> single(NAME_EXPRESSION)
            INT_LITERAL, BIGINT_LITERAL, FLOAT_LITERAL, CHAR_LITERAL, TRUE, FALSE, NULL -> single(LITERAL_EXPRESSION)
            STRING_START -> stringLiteral()
            LEFT_PAREN -> {
                bracketed(LEFT_PAREN, RIGHT_PAREN, ::expression)
                wrap(start, PARENTHESIZED_EXPRESSION)
            }
            COLON_COLON -> {
                bump()
                name("a name")
                wrap(start, REFERENCE_EXPRESSION)
            }
            THIS -> {
                bump()
                eat(LABEL_REFERENCE)
                wrap(start, THIS_EXPRESSION)
            }
            SUPER -> superExpression()
            RETURN -> {
                bump()
                eat(LABEL_REFERENCE)
                if (canBeginExpression()) expression()
                wrap(start, RETURN_EXPRESSION)
            }
            BREAK, CONTINUE -> {
                val kind = if (at(BREAK)) BREAK_EXPRESSION else CONTINUE_EXPRESSION
                bump()
                eat(LABEL_REFERENCE)
                wrap(start, kind)
            }
            UNDERSCORE -> {
                reportCurrent("'_' is not a name and has no value")
                single(ERROR)
            }
            OBJECT -> if (isAfterUnclosedBracket()) {
                expected("an expression")
                missing()
            } else {
                reportCurrent("Object expressions are not yet supported; use a lambda (SAM conversion) or a class")
                if (!skipGarbage(kind = ERROR)) missing()
            }
            THROW -> { // 字句解析が報告している
                bump()
                if (canBeginExpression()) expression()
                wrap(start, ERROR)
            }
            TRY, CATCH, FINALLY -> tryStatement()
            AT -> {
                annotationsBeforeExpression(isStatement = false)
                if (canBeginExpression()) nested(parse = ::prefix)
                wrap(start, ERROR)
            }
            IF -> ifExpression()
            WHEN -> whenExpression()
            FUN -> anonymousFunction()
            LEFT_BRACE, LABEL -> if (atLambda()) {
                lambda()
            } else {
                expected("an expression")
                missing()
            }
            else -> {
                expected("an expression")
                missing()
            }
        }
    }

    /** Garlic にない `try { } catch (e: E) { } finally { }`。字句解析が報告しているので、黙って読む */
    private fun tryStatement() {
        val start = mark()
        while (at(TRY) || at(CATCH) || at(FINALLY)) {
            bump()
            if (at(LEFT_PAREN)) bracketed(LEFT_PAREN, RIGHT_PAREN) { skipGarbage(stopAtComma = false) }
            if (at(LEFT_BRACE)) block()
        }
        wrap(start, ERROR)
    }

    private fun superExpression() {
        val start = mark()
        bump()
        if (!eat(LABEL_REFERENCE) && eat(LESS)) {
            type()
            closeAngle()
        }
        wrap(start, SUPER_EXPRESSION)
    }

    override fun stringLiteral() {
        val start = mark()
        bump()
        while (!at(STRING_END)) {
            val part = mark()
            when (current.kind) {
                TEMPLATE_NAME_PREFIX -> {
                    bump()
                    single(if (at(THIS)) THIS_EXPRESSION else NAME_EXPRESSION)
                    wrap(part, TEMPLATE)
                }
                TEMPLATE_START -> {
                    template(::expression)
                    wrap(part, TEMPLATE)
                }
                else -> bump()
            }
        }
        bump()
        wrap(start, STRING_LITERAL)
    }

    // ---- if と when(2.6.8、2.6.9) ----

    /** 条件を読む(2.7.1) */
    private fun condition(hasBody: Boolean = true) = inCondition(if (hasBody) current.start else -1, ::expression)

    /** @param start 本体がすぐ後に来る条件の始まり。初期化文など、すぐ後に来ないものでは -1 */
    private fun inCondition(start: Int, parse: () -> Unit) = withMode(Mode.CONDITION) {
        val savedStart = conditionStart
        val savedSearch = bodySearchedFor
        val savedResult = hasBody
        conditionStart = start
        parse()
        conditionStart = savedStart
        bodySearchedFor = savedSearch
        hasBody = savedResult
    }

    /** 本体のブロックを読む。波括弧を忘れた本体は、[message] で報告し、文 1 つのブロックとして読む */
    private fun body(message: String) {
        joinBraceOnNextLine()
        if (at(LEFT_BRACE)) {
            block()
        } else if (canBeginStatement()) {
            reportCurrent(message)
            val start = mark()
            nested { withMode(Mode.UNBRACED_BODY, ::statement) }
            wrap(start, BLOCK)
        } else {
            when {
                at(ELSE) -> reportCurrent(message)
                at(SEMICOLON) && (canBeginExpression(peek(1)) || peek(1) in DECLARATION_OR_LOOP) -> reportPrevious(message) // 次の行に本体のつもりの文がある
                else -> expected("'{'")
            }
            missing()
        }
    }

    /** 次の行の `{` を、報告したうえでヘッダの続きとして読めるようにする */
    private fun joinBraceOnNextLine() {
        if (!at(SEMICOLON) || current.start != current.end || peek(1) != LEFT_BRACE) return
        bump()
        reportCurrent("'{' must be on the same line as the end of the header")
    }

    /**
     * 条件の後に `{ ... } { ... }` と 2 つ続くなら、最初のものは条件のつもりの末尾ラムダとみなし、報告して読み飛ばす(2.7.1)。
     * 正しいコードでは、本体のすぐ後に `{` は続かない。
     */
    private fun lambdaBeforeBody() {
        while (!isInCondition && at(LEFT_BRACE) && closing()?.let { peek(it + 1) } == LEFT_BRACE) {
            reportCurrent("A lambda in a condition must be in parentheses: (xs.any { ... }); only one block can follow the condition")
            val start = mark()
            block()
            wrap(start, SKIPPED)
        }
    }

    private fun ifExpression() {
        // else if の連鎖は、長くてもスタックを使わないように繰り返しで読む
        val marks = ArrayList<Int>()
        while (true) {
            marks += mark()
            bump()
            ifHeader()
            lambdaBeforeBody()
            body("The body of 'if' must be a block: if c { ... }")
            if (!eat(ELSE)) break
            if (at(IF)) continue
            body("'else' must be followed by a block or 'if'")
            break
        }
        for (start in marks.asReversed()) wrap(start, IF_EXPRESSION)
        blockExpressionEnd = lastNode!!.end
    }

    private fun ifHeader() {
        val start = mark()
        if (at(LEFT_PAREN) && (peek(1) == VAL || peek(1) == VAR)) {
            reportCurrent("Remove the parentheses: if val x = f(); c { ... }")
            bracketed(LEFT_PAREN, RIGHT_PAREN) {
                localVariable(mark())
                eat(SEMICOLON)
                expression()
            }
            return
        }
        if (at(VAL) || at(VAR)) {
            inCondition(-1) { localVariable(mark()) }
            if (!eat(SEMICOLON)) {
                expected("';' and a condition")
                missing(MISSING_TOKEN)
            }
        }
        condition()
        if (at(SEMICOLON) && current.start < current.end) { // if f(); c { }
            val statement = lastNode!!
            if (statement.kind != ERROR) { // if x = f(); c { } は、代入のエラーだけにする
                report(statement.start, statement.end, "Only a 'val' or 'var' declaration can precede ';' in 'if'")
            }
            bump()
            wrap(start, SKIPPED)
            condition()
        }
    }

    private fun whenExpression() {
        val start = mark()
        bump()
        val hasSubject = !at(LEFT_BRACE)
        if (hasSubject) {
            whenSubject()
            lambdaBeforeBody()
        }
        joinBraceOnNextLine()
        if (at(LEFT_BRACE)) {
            braced { whenEntries(hasSubject) }
        } else {
            expected("'{'")
            missing(MISSING_TOKEN)
        }
        wrap(start, WHEN_EXPRESSION)
        blockExpressionEnd = lastNode!!.end
    }

    private fun whenSubject() {
        val start = mark()
        if (at(VAR)) reportCurrent("The variable of 'when' must be declared with 'val'")
        if (eat(VAL) || eat(VAR)) {
            name("a variable name")
            if (eat(COLON)) type()
            if (!eat(ASSIGN)) {
                expected("'='")
                missing(MISSING_TOKEN)
            }
        }
        condition()
        wrap(start, WHEN_SUBJECT)
    }

    private fun whenEntries(hasSubject: Boolean) {
        var hasElse = false
        separatedList("a 'when' entry", { canBeginExpression() || at(ELSE) || current.kind in CONDITION_OPERATORS }) {
            if (hasElse) reportCurrent("The 'else' entry must be the last entry, and there can be only one")
            if (at(ELSE)) hasElse = true
            whenEntry(hasSubject)
        }
    }

    private fun whenEntry(hasSubject: Boolean) {
        val start = mark()
        val isElse = eat(ELSE)
        var count = 0
        var hasReadArrow = false
        if (!isElse) {
            do {
                hasReadArrow = whenCondition()
                count++
            } while (!hasReadArrow && eat(COMMA) && !at(ARROW))
        }
        if (!hasReadArrow && at(IF)) {
            when {
                isElse -> reportCurrent("The 'else' entry cannot have a guard")
                !hasSubject -> reportCurrent("A guard needs a 'when' with a subject; use '&&'")
                count > 1 -> reportCurrent("A guard can follow only a single condition")
            }
            val guard = mark()
            bump()
            expression()
            wrap(guard, WHEN_GUARD)
        }
        if (hasReadArrow || arrow("condition")) {
            whenEntryBody()
        } else {
            expected("'->'")
            skipGarbage(stopAtComma = false)
            missing()
        }
        wrap(start, WHEN_ENTRY)
    }

    /** 区切りの `->` を読む。次の行にあれば、報告したうえで読む */
    private fun arrow(before: String): Boolean {
        if (at(SEMICOLON) && peek(1) == ARROW) {
            bump()
            reportCurrent("'->' must be on the same line as the end of the $before")
        }
        if (atFatArrow()) {
            report(current.start, peekToken(1).end, "Garlic uses '->', not '=>'")
            bump()
            bump()
            return true
        }
        return eat(ARROW)
    }

    /** `->` のつもりで書いた `=>` か */
    private fun atFatArrow(): Boolean = at(ASSIGN) && peek(1) == GREATER && peekToken(1).start == current.end

    /** 枝の条件の式の中で、最後の型が区切りの `->` まで読んでしまったか */
    private var hasReadArrowInCondition = false

    private tailrec fun endsWithMissing(node: SyntaxNode): Boolean =
        node.kind == MISSING || endsWithMissing(node.children.lastOrNull() as? SyntaxNode ?: return false)

    /** @return 区切りの `->` まで読んでしまったか。[typeBeforeArrow] を参照 */
    private fun whenCondition(): Boolean {
        val start = mark()
        var hasReadArrow = false
        when (current.kind) {
            IS, NOT_IS -> {
                bump()
                hasReadArrow = typeBeforeArrow()
            }
            IN, NOT_IN -> {
                bump()
                expression()
            }
            else -> {
                hasReadArrowInCondition = false
                withMode(Mode.WHEN_CONDITION, ::expression)
                hasReadArrow = hasReadArrowInCondition
            }
        }
        // is (A) -> f(x) の f は型として読んだので、本体の残りだけを読んでも意味がない
        if (hasReadArrow && !endsWithMissing(lastNode!!)) skipGarbage(stopAtComma = false)
        wrap(start, WHEN_CONDITION)
        return hasReadArrow
    }

    private fun whenEntryBody() = when {
        at(LEFT_BRACE) -> block()
        canBeginStatement() -> statement()
        else -> {
            if (lastNode?.kind != WHEN_CONDITION) expected("an expression or a block")
            missing()
        }
    }

    // ---- ラムダと無名関数(2.6.11) ----

    private fun lambda() {
        val start = mark()
        eat(LABEL)
        braced {
            lambdaParameters()
            statementList()
        }
        wrap(start, LAMBDA_EXPRESSION)
    }

    /** 引数と `->` があれば読む。引数の並びの後に `->` が来るときだけ、引数とみなす(規則 1) */
    private fun lambdaParameters() {
        val start = mark()
        var hasReadArrow = false
        val isExplicit = at(ARROW) || (at(IDENTIFIER) || at(UNDERSCORE) || at(LEFT_PAREN)) &&
            attempt(::parametersBeforeArrow)
        when {
            isExplicit -> arrow("parameters")
            looksLikeParameters() -> { // 引数のつもりで読んで、誤りを報告する
                do {
                    hasReadArrow = variable(isLambdaParameter = true)
                } while (!hasReadArrow && eat(COMMA) && !at(ARROW))
                if (!hasReadArrow && !arrow("parameters")) {
                    expected("'->'")
                    missing(MISSING_TOKEN)
                }
            }
            else -> return
        }
        wrap(start, LAMBDA_PARAMETERS)
    }

    /** コンマで区切った名前か分割代入の後に `:` があるか。文にはない形なので、誤りのある引数とみなせる */
    private fun looksLikeParameters(): Boolean {
        var n = 0
        while (true) {
            when (peek(n)) {
                IDENTIFIER, UNDERSCORE -> n++
                LEFT_PAREN -> n = (closing(n) ?: return false) + 1
                else -> return false
            }
            when (peek(n)) {
                COLON -> return true
                COMMA -> n++
                else -> return false
            }
        }
    }

    /** 試し読みの中で、引数の並びを読む。後に `->` があれば true */
    private fun parametersBeforeArrow(): Boolean {
        do {
            if (!at(IDENTIFIER) && !at(UNDERSCORE) && !at(LEFT_PAREN)) return false
            variable(isLambdaParameter = true)
        } while (eat(COMMA) && !at(ARROW))
        return at(ARROW) || at(SEMICOLON) && peek(1) == ARROW || atFatArrow()
    }

    /** `for` の変数かラムダの引数。@return [typeBeforeArrow] を参照 */
    private fun variable(isLambdaParameter: Boolean): Boolean {
        val start = mark()
        if (!isLambdaParameter && (at(VAL) || at(VAR))) {
            reportCurrent("Remove '${textOf(current)}': the variable of 'for' is declared without it")
            single(SKIPPED)
        }
        val isDestructuring = at(LEFT_PAREN)
        if (isDestructuring) destructuring() else if (!eat(UNDERSCORE)) name("a variable name")
        var hasReadArrow = false
        if ((isLambdaParameter || !isDestructuring) && eat(COLON)) {
            if (isLambdaParameter) hasReadArrow = typeBeforeArrow() else type()
        }
        wrap(start, VARIABLE)
        return hasReadArrow
    }

    private fun destructuring() {
        val start = mark()
        bracketed(LEFT_PAREN, RIGHT_PAREN) {
            if (at(RIGHT_PAREN)) {
                expected("a variable name")
                missing()
            }
            commaList(RIGHT_PAREN, "a variable name", { at(IDENTIFIER) || at(UNDERSCORE) }) {
                val entry = mark()
                bump()
                if (eat(COLON)) type()
                wrap(entry, VARIABLE)
            }
        }
        wrap(start, DESTRUCTURING)
    }

    private fun anonymousFunction() {
        val start = mark()
        bump()
        if (at(LESS)) {
            reportCurrent("A function used as an expression cannot have type parameters")
            val parameters = mark()
            typeArguments()
            wrap(parameters, SKIPPED)
        }
        if (at(IDENTIFIER) || hasParenthesizedReceiver()) {
            val receiver = mark()
            if (!receiverType()) { // fun f() や fun A.f()
                val name = lastNode!!
                report(name.start, name.end, "A function used as an expression cannot have a name")
                wrap(receiver, SKIPPED)
            }
        }
        if (at(LEFT_PAREN)) {
            functionParameters()
        } else {
            expected("'('")
            missing()
        }
        if (eat(COLON)) type()
        if (eat(ASSIGN)) {
            expression()
        } else {
            body("The body of a function must be a block or begin with '='")
        }
        wrap(start, ANONYMOUS_FUNCTION)
    }

    // ---- 文(2.6.1 から 2.6.3) ----

    private fun canBeginStatement(): Boolean = when (current.kind) {
        IDENTIFIER, VAL, VAR, FUN, CLASS, INTERFACE, OBJECT, AT, FOR, WHILE, DO, LABEL -> true
        else -> canBeginExpression()
    }

    override fun block() {
        val start = mark()
        braced(::statementList)
        wrap(start, BLOCK)
    }

    private fun statementList() = separatedList("a statement", ::canBeginStatement, ::statement)

    /** `}` か終わりまで、[item] をセミコロン区切りで読む(2.1.1) */
    override fun separatedList(what: String, canBegin: () -> Boolean, item: () -> Unit) {
        while (true) {
            while (eat(SEMICOLON)) { /* 空の文 */ }
            if (current.kind in END_OF_LIST) return
            val first = current
            when {
                canBegin() -> item()
                at(ELSE) -> elseOnNextLine()
                else -> {
                    if (invalidBeforeCurrent() == null) reportCurrent("Expected $what, but found ${describeCurrent()}")
                    skipGarbage(stopAtComma = false)
                }
            }
            if (current === first) single(SKIPPED) // 必ず先に進む
            if (at(SEMICOLON) || current.kind in END_OF_LIST) continue
            expected("a new line or ';'")
            if (!canBegin()) skipGarbage(stopAtComma = false)
        }
    }

    /** `if` の `}` の次の行に書いた `else`(1.9) */
    private fun elseOnNextLine() {
        val before = if (previousKind == RIGHT_BRACE) "the '}'" else "the expression"
        reportCurrent("'else' must be on the same line as the end of $before before it")
        val start = mark()
        bump()
        if (at(IF)) ifExpression() else body("'else' must be followed by a block or 'if'")
        wrap(start, SKIPPED)
    }

    private fun statement() {
        while (at(LABEL) && peek(1) !in LOOPS && peek(1) != LEFT_BRACE) {
            reportCurrent("A label can be put only on a loop or a lambda")
            single(SKIPPED)
        }
        val start = mark()
        when {
            declaration(Scope.BLOCK) -> {}
            at(AT) -> { // 文の先頭のアノテーションは宣言に付く(2.6.1 の規則 1)
                annotationsBeforeExpression(isStatement = true)
                if (canBeginStatement()) statement()
                wrap(start, ERROR)
            }
            current.kind in LOOPS || at(LABEL) && peek(1) in LOOPS -> loop()
            else -> {
                expressionWithoutAssignment()
                if (current.kind !in ASSIGNMENT_OPERATORS) return
                if (!isAssignable(lastNode!!)) {
                    reportCurrent("The left side of '${textOf(current)}' must be a variable, a property, or an indexed element")
                }
                bump()
                expression()
                wrap(start, ASSIGNMENT)
            }
        }
    }

    override fun localVariable(start: Int) {
        bump()
        if (at(LEFT_PAREN)) {
            destructuring()
        } else {
            name("a variable name")
            if (eat(COLON)) type()
            delegation()
        }
        if (eat(ASSIGN)) expression()
        wrap(start, VARIABLE_DECLARATION)
    }

    private fun loop() {
        val start = mark()
        eat(LABEL)
        when (current.kind) {
            FOR -> {
                bump()
                forHeader()
                lambdaBeforeBody()
                body("The body of 'for' must be a block: for x in xs { ... }")
                wrap(start, FOR_LOOP)
            }
            WHILE -> {
                bump()
                condition()
                lambdaBeforeBody()
                body("The body of 'while' must be a block: while c { ... }")
                wrap(start, WHILE_LOOP)
            }
            else -> {
                bump()
                body("The body of 'do' must be a block: do { ... } while c")
                if (at(SEMICOLON) && peek(1) == WHILE) {
                    bump()
                    reportCurrent("The 'while' of 'do' must be on the same line as '}'")
                }
                if (eat(WHILE)) {
                    condition(hasBody = false)
                } else {
                    expected("'while'")
                    missing()
                }
                wrap(start, DO_WHILE_LOOP)
            }
        }
    }

    private fun forHeader() {
        // for (a, b) in xs でなければ、かっこは Kotlin・Java・C の書き方
        val close = if (at(LEFT_PAREN)) closing() else null
        val name = if (peek(1) == VAL || peek(1) == VAR) 2 else 1
        val isUnclosed = at(LEFT_PAREN) && close == null && peek(name) == IDENTIFIER && peek(name + 1) == IN // 書きかけの for (x in
        if (!isUnclosed && (close == null || peek(close + 1) == IN)) {
            forVariableAndIterable(::condition)
            return
        }
        val inside = if (close == null) emptySet() else tokensInParentheses(close)
        if (close == null || IN in inside && SEMICOLON !in inside) {
            reportCurrent("Remove the parentheses: for x in xs { ... }")
            bracketed(LEFT_PAREN, RIGHT_PAREN) { forVariableAndIterable(::expression) }
            return
        }
        reportCurrent(
            if (SEMICOLON in inside) "Garlic has no 'for (init; condition; update)'; use 'for i in 0 ..< n { ... }' or 'while'"
            else "Write the loop as: for x in xs { ... }"
        )
        missing()
        missing()
        val start = mark()
        repeat(close + 1) { bump() }
        wrap(start, SKIPPED)
    }

    /** 今の `(` から [close] 個先の `)` までの、すぐ内側の字句の種類 */
    private fun tokensInParentheses(close: Int): Set<TokenKind> {
        val kinds = HashSet<TokenKind>()
        var n = 1
        while (n < close) {
            kinds += peek(n)
            n = (closing(n) ?: n) + 1
        }
        return kinds
    }

    private fun forVariableAndIterable(iterable: () -> Unit) {
        variable(isLambdaParameter = false)
        if (eat(IN)) {
            iterable()
        } else {
            expected("'in'")
            withMode(Mode.CONDITION) { skipGarbage() }
            missing()
        }
    }

    // ---- ファイル全体(2.2) ----

    private fun sourceFile(): SyntaxTree {
        fileAnnotations()
        while (!at(END_OF_FILE)) {
            separatedList("a declaration", { at(PACKAGE) || at(IMPORT) || canBeginItem() }, ::topLevelItem)
            if (at(END_OF_FILE)) break
            reportCurrent("Unexpected ${describeCurrent()}")
            single(SKIPPED)
        }
        return finish(SOURCE_FILE)
    }

    /** ここまでに読んだもの。`package`・`import`・宣言の順に並ぶ */
    private enum class Section { START, IMPORTS, DECLARATIONS }

    private var section = Section.START

    private fun topLevelItem() {
        val start = mark()
        when {
            at(PACKAGE) -> {
                if (section != Section.START) reportCurrent("The package header must come first, and there can be only one")
                bump()
                qualifiedName("a package name")
                wrap(start, PACKAGE_HEADER)
                if (section == Section.START) section = Section.IMPORTS
            }
            at(IMPORT) -> {
                if (section == Section.DECLARATIONS) reportCurrent("Imports must come before the declarations")
                importDirective()
                if (section == Section.START) section = Section.IMPORTS
            }
            else -> {
                if (declaration(Scope.TOP_LEVEL)) {
                    section = Section.DECLARATIONS
                    return
                }
                if (lookahead.modifiers().end > 0 && !isCallOrAssignment()) {
                    modifiersWithoutDeclaration("Expected 'fun', 'val', 'var', 'class', or 'interface' after '${describeModifiers()}'")
                } else {
                    misplaced("Expected a declaration; statements can be written only in functions, and a program starts with 'fun main() { ... }'")
                }
            }
        }
    }

    private fun importDirective() {
        val start = mark()
        bump()
        qualifiedName("the name of a package or a class")
        if (at(DOT) && peek(1) == STAR) {
            bump()
            bump()
            if (at(AS)) reportCurrent("An import with '*' cannot have another name")
        }
        if (eat(AS)) name("a name")
        wrap(start, IMPORT_DIRECTIVE)
    }

    companion object {
        /** ファイル全体を読む */
        fun parseFile(source: SourceText): SyntaxTree = Parser(UnclosedBrackets.lex(source)).sourceFile()

        /** ソース全体を、文の並びとして読む */
        fun parseStatements(source: SourceText): SyntaxTree = Parser(UnclosedBrackets.lex(source)).run { fragment(::statementList) }

        /** ソース全体を、1 つの式として読む */
        fun parseExpression(source: SourceText): SyntaxTree = Parser(Lexer.lex(source)).run { fragment(::expression) }

        /** ソース全体を、1 つの型として読む */
        fun parseType(source: SourceText): SyntaxTree = Parser(Lexer.lex(source)).run { fragment(::type) }

        // 二項演算子の優先順位(2.6.4 の表)。表とは逆に、強く結び付くほど大きい
        private const val LOWEST = 1
        private const val COMPARISON = 4
        private const val NAMED_CHECK = 5
        private const val INFIX = 7
        private const val CAST = 11

        private val BINARY_PRECEDENCE: Map<TokenKind, Int> = listOf(
            1 to listOf(OR_OR),
            2 to listOf(AND_AND),
            3 to listOf(EQUAL, NOT_EQUAL, IDENTICAL, NOT_IDENTICAL),
            COMPARISON to listOf(LESS, GREATER, LESS_EQUAL, GREATER_EQUAL),
            NAMED_CHECK to listOf(IN, NOT_IN),
            6 to listOf(ELVIS),
            8 to listOf(RANGE, RANGE_UNTIL),
            9 to listOf(PLUS, MINUS, WRAPPING_PLUS, WRAPPING_MINUS),
            10 to listOf(STAR, SLASH, PERCENT, WRAPPING_STAR),
        ).flatMap { (precedence, kinds) -> kinds.map { it to precedence } }.toMap()

        /** Garlic にない演算子のうち、二項演算子として書かれるもの */
        private val INVALID_OPERATORS = setOf("&", "|", "^")

        private val ASSIGNMENT_OPERATORS = setOf(
            ASSIGN, PLUS_ASSIGN, MINUS_ASSIGN, STAR_ASSIGN, SLASH_ASSIGN, PERCENT_ASSIGN,
            WRAPPING_PLUS_ASSIGN, WRAPPING_MINUS_ASSIGN, WRAPPING_STAR_ASSIGN,
        )

        /** `!!` は誤りだが、案内を出すために読む */
        private val PREFIX_OPERATORS = setOf(MINUS, PLUS, NOT, PLUS_PLUS, MINUS_MINUS, NOT_NULL)

        /** 式の始まりになる字句。`_`・`object`・`throw` などは誤りだが、案内を出すために読む */
        private val EXPRESSION_START = PREFIX_OPERATORS + setOf(
            IDENTIFIER, INT_LITERAL, BIGINT_LITERAL, FLOAT_LITERAL, CHAR_LITERAL, TRUE, FALSE, NULL,
            STRING_START, LEFT_PAREN, COLON_COLON, THIS, SUPER, RETURN, BREAK, CONTINUE,
            IF, WHEN, FUN, LEFT_BRACE, LABEL,
            UNDERSCORE, OBJECT, THROW, TRY, CATCH, FINALLY, AT,
        )

        /** かっこで囲まなければ、後置の演算子や呼び出しを付けられない式(2.6.7) */
        private val WITHOUT_SUFFIX =
            setOf(IF_EXPRESSION, WHEN_EXPRESSION, RETURN_EXPRESSION, BREAK_EXPRESSION, CONTINUE_EXPRESSION)

        private val LOOPS = setOf(FOR, WHILE, DO)

        private val DECLARATION_OR_LOOP = LOOPS + VAL + VAR

        private val CONDITION_OPERATORS = setOf(IS, NOT_IS, IN, NOT_IN)

        /** 文などの並びを終える字句 */
        private val END_OF_LIST = setOf(RIGHT_BRACE, TEMPLATE_END, END_OF_FILE)

        /** infix 関数の右辺を書き終えていないとみなす字句 */
        private val END_OF_STATEMENT = END_OF_LIST + SEMICOLON

        private val SUFFIX_START =
            setOf(PLUS_PLUS, MINUS_MINUS, NOT_NULL, QUESTION, DOT, QUESTION_DOT, LEFT_PAREN, LEFT_BRACKET, COLON_COLON)
    }
}
