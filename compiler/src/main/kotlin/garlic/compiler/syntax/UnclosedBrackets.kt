package garlic.compiler.syntax

import garlic.compiler.syntax.TokenKind.*

/**
 * `(` と `[` の閉じ忘れを、行頭の宣言とループから見つける。
 *
 * かっこの中では行末にセミコロンが挿入されない(1.5.2)ので、閉じ忘れると、後ろの文や宣言まで読めなくなる。
 * そこで、宣言かループの前でかっこが終わったものとして字句解析をやり直す。すべてのかっこが閉じていれば、何もしない。
 */
internal object UnclosedBrackets {

    /** 字句に分ける。閉じ忘れがあれば、次の宣言かループからセミコロンの挿入を元に戻す */
    fun lex(source: SourceText): LexedSource {
        val lexed = Lexer.lex(source)
        val ends = findEnds(lexed)
        return if (ends.isEmpty()) lexed else Lexer.lex(source, ends)
    }

    /** 閉じ忘れた `(` と `[` が終わったとみなす位置と、そこで終わるかっこの数。位置は、行頭の宣言かループの先頭になる */
    private fun findEnds(lexed: LexedSource): Map<Int, Int> {
        val tokens = lexed.tokens.filter { !it.kind.isSkipped }
        val closings = matchBrackets(tokens)
        if (tokens.indices.none { tokens[it].kind in BRACKETS && closings[it] < 0 }) return emptyMap()

        val openings = IntArray(tokens.size) { -1 }
        for (i in closings.indices) if (closings[i] >= 0) openings[closings[i]] = i
        val lineStarts = lineStarts(lexed)
        var base = 0
        val lookahead = DeclarationLookahead(
            { tokens[minOf(base + it, tokens.size - 1)] },
            lexed::textOf,
            { n -> closings.getOrNull(base + n)?.takeIf { it >= 0 }?.let { it - base } },
        )
        val ends = HashMap<Int, Int>()
        val open = ArrayDeque<Int>()
        for (i in tokens.indices) {
            val kind = tokens[i].kind
            if (tokens[i].start in lineStarts && open.isNotEmpty() && tokens[open.last()].kind in BRACKETS) {
                base = i
                val count = misplacedIn(lookahead, tokens, open, lexed)
                if (count > 0 && isInUnclosed(tokens, open, closings)) {
                    ends[tokens[i].start] = count
                    repeat(count) { open.removeLast() }
                }
            }
            if (kind in OPENING) open.addLast(i)
            if (openings[i] >= 0) while (open.isNotEmpty() && open.last() >= openings[i]) open.removeLast()
        }
        return ends
    }

    /** 前に行末がある字句の開始位置 */
    private fun lineStarts(lexed: LexedSource): Set<Int> {
        val starts = HashSet<Int>()
        var isAtLineStart = false
        for (token in lexed.tokens) {
            if (token.kind.isSkipped) {
                if (hasNewline(token, lexed.source.text)) isAtLineStart = true
            } else if (token.start < token.end) {
                if (isAtLineStart) starts += token.start
                isAtLineStart = false
            }
        }
        return starts
    }

    /** いちばん内側の `{` か最上位から始まるかっこの中に、閉じていないものがあるか。`${ }` の中では、セミコロンに関わらないので false */
    private fun isInUnclosed(tokens: List<Token>, open: List<Int>, closings: IntArray): Boolean {
        var hasUnclosed = false
        for (index in open.asReversed()) {
            if (tokens[index].kind !in BRACKETS) return hasUnclosed && tokens[index].kind == LEFT_BRACE
            if (closings[index] < 0) hasUnclosed = true
        }
        return hasUnclosed
    }

    /**
     * 今の字句から始まる宣言かループを中に書けない、内側のかっこの数。どちらでもなければ 0。
     * `val` と `var` はクラスの引数にも書けるので、その `(` より内側だけを数える。
     */
    private fun misplacedIn(lookahead: DeclarationLookahead, tokens: List<Token>, open: List<Int>, lexed: LexedSource): Int {
        val modifiers = lookahead.modifiers()
        val kind = lookahead.tokenAt(modifiers.end).kind
        val isProperty = kind == VAL || kind == VAR
        val isDeclaration = when (kind) {
            FUN -> lookahead.isNamedFunction(modifiers.end)
            CLASS, INTERFACE, VAL, VAR -> true
            FOR, WHILE, DO -> modifiers.end == 0
            LABEL -> modifiers.end == 0 && lookahead.tokenAt(1).kind in LOOPS
            else -> lookahead.isObjectDeclaration(modifiers.end, modifiers.words) ||
                lookahead.isTypeAlias(modifiers.end) || lookahead.looksLikeSoftKeywordDeclaration(modifiers.end)
        }
        if (!isDeclaration) return 0
        var count = 0
        for (index in open.asReversed()) {
            if (tokens[index].kind !in BRACKETS || isProperty && isClassParameters(tokens, index, lexed)) break
            count++
        }
        return count
    }

    /** `class C<T>(` か `constructor(` の `(` か。その中では `val` を書ける */
    private fun isClassParameters(tokens: List<Token>, bracket: Int, lexed: LexedSource): Boolean {
        if (tokens[bracket].kind != LEFT_PAREN) return false
        var i = bracket - 1
        if (tokens.getOrNull(i)?.kind == GREATER) {
            var depth = 0
            do {
                if (tokens[i].kind == GREATER) depth++ else if (tokens[i].kind == LESS) depth--
                i--
            } while (i >= 0 && depth > 0 && bracket - i < MAX_TYPE_PARAMETERS)
        }
        val name = tokens.getOrNull(i) ?: return false
        if (name.kind != IDENTIFIER) return false
        val before = tokens.getOrNull(i - 1)?.kind
        return before == CLASS || before == INTERFACE || lexed.textOf(name) == "constructor"
    }

    /** [isClassParameters] がさかのぼる字句の数 */
    private const val MAX_TYPE_PARAMETERS = 100

    private val LOOPS = setOf(FOR, WHILE, DO)

    private val BRACKETS = setOf(LEFT_PAREN, LEFT_BRACKET)
}

private val OPENING_OF = mapOf(
    RIGHT_PAREN to LEFT_PAREN, RIGHT_BRACKET to LEFT_BRACKET, RIGHT_BRACE to LEFT_BRACE,
    STRING_END to STRING_START, TEMPLATE_END to TEMPLATE_START,
)

private val OPENING = OPENING_OF.values.toSet()

/** 字句解析が対応を決めている、`{` と文字列の始まり。`)` と `]` は、閉じていないこれらを越えて対応しない */
internal val FIRM_OPENING = setOf(LEFT_BRACE, STRING_START, TEMPLATE_START)

/** 開きかっこと文字列の始まりの、対応する終わりの位置。なければ -1 */
internal fun matchBrackets(tokens: List<Token>): IntArray {
    val result = IntArray(tokens.size) { -1 }
    val open = ArrayDeque<Int>()
    for (i in tokens.indices) {
        val kind = tokens[i].kind
        if (kind in OPENING) open.addLast(i)
        val opening = OPENING_OF[kind] ?: continue
        val index = open.indexOfLast { j ->
            val candidate = tokens[j].kind
            candidate == opening || (kind == RIGHT_PAREN || kind == RIGHT_BRACKET) && candidate in FIRM_OPENING
        }
        if (index < 0 || tokens[open[index]].kind != opening) continue
        result[open[index]] = i
        while (open.size > index) open.removeLast()
    }
    return result
}

/** 空白かコメントの字句に、行末が含まれるか */
internal fun hasNewline(token: Token, text: String): Boolean =
    token.kind == NEWLINE || token.kind == BLOCK_COMMENT && (token.start until token.end).any { newlineLength(text, it) > 0 }
