package garlic.compiler.syntax

import garlic.compiler.syntax.NodeKind.*
import garlic.compiler.syntax.TokenKind.*

/** 型(仕様書 2.5)と、型・式・宣言が共通に使う部品を読む。式と文は [Parser] にある。 */
internal abstract class TypeParser(lexed: LexedSource) : ParserBase(lexed) {

    /** 型の後に何が来られるか。型の終わりの判断と案内が変わる */
    protected enum class TypeContext {
        NORMAL,

        /** `is` か `as` の右辺 */
        IN_EXPRESSION,

        /** `when` の `is` 条件か、ラムダの引数。後に `->` が来る(2.7.9) */
        BEFORE_ARROW,

        /** `when` の枝の条件の中の、`is` か `as` の右辺 */
        IN_EXPRESSION_BEFORE_ARROW,
        ;

        val isInExpression: Boolean get() = this == IN_EXPRESSION || this == IN_EXPRESSION_BEFORE_ARROW
        val isBeforeArrow: Boolean get() = this == BEFORE_ARROW || this == IN_EXPRESSION_BEFORE_ARROW
    }

    /** 今の `?` が、Garlic にない `c ? a : b` の `?` か */
    protected abstract fun isConditionalOperator(): Boolean

    // ---- 型(2.5) ----

    protected fun canBeginType(): Boolean = at(IDENTIFIER) || at(LEFT_PAREN)

    protected fun type(context: TypeContext = TypeContext.NORMAL) {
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
                    functionTypeResult(start, context)
                    return@nested
                }
            } else {
                userType()
            }
            if (context.isInExpression && at(QUESTION) && isConditionalOperator()) return@nested // x is A ? b : c
            nullableSuffix(start)
            if (atReceiverDot()) {
                receiverDot(start)
                parenthesesInType(isFunction = true)
                functionTypeResult(start, context)
            }
            if (!context.isInExpression && invalidBeforeCurrent() == "&" && canBeginType()) { // T & Any(2.5 の規則 5)
                type()
                wrap(start, ERROR)
            }
        }
    }

    /**
     * 後に `->` が来る位置の型を読む。`(A) ->` は関数型の始まりとして読むので、区切りの `->` が残らないことがある(2.7.9)。
     *
     * @return 区切りの `->` まで型として読んでしまったか。エラーは報告済み
     */
    protected fun typeBeforeArrow(context: TypeContext = TypeContext.BEFORE_ARROW): Boolean {
        type(context)
        val type = lastNode!!
        if (type.kind != FUNCTION_TYPE) return false
        val isFollowedByArrow = current.kind in AFTER_FUNCTION_TYPE || at(SEMICOLON) && peek(1) == ARROW
        if (type.nodes.last().kind != MISSING && isFollowedByArrow) return false
        // 引数が 1 つで名前もなければ、かっこで囲んだ型のつもりだったとみなす
        val parameter = type.nodes.first().takeIf { it.kind == FUNCTION_TYPE_PARAMETERS }?.nodes?.singleOrNull()
        val hint = if (parameter != null && parameter.token(COLON) == null) "remove the parentheses around the type" else "no '->' is left after it"
        report(type.start, type.end, "'(...) ->' is read as a function type here; $hint")
        return true
    }

    /**
     * レシーバの型(`NonFunctionType`)と、その後の `.` を読む。今の字句からレシーバが始まること。
     *
     * @return 引数リストの前の `.` があったか。なければ、型だけを読んでいる
     */
    protected fun receiverType(): Boolean {
        val start = mark()
        if (at(LEFT_PAREN)) parenthesesInType() else userType()
        if (lastNode!!.kind == FUNCTION_TYPE_PARAMETERS) { // fun (A, B).() など
            report(lastNode!!.start, lastNode!!.end, "The parentheses before '.' must contain a single receiver type")
            wrap(start, ERROR)
        }
        nullableSuffix(start)
        if (!atReceiverDot()) return false
        receiverDot(start)
        return true
    }

    /** 宣言の名前と、その前の `レシーバの型 .` があれば読む。レシーバは、名前の直前の `.` で終わる(2.4.1 の規則 1) */
    protected fun receiverAndName(what: String) {
        if (at(LEFT_PAREN) && hasParenthesizedReceiver() || at(IDENTIFIER) && !isDeclaredName(0)) {
            val start = mark()
            if (at(LEFT_PAREN)) parenthesesInType() else userType(isReceiver = true)
            if (lastNode!!.kind == FUNCTION_TYPE_PARAMETERS) {
                report(lastNode!!.start, lastNode!!.end, "The parentheses before '.' must contain a single receiver type")
                wrap(start, ERROR)
            }
            nullableSuffix(start)
            if (at(DOT) || at(QUESTION_DOT)) {
                receiverDot(start)
            } else {
                expected("'.' and $what")
                missing(MISSING_TOKEN)
            }
        }
        name(what)
    }

    /** [n] 個先が、宣言される名前か。違えば、レシーバの型の一部 */
    private fun isDeclaredName(n: Int): Boolean {
        if (peek(n) != IDENTIFIER) return false
        val after = if (peek(n + 1) == LESS) (closingAngle(n + 1) ?: return false) + 1 else n + 1
        return peek(after) != DOT && peek(after) != QUESTION && peek(after) != QUESTION_DOT
    }

    /** [n] 個先の `<` に対応する `>` の位置 */
    private fun closingAngle(n: Int): Int? {
        var depth = 0
        var i = n
        while (true) {
            when (peek(i)) {
                LESS -> depth++
                GREATER, GREATER_EQUAL -> if (--depth == 0) return i
                LEFT_PAREN -> i = closing(i) ?: return null
                SEMICOLON, LEFT_BRACE, RIGHT_BRACE, RIGHT_PAREN, END_OF_FILE -> return null
                else -> {}
            }
            i++
        }
    }

    /** `fun (A).()` のように、かっこが引数リストではなくレシーバの型か */
    protected fun hasParenthesizedReceiver(): Boolean {
        if (!at(LEFT_PAREN)) return false
        val next = closing()?.let { peek(it + 1) }
        return next == DOT || next == QUESTION_DOT || next == QUESTION
    }

    private fun receiverDot(start: Int) {
        if (at(QUESTION_DOT)) {
            if (lastNode!!.kind == NULLABLE_TYPE) reportSecondQuestion()
            bumpSplit(QUESTION, DOT)
            wrap(start, NULLABLE_TYPE)
        }
        bump()
    }

    /** 関数型のレシーバの後の `.` か、`?` と `.` に分ける `?.`(2.7.8) */
    protected fun atReceiverDot(): Boolean = (at(DOT) || at(QUESTION_DOT)) && peek(1) == LEFT_PAREN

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

    /** @param isReceiver 宣言される名前の前の `.` で止まるか */
    protected fun userType(isReceiver: Boolean = false) {
        val start = mark()
        simpleUserType()
        while (at(DOT) && peek(1) != LEFT_PAREN && !(isReceiver && isDeclaredName(1))) {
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

    private fun functionTypeResult(start: Int, context: TypeContext) {
        if (eat(ARROW)) {
            // is (A) -> 1 のように後ろが型でなければ、typeBeforeArrow がまとめて報告する
            if (context.isBeforeArrow && !canBeginType()) missing() else type(context)
        } else {
            // かっこの中に誤りがあれば、関数型のつもりだったとは限らないので、-> は求めない
            if (lastNode!!.nodes.all { it.kind == FUNCTION_TYPE_PARAMETER }) expected("'->'")
            missing()
        }
        wrap(start, FUNCTION_TYPE)
    }

    protected fun typeArguments() {
        val start = mark()
        bump()
        commaList(GREATER, "a type", { canBeginType() || at(STAR) || at(IN) }, canSkip = false, ::typeProjection)
        closeAngle()
        wrap(start, TYPE_ARGUMENTS)
    }

    /** 型引数などを閉じる `>` を読む。`>=` なら `>` と `=` に分ける(2.7.3) */
    protected fun closeAngle() {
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

    // ---- 名前 ----

    protected fun nameAfterDot() = name("a name")

    protected fun name(what: String) {
        when {
            at(IDENTIFIER) -> bump()
            current.kind.isHardKeyword && (!isAtLineStart() || peek(1) == COLON) -> {
                val word = textOf(current)
                reportCurrent(
                    if (at(CLASS) && previousKind == DOT) "'class' is a keyword; for a class reference, write 'T::class'"
                    else "'$word' is a keyword; to use it as a name, write `$word`"
                )
                val start = mark()
                bump()
                wrap(start, ERROR)
            }
            at(UNDERSCORE) -> {
                reportCurrent("Expected $what; '_' is not a name")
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

    // ---- コンマ区切りの並び ----

    /**
     * [close] の手前まで、[item] をコンマ区切りで読む。最後のコンマは省略できる。
     *
     * @param what 要素の呼び名。エラーに使う
     * @param canBegin 今の字句から要素が始まるか。true なら [item] は字句を 1 つ以上読む
     * @param canSkip 余分な字句を読み飛ばして続けるか
     * @return コンマがあったか
     */
    protected fun commaList(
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
                val first = current
                item()
                if (current === first) break // item が約束に反して何も読まなくても、必ず終わる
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
            if (eat(COMMA)) hasComma = true else break
        }
        return hasComma
    }

    private companion object {
        /** `when` の条件かラムダの引数で、関数型の後に来られる字句 */
        val AFTER_FUNCTION_TYPE = setOf(ARROW, COMMA, IF, AND_AND, OR_OR, EQUAL, NOT_EQUAL)
    }
}
