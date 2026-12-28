package garlic.compiler.syntax

import garlic.compiler.syntax.NodeKind.ERROR
import garlic.compiler.syntax.NodeKind.MISSING
import garlic.compiler.syntax.NodeKind.MISSING_TOKEN
import garlic.compiler.syntax.NodeKind.SKIPPED
import garlic.compiler.syntax.TokenKind.*

/**
 * 構文解析の土台。字句を順に読み、木を組み立て、エラーから回復する。文法は [TypeParser] と [Parser] にある。
 *
 * 読んだ字句と作った節は [elements] に並べる。[wrap] が、[mark] の位置より後ろを 1 つの節にまとめる。
 */
internal abstract class ParserBase(private val lexed: LexedSource) {
    private val raw = lexed.tokens

    /** 読み飛ばさない字句の、[raw] での位置 */
    private val significant: IntArray = raw.indices.filter { !raw[it].kind.isSkipped }.toIntArray()

    /** 今の字句の、[significant] での位置 */
    private var position = 0

    /** [bumpSplit] で分けた字句の後ろ半分。あれば、これが今の字句になる */
    private var splitRest: Token? = null

    /** 次に [elements] へ移す字句の、[raw] での位置 */
    private var nextRaw = 0

    /** 最後に読んだ、長さのある字句。エラーの場所を示すために使う */
    private var previous: Token? = null

    private val elements = ArrayList<SyntaxElement>()

    // ---- 字句を読む ----

    protected val current: Token get() = splitRest ?: raw[significant[position]]

    protected fun at(kind: TokenKind): Boolean = current.kind == kind

    /** 今の字句の [n] 個先の字句の種類 */
    protected fun peek(n: Int): TokenKind = peekToken(n).kind

    protected fun peekToken(n: Int): Token = raw[significant[minOf(position + n, significant.size - 1)]]

    /** [from] 個先の開きかっこに対応する閉じかっこが、何個先の字句か。閉じていなければ null */
    protected fun closing(from: Int = 0): Int? =
        closings.getOrNull(position + from)?.takeIf { it >= 0 }?.let { it - position }

    /** 開きかっこと文字列の始まりの、対応する終わり。位置は [significant] のもので、なければ -1。先読みを繰り返しても遅くならないように表にする */
    private val closings: IntArray by lazy {
        val result = IntArray(significant.size) { -1 }
        val open = ArrayDeque<Int>()
        for (i in significant.indices) {
            val kind = raw[significant[i]].kind
            if (kind in OPENING) open.addLast(i)
            val opening = OPENING_OF[kind] ?: continue
            // ) と ] は、閉じていない { や文字列を越えて対応しない
            val index = open.indexOfLast { j ->
                val candidate = raw[significant[j]].kind
                candidate == opening || (kind == RIGHT_PAREN || kind == RIGHT_BRACKET) && candidate in FIRM
            }
            if (index < 0 || raw[significant[open[index]]].kind != opening) continue
            result[open[index]] = i
            while (open.size > index) open.removeLast()
        }
        result
    }

    /** 最後に読んだ、長さのある字句の種類 */
    protected val previousKind: TokenKind? get() = previous?.kind

    protected fun textOf(token: Token): String = lexed.textOf(token)

    /** 今の字句が、引用符のない [word] という識別子か(2.1 の規則 3) */
    protected fun atSoftKeyword(word: String): Boolean = at(IDENTIFIER) && textOf(current) == word

    /** 今の字句と直前の字句の間に行末があるか */
    protected fun isAtLineStart(): Boolean = skippedBeforeCurrent().any { token ->
        token.kind == NEWLINE ||
            token.kind == BLOCK_COMMENT && (token.start until token.end).any { newlineLength(lexed.source.text, it) > 0 }
    }

    /** 今の字句と直前の字句の間にある、誤った文字。その場所のエラーは報告済み */
    protected fun invalidBeforeCurrent(): String? =
        skippedBeforeCurrent().firstOrNull { it.kind == INVALID }?.let(::textOf)

    private fun skippedBeforeCurrent(): List<Token> =
        if (splitRest != null) emptyList() else raw.subList(nextRaw, significant[position])

    /** 今の字句を木に加えて、次に進む */
    protected fun bump() {
        val token = current
        check(token.kind != END_OF_FILE)
        if (splitRest == null) {
            while (nextRaw < significant[position]) elements += raw[nextRaw++]
        }
        elements += token
        if (token.start < token.end) previous = token
        splitRest = null
        position++
        nextRaw++
    }

    protected fun eat(kind: TokenKind): Boolean {
        if (!at(kind)) return false
        bump()
        return true
    }

    /** `>=` や `?.` を 2 つの字句に分け、前半を木に加える。後半が今の字句になる(2.7.3、2.7.8) */
    protected fun bumpSplit(first: TokenKind, second: TokenKind) {
        val token = current
        val middle = token.start + first.text!!.length
        while (nextRaw < significant[position]) elements += raw[nextRaw++]
        val head = Token(first, token.start, middle)
        elements += head
        previous = head
        splitRest = Token(second, middle, token.end)
    }

    // ---- 木を組み立てる ----

    protected fun mark(): Int = elements.size

    /** [mark] より後ろの要素を 1 つの節にまとめる。先頭の空白は、外側の節に残す */
    protected fun wrap(mark: Int, kind: NodeKind) {
        val from = skipBlank(mark)
        val children = elements.subList(from, elements.size)
        check(children.isNotEmpty()) { "$kind には中身が必要" }
        val node = SyntaxNode(kind, children.toList(), children.first().start, children.last().end)
        children.clear()
        elements += node
    }

    /** [mark] を、空白の後まで進める。同じ位置から何度も [wrap] するとき、空白を毎回数え直さないために使う */
    protected fun skipBlank(mark: Int): Int {
        var from = mark
        while (from < elements.size && (elements[from] as? Token)?.kind?.isSkipped == true) from++
        return from
    }

    /** 直前に作った節を [replacement] で置き換える。範囲は変わらないこと */
    protected fun replaceLast(replacement: List<SyntaxElement>) {
        elements.removeLast()
        elements += replacement
    }

    protected val lastNode: SyntaxNode? get() = elements.lastOrNull() as? SyntaxNode

    protected fun missing(kind: NodeKind = MISSING) {
        val at = previous?.end ?: 0
        elements += SyntaxNode(kind, emptyList(), at, at)
    }

    /** ファイルの終わりまで読んで、木を完成させる */
    protected fun finish(kind: NodeKind): SyntaxTree {
        check(at(END_OF_FILE) && splitRest == null)
        while (nextRaw < raw.size) elements += raw[nextRaw++]
        val root = SyntaxNode(kind, elements.toList(), 0, lexed.source.text.length)
        return SyntaxTree(lexed.source, root, (lexed.diagnostics + diagnostics).sortedBy { it.start })
    }

    // ---- エラーを報告する ----

    private val diagnostics = mutableListOf<Diagnostic>()
    private val reportedAt = HashSet<Int>()

    /** 同じ位置のエラーは最初の 1 つだけを報告する。字句解析が報告した場所にも重ねない */
    protected fun report(start: Int, end: Int, message: String) {
        if (isSpeculating) throw SpeculationFailed
        if (start in reportedAt || isReportedByLexer(start, end)) return
        reportedAt += start
        diagnostics += Diagnostic(start, end, message)
    }

    private fun isReportedByLexer(start: Int, end: Int): Boolean = lexed.diagnostics.any {
        if (start == end) it.start <= start && start <= it.end else it.start < end && start < it.end
    }

    protected fun reportCurrent(message: String) = report(current.start, current.end, message)

    /**
     * 今の字句の場所に [what] がないことを報告する。
     * 今の字句が次の行にあるときは、書き忘れた行である直前の字句の場所で報告する。
     */
    protected fun expected(what: String) {
        if (isSpeculating) throw SpeculationFailed
        if (invalidBeforeCurrent() != null) return
        val before = previous
        if (before != null && (current.start == current.end || isAtLineStart())) {
            reportPrevious("Expected $what after '${textOf(before)}'")
        } else {
            reportCurrent("Expected $what, but found ${describeCurrent()}")
        }
    }

    /** 直前の字句の場所で報告する */
    protected fun reportPrevious(message: String) {
        val token = previous ?: current
        report(token.start, token.end, message)
    }

    protected fun describeCurrent(): String = when {
        at(END_OF_FILE) -> "the end of the file"
        at(STRING_START) -> "a string literal"
        current.start == current.end -> "the end of the line"
        else -> "'${textOf(current)}'"
    }

    // ---- 試しに読む ----

    private var isSpeculating = false

    /** 試しに読んでいる間にエラーを見つけたことを表す。外には出ない */
    private object SpeculationFailed : RuntimeException(null, null, false, false) {
        private fun readResolve(): Any = SpeculationFailed
    }

    /** [parse] を試す。エラーがあるか false を返したら、読む前の状態に戻して false を返す */
    protected fun attempt(parse: () -> Boolean): Boolean {
        check(!isSpeculating) { "attempt は入れ子にできない" }
        val savedPosition = position
        val savedSplit = splitRest
        val savedNextRaw = nextRaw
        val savedPrevious = previous
        val savedSize = elements.size
        val savedDepth = depth
        val savedParens = openParens
        val savedBrackets = openBrackets
        val savedMode = mode
        isSpeculating = true
        val succeeded = try {
            parse()
        } catch (_: SpeculationFailed) {
            false
        } finally {
            isSpeculating = false
        }
        if (!succeeded) {
            position = savedPosition
            splitRest = savedSplit
            nextRaw = savedNextRaw
            previous = savedPrevious
            depth = savedDepth
            openParens = savedParens
            openBrackets = savedBrackets
            mode = savedMode
            elements.subList(savedSize, elements.size).clear()
        }
        return succeeded
    }

    // ---- 入れ子 ----

    private var depth = 0

    /** 入れ子が深すぎるときに、スタックがあふれる代わりにエラーにする。[weight] は使うスタックの大きさの目安 */
    protected fun nested(weight: Int = 1, parse: () -> Unit) {
        if (depth >= MAX_DEPTH) {
            reportCurrent("The code is nested too deeply")
            if (!skipGarbage(kind = ERROR)) missing()
            return
        }
        depth += weight
        parse()
        depth -= weight
    }

    /** いちばん内側のブロックかテンプレートの中で、読んでいる途中の `(` と `[` の数。余分な閉じかっこを見分けるために使う */
    private var openParens = 0
    private var openBrackets = 0

    /** 式の読み方を変える文脈。かっこ・ブロック・テンプレートの中に入ると [NORMAL] に戻る */
    protected enum class Mode {
        NORMAL,

        /** 条件式の最上位(2.7.1)。`{` が本体の始まりになる */
        CONDITION,

        /** 波括弧を忘れた本体。`else` は、本体の式ではなく外側の `if` に付く */
        UNBRACED_BODY,

        /** `when` の枝の条件。式の後に `->` が来る */
        WHEN_CONDITION,
    }

    protected var mode = Mode.NORMAL
        private set

    protected val isInCondition: Boolean get() = mode == Mode.CONDITION

    protected fun withMode(newMode: Mode, parse: () -> Unit) {
        val saved = mode
        mode = newMode
        parse()
        mode = saved
    }

    /** [open] を読み、[parse] で中身を読み、[close] を読む。[close] までの余分な字句は誤りとしてまとめる */
    protected fun bracketed(open: TokenKind, close: TokenKind, parse: () -> Unit) {
        val isParen = open == LEFT_PAREN
        bump()
        if (isParen) openParens++ else openBrackets++
        withMode(Mode.NORMAL, parse)
        if (!at(close)) {
            expected("'${close.text}'")
            skipGarbage(stopAtComma = false)
        }
        if (isParen) openParens-- else openBrackets--
        if (!eat(close)) missing(MISSING_TOKEN)
    }

    /** `{` から対応する `}` までを読む。[parse] は、`}` かファイルかテンプレートの終わりまで読むこと */
    protected fun braced(parse: () -> Unit) = nested(weight = 2) {
        bump()
        isolated(parse)
        if (!eat(RIGHT_BRACE)) {
            expected("'}'")
            missing(MISSING_TOKEN)
        }
    }

    /** 外側のかっこと条件式の影響を受けずに読む */
    private fun isolated(parse: () -> Unit) {
        val savedParens = openParens
        val savedBrackets = openBrackets
        openParens = 0
        openBrackets = 0
        withMode(Mode.NORMAL, parse)
        openParens = savedParens
        openBrackets = savedBrackets
    }

    /** `${` から対応する `}` までを読む。字句解析が、対応する [TEMPLATE_END] があることを保証している */
    protected fun template(parse: () -> Unit) {
        bump()
        isolated(parse)
        if (!at(TEMPLATE_END)) {
            expected("'}'")
            val garbage = mark()
            var inner = 0
            while (inner > 0 || !at(TEMPLATE_END)) {
                if (at(TEMPLATE_START)) inner++
                if (at(TEMPLATE_END)) inner--
                bump()
            }
            wrap(garbage, SKIPPED)
        }
        bump()
    }

    // ---- エラーから回復する ----

    /**
     * 区切り(`,`、外側のかっこを閉じる字句、セミコロンなど)の手前までを、1 つの節にまとめる。
     * 途中のかっこと文字列は、対応する終わりまでをひとまとまりとして扱う。
     *
     * @param kind 式や型の代わりに読むなら [ERROR]
     * @return 1 つでも字句を読んだか
     */
    protected fun skipGarbage(stopAtComma: Boolean = true, kind: NodeKind = SKIPPED): Boolean {
        if (isSpeculating) throw SpeculationFailed
        val start = mark()
        val open = ArrayDeque<TokenKind>()
        var firm = 0 // open の中の、字句解析が対応を決めている { と文字列の数。その中では止まらない
        while (true) {
            val token = current.kind
            if (token == END_OF_FILE || firm == 0 && isRecoveryPoint(token, open.isEmpty(), stopAtComma)) break
            // ファイルの終わりで補われた終わりの字句は、閉じていない { を飛び越えて、対応する始まりと組にする
            val opener = when (token) {
                TEMPLATE_END -> TEMPLATE_START
                STRING_END -> STRING_START
                else -> null
            }
            if (opener != null && opener !in open) break
            when (token) {
                LEFT_PAREN, LEFT_BRACKET -> open.addLast(token)
                LEFT_BRACE, STRING_START, TEMPLATE_START -> {
                    open.addLast(token)
                    firm++
                }
                RIGHT_PAREN -> closeGroup(open, LEFT_PAREN)
                RIGHT_BRACKET -> closeGroup(open, LEFT_BRACKET)
                RIGHT_BRACE, STRING_END, TEMPLATE_END -> {
                    do { // 閉じ忘れたかっこを捨てながら、対応する始まりまで戻る
                        val closed = open.removeLast()
                        if (closed in FIRM) firm--
                    } while (if (opener != null) closed != opener else closed !in FIRM)
                }
                else -> {}
            }
            bump()
        }
        if (mark() == start) return false
        wrap(start, kind)
        return true
    }

    private fun closeGroup(open: ArrayDeque<TokenKind>, bracket: TokenKind) {
        val index = open.indexOfLast { it == bracket || it in FIRM }
        if (index >= 0 && open[index] == bracket) while (open.size > index) open.removeLast()
    }

    private fun isRecoveryPoint(kind: TokenKind, isOutermost: Boolean, stopAtComma: Boolean): Boolean = when (kind) {
        SEMICOLON, RIGHT_BRACE, TEMPLATE_END, STRING_END -> true
        COMMA -> isOutermost && stopAtComma
        RIGHT_PAREN -> isOutermost && openParens > 0
        RIGHT_BRACKET -> isOutermost && openBrackets > 0
        LEFT_BRACE -> isOutermost && isInCondition
        // かっこを閉じ忘れるとセミコロンが挿入されないので、行頭の宣言やループを手がかりにする
        VAL, VAR, CLASS, INTERFACE, FOR, WHILE, DO -> isAtLineStart()
        FUN -> isFunctionDeclaration() && isAtLineStart()
        else -> false
    }

    /** 今の `fun` が、無名関数ではなく名前のある関数の始まりか。最初の引数リストの直前が名前なら、そうみなす */
    protected fun isFunctionDeclaration(): Boolean {
        if (peek(1) == LESS) return true // 無名関数は型引数を持てない
        for (n in 1..MAX_HEADER) {
            when (peek(n)) {
                LEFT_PAREN -> when (peek(n - 1)) {
                    IDENTIFIER -> return true
                    FUN, DOT, QUESTION_DOT -> return false
                    else -> {} // 型引数の中のかっこ
                }
                SEMICOLON, LEFT_BRACE, RIGHT_BRACE, END_OF_FILE -> return false
                else -> {}
            }
        }
        return false
    }

    /** 残りの字句をファイルの終わりまで読み、1 つの [SKIPPED] にまとめる */
    protected fun skipRest() {
        val start = mark()
        while (!at(END_OF_FILE)) bump()
        if (mark() > start) wrap(start, SKIPPED)
    }

    private companion object {
        /**
         * [nested] の入れ子の上限。1 MB のスタックに余裕を持って収まるように決めた。
         * `(` は、式でも型でも 1 つで 2 使うので、`(` だけなら約 150 重まで読める
         */
        const val MAX_DEPTH = 300

        /** [isFunctionDeclaration] が先読みする字句の数 */
        const val MAX_HEADER = 100

        val OPENING_OF = mapOf(
            RIGHT_PAREN to LEFT_PAREN, RIGHT_BRACKET to LEFT_BRACKET, RIGHT_BRACE to LEFT_BRACE,
            STRING_END to STRING_START, TEMPLATE_END to TEMPLATE_START,
        )

        val OPENING = OPENING_OF.values.toSet()

        val FIRM = setOf(LEFT_BRACE, STRING_START, TEMPLATE_START)
    }
}
