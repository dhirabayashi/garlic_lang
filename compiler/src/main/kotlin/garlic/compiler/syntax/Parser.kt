package garlic.compiler.syntax

import garlic.compiler.syntax.NodeKind.*
import garlic.compiler.syntax.TokenKind.*

/**
 * 構文解析(仕様書第 2 章)。誤りがあっても止まらず、ソースを完全に復元できる木を作る。
 *
 * 今は型と式だけを読む。ブロックを含む式(`if`・`when`・ラムダ・無名関数・`else` 句)と条件式の制限、
 * 宣言と文はまだない。
 */
internal class Parser private constructor(lexed: LexedSource) : ParserBase(lexed) {

    private fun fragment(parse: () -> Unit): SyntaxTree {
        parse()
        while (at(SEMICOLON)) bump()
        if (!at(END_OF_FILE)) {
            if (invalidBeforeCurrent() == null) reportCurrent("Unexpected ${describeCurrent().removePrefix("a ")}")
            skipRest()
        }
        return finish(FRAGMENT)
    }

    // ---- 型(2.5) ----

    private fun canBeginType(): Boolean = at(IDENTIFIER) || at(LEFT_PAREN)

    /** @param inExpression `is` か `as` の右辺か */
    private fun type(inExpression: Boolean = false) {
        if (!canBeginType()) {
            expected("a type")
            missing()
            return
        }
        nested(weight = 2) {
            val start = mark()
            if (at(LEFT_PAREN)) {
                parenthesesInType()
                if (lastNode?.kind == FUNCTION_TYPE_PARAMETERS) {
                    functionTypeResult(start, inExpression)
                    return@nested
                }
            } else {
                userType()
            }
            if (inExpression && at(QUESTION) && isConditionalOperator()) return@nested // x is A ? b : c
            nullableSuffix(start)
            if (atReceiverDot()) {
                if (at(QUESTION_DOT)) {
                    if (lastNode!!.kind == NULLABLE_TYPE) reportSecondQuestion()
                    bumpSplit(QUESTION, DOT)
                    wrap(start, NULLABLE_TYPE)
                }
                bump()
                parenthesesInType(isFunction = true)
                functionTypeResult(start, inExpression)
            }
            if (!inExpression && invalidBeforeCurrent() == "&" && canBeginType()) { // T & Any(2.5 の規則 5)
                type()
                wrap(start, ERROR)
            }
        }
    }

    /** 関数型のレシーバの後の `.` か、`?` と `.` に分ける `?.`(2.7.8) */
    private fun atReceiverDot(): Boolean = (at(DOT) || at(QUESTION_DOT)) && peek(1) == LEFT_PAREN

    private fun nullableSuffix(start: Int) {
        if (!eat(QUESTION)) return
        if (at(QUESTION)) {
            reportSecondQuestion()
            val extra = mark()
            while (eat(QUESTION)) { /* まとめて誤りにする */ }
            wrap(extra, ERROR)
        }
        wrap(start, NULLABLE_TYPE)
    }

    private fun reportSecondQuestion() = reportCurrent("A type can have only one '?'")

    private fun userType() {
        val start = mark()
        simpleUserType()
        while (at(DOT) && peek(1) != LEFT_PAREN) {
            bump()
            if (at(IDENTIFIER)) simpleUserType() else nameAfterDot()
        }
        wrap(start, USER_TYPE)
    }

    private fun simpleUserType() {
        val start = mark()
        bump()
        if (at(LESS)) typeArguments()
        wrap(start, SIMPLE_USER_TYPE)
    }

    /**
     * `(` から `)` までを読む。`->` が続けば [FUNCTION_TYPE_PARAMETERS]、なければ [PARENTHESIZED_TYPE] にする。
     * かっこで囲んだ型として正しくなければ、`->` を忘れた関数型とみなす。
     */
    private fun parenthesesInType(isFunction: Boolean = false) {
        val start = mark()
        var count = 0
        var hasComma = false
        bracketed(LEFT_PAREN, RIGHT_PAREN) {
            hasComma = commaList(RIGHT_PAREN, "a type", ::canBeginType) {
                functionTypeParameter()
                count++
            }
        }
        wrap(start, FUNCTION_TYPE_PARAMETERS)
        if (isFunction || at(ARROW) || hasComma || count != 1) return
        val parameter = lastNode!!.node(FUNCTION_TYPE_PARAMETER)!!
        if (parameter.token(COLON) != null) return

        replaceLast(lastNode!!.children.flatMap { if (it === parameter) parameter.children else listOf(it) })
        wrap(start, PARENTHESIZED_TYPE)
    }

    private fun functionTypeParameter() {
        val start = mark()
        if (at(IDENTIFIER) && peek(1) == COLON) {
            bump()
            bump()
        }
        type()
        wrap(start, FUNCTION_TYPE_PARAMETER)
    }

    private fun functionTypeResult(start: Int, inExpression: Boolean) {
        if (eat(ARROW)) {
            type(inExpression)
        } else {
            // かっこの中に誤りがあれば、関数型のつもりだったとは限らないので、-> は求めない
            if (lastNode!!.nodes.all { it.kind == FUNCTION_TYPE_PARAMETER }) expected("'->'")
            missing()
        }
        wrap(start, FUNCTION_TYPE)
    }

    private fun typeArguments() {
        val start = mark()
        bump()
        commaList(GREATER, "a type", { canBeginType() || at(STAR) || at(IN) }, canSkip = false, ::typeProjection)
        closeAngle()
        wrap(start, TYPE_ARGUMENTS)
    }

    /** 型引数などを閉じる `>` を読む。`>=` なら `>` と `=` に分ける(2.7.3) */
    private fun closeAngle() {
        if (at(GREATER_EQUAL)) {
            bumpSplit(GREATER, ASSIGN)
        } else if (!eat(GREATER)) {
            expected("'>'")
            missing(MISSING_TOKEN)
        }
    }

    private fun typeProjection() {
        val start = mark()
        if (!eat(STAR)) {
            val isOut = atSoftKeyword("out") && (peek(1) == IDENTIFIER || peek(1) == LEFT_PAREN)
            if (at(IN) || isOut) bump()
            type()
        }
        wrap(start, TYPE_PROJECTION)
    }

    // ---- 式(2.6.4) ----

    private fun canBeginExpression(): Boolean = canBeginExpression(current.kind)

    private fun canBeginExpression(kind: TokenKind): Boolean = kind in EXPRESSION_START

    /** 式を読む。式の後の代入は文にしか書けないので、ここで誤りにする(2.6.2) */
    private fun expression() = nested {
        val start = mark()
        binary(LOWEST)
        if (current.kind !in ASSIGNMENT_OPERATORS) return@nested
        reportCurrent("An assignment is a statement and cannot be used as an expression")
        while (current.kind in ASSIGNMENT_OPERATORS) {
            bump()
            binary(LOWEST)
        }
        wrap(start, ERROR)
    }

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
                bump()
                binary(precedence + 1)
                wrap(start, BINARY_EXPRESSION)
                val hasInvalidOperand = lastNode!!.nodes.any { it.kind == BINARY_EXPRESSION && it.tokens.isEmpty() }
                if (precedence == COMPARISON && BINARY_PRECEDENCE[current.kind] == COMPARISON && !hasInvalidOperand) {
                    reportCurrent("Comparisons cannot be chained; combine them with '&&'")
                }
            }
        }
        return when (kind) {
            // 後に , や . などが続く名前は、infix 関数ではなく、, を書き忘れた次の要素とみなす
            IDENTIFIER -> if (peek(1) in NOT_AFTER_INFIX) null else Operator(INFIX) { start ->
                bump()
                binary(INFIX + 1)
                wrap(start, INFIX_CALL_EXPRESSION)
            }
            IS, NOT_IS -> typeOperator(NAMED_CHECK, IS_EXPRESSION)
            AS, SAFE_AS -> typeOperator(CAST, AS_EXPRESSION)
            else -> null
        }
    }

    private fun typeOperator(precedence: Int, node: NodeKind) = Operator(precedence) { start ->
        bump()
        type(inExpression = true)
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
        if (lastNode!!.kind in JUMPS && current.kind in SUFFIX_START) {
            reportCurrent("'${textOf(lastNode!!.tokens.first())}' cannot be followed by ${describeCurrent()}")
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
                    if (at(LEFT_PAREN)) call(start) else reference(start)
                }
                else -> return
            }
        }
    }

    private fun isName(node: SyntaxNode) = node.kind == NAME_EXPRESSION || node.kind == MEMBER_EXPRESSION

    /** `<` が比較でなく型引数の始まりなら読む(2.7.2) */
    private fun typeArgumentsInExpression(): Boolean {
        typeArguments()
        return at(LEFT_PAREN) || at(COLON_COLON)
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

    private fun call(start: Int) {
        valueArguments()
        wrap(start, CALL_EXPRESSION)
    }

    private fun valueArguments() {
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

    private fun nameAfterDot() = name("a name")

    private fun name(what: String) {
        when {
            at(IDENTIFIER) -> bump()
            current.kind.isHardKeyword && !isAtLineStart() -> {
                val word = textOf(current)
                reportCurrent(
                    if (at(CLASS)) "'class' is a keyword; for a class reference, write 'T::class'"
                    else "'$word' is a keyword; to use a member with this name, write `$word`"
                )
                val start = mark()
                bump()
                wrap(start, ERROR)
            }
            else -> {
                expected(what)
                missing()
            }
        }
    }

    /**
     * 今の `?` が、Garlic にない `c ? a : b` の `?` か。
     * 後ろに式が続き、同じ入れ子の中に `:` があれば、そうみなす。
     */
    private fun isConditionalOperator(): Boolean {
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
                LEFT_PAREN, LEFT_BRACKET, LEFT_BRACE, STRING_START, TEMPLATE_START -> depth++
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
            OBJECT -> {
                reportCurrent("Object expressions are not yet supported; use a lambda (SAM conversion) or a class")
                skipGarbage(kind = ERROR)
            }
            THROW -> { // 字句解析が報告している
                bump()
                if (canBeginExpression()) expression()
                wrap(start, ERROR)
            }
            TRY, CATCH, FINALLY -> single(ERROR)
            else -> {
                expected("an expression")
                missing()
            }
        }
    }

    private fun single(kind: NodeKind) {
        val start = mark()
        bump()
        wrap(start, kind)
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

    private fun stringLiteral() {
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

    // ---- コンマ区切りの並び ----

    /**
     * [close] の手前まで、[item] をコンマ区切りで読む。最後のコンマは省略できる。
     *
     * @param what 要素の呼び名。エラーに使う
     * @param canBegin 今の字句から要素が始まるか。true なら [item] は字句を 1 つ以上読む
     * @param canSkip 余分な字句を読み飛ばして続けるか
     * @return コンマがあったか
     */
    private fun commaList(
        close: TokenKind, what: String, canBegin: () -> Boolean, canSkip: Boolean = true, item: () -> Unit,
    ): Boolean {
        fun isAtClose() = at(close) || close == GREATER && at(GREATER_EQUAL)
        var hasComma = false
        if (isAtClose()) {
            if (close == GREATER) { // 型引数は 1 つ以上必要
                expected(what)
                missing()
            }
            return false
        }
        while (!isAtClose()) {
            if (canBegin()) {
                item()
            } else {
                expected(what)
                missing()
                if (!at(COMMA) && !(canSkip && skipGarbage())) break
            }
            if (eat(COMMA)) {
                hasComma = true
                continue
            }
            if (isAtClose()) break
            expected("',' or '${close.text}'")
            if (canBegin()) continue // , の書き忘れとみなす
            if (!canSkip || !skipGarbage()) break
            if (eat(COMMA)) hasComma = true
        }
        return hasComma
    }

    companion object {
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
            UNDERSCORE, OBJECT, THROW, TRY, CATCH, FINALLY,
        )

        private val JUMPS = setOf(RETURN_EXPRESSION, BREAK_EXPRESSION, CONTINUE_EXPRESSION)

        private val SUFFIX_START =
            setOf(PLUS_PLUS, MINUS_MINUS, NOT_NULL, QUESTION, DOT, QUESTION_DOT, LEFT_PAREN, LEFT_BRACKET, COLON_COLON)

        /** infix 関数の名前の後に来ない字句のうち、`,` の書き忘れを表すもの */
        private val NOT_AFTER_INFIX = setOf(COMMA, RIGHT_PAREN, RIGHT_BRACKET, ASSIGN, DOT, QUESTION_DOT)
    }
}
