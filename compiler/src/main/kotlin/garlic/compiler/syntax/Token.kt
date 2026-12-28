package garlic.compiler.syntax

/**
 * 字句の種類。[text] は、綴りが 1 通りに決まるものだけが持つ。
 *
 * ソースを完全に復元できるよう、空白・コメント・誤った文字も字句にする。
 * 文字列は 1 つの字句にせず、[STRING_START] から [STRING_END] までの並びにする。
 */
enum class TokenKind(val text: String? = null) {
    // 空白とコメント(isTrivia が true のもの)
    BYTE_ORDER_MARK,
    WHITESPACE,
    NEWLINE,
    LINE_COMMENT,
    BLOCK_COMMENT,

    /** どの字句の始まりにもならない文字。エラーは報告済み */
    INVALID,

    IDENTIFIER,

    /** `outer@`。`@` を含む */
    LABEL,

    /** `break@outer` の `@outer`。`@` を含む */
    LABEL_REFERENCE,

    INT_LITERAL,
    BIGINT_LITERAL,
    FLOAT_LITERAL,
    CHAR_LITERAL,

    /** `"` か `"""` */
    STRING_START,
    STRING_TEXT,
    STRING_ESCAPE,

    /** `$name` の `$`。直後に [IDENTIFIER] か [THIS] が続く */
    TEMPLATE_NAME_PREFIX("$"),

    /** `${`。対応する [TEMPLATE_END] までの間に、式の字句が並ぶ */
    TEMPLATE_START("\${"),

    /** `${` を閉じる `}`。閉じていなければ長さ 0 */
    TEMPLATE_END,

    /** 文字列を閉じる引用符。閉じていなければ長さ 0 */
    STRING_END,

    /** `;`。自動で挿入したものは長さ 0 */
    SEMICOLON,

    /** ファイルの終わり。長さ 0 */
    END_OF_FILE,

    AS("as"),
    BREAK("break"),
    CLASS("class"),
    CONTINUE("continue"),
    DO("do"),
    ELSE("else"),
    FALSE("false"),
    FOR("for"),
    FUN("fun"),
    IF("if"),
    IMPORT("import"),
    IN("in"),
    INTERFACE("interface"),
    IS("is"),
    NULL("null"),
    OBJECT("object"),
    PACKAGE("package"),
    RETURN("return"),
    SUPER("super"),
    THIS("this"),
    TRUE("true"),
    VAL("val"),
    VAR("var"),
    WHEN("when"),
    WHILE("while"),
    CATCH("catch"),
    FINALLY("finally"),
    THROW("throw"),
    TRY("try"),

    PLUS("+"),
    MINUS("-"),
    STAR("*"),
    SLASH("/"),
    PERCENT("%"),
    WRAPPING_PLUS("&+"),
    WRAPPING_MINUS("&-"),
    WRAPPING_STAR("&*"),
    ASSIGN("="),
    PLUS_ASSIGN("+="),
    MINUS_ASSIGN("-="),
    STAR_ASSIGN("*="),
    SLASH_ASSIGN("/="),
    PERCENT_ASSIGN("%="),
    WRAPPING_PLUS_ASSIGN("&+="),
    WRAPPING_MINUS_ASSIGN("&-="),
    WRAPPING_STAR_ASSIGN("&*="),
    PLUS_PLUS("++"),
    MINUS_MINUS("--"),
    EQUAL("=="),
    NOT_EQUAL("!="),
    IDENTICAL("==="),
    NOT_IDENTICAL("!=="),
    LESS("<"),
    LESS_EQUAL("<="),
    GREATER(">"),
    GREATER_EQUAL(">="),
    AND_AND("&&"),
    OR_OR("||"),
    NOT("!"),
    NOT_IN("!in"),
    NOT_IS("!is"),
    NOT_NULL("!!"),
    QUESTION("?"),
    QUESTION_DOT("?."),
    ELVIS("?:"),
    SAFE_AS("as?"),
    DOT("."),
    RANGE(".."),
    RANGE_UNTIL("..<"),
    COLON_COLON("::"),
    COMMA(","),
    COLON(":"),
    ARROW("->"),
    AT("@"),
    UNDERSCORE("_"),
    LEFT_PAREN("("),
    RIGHT_PAREN(")"),
    LEFT_BRACKET("["),
    RIGHT_BRACKET("]"),
    LEFT_BRACE("{"),
    RIGHT_BRACE("}"),
    ;

    /** 空白とコメント。構文には関わらない */
    val isTrivia: Boolean get() = this <= BLOCK_COMMENT

    /** 構文解析が読み飛ばす字句。空白とコメントのほか、報告済みの誤った文字を含む */
    val isSkipped: Boolean get() = this <= INVALID

    val isHardKeyword: Boolean get() = this in AS..TRY

    companion object {
        internal val hardKeywords: Map<String, TokenKind> =
            entries.filter { it.isHardKeyword }.associateBy { it.text!! }

        /** 記号の字句を先頭の文字ごとに分け、長い順に並べたもの(`as?` は綴りが文字で始まるため含めない) */
        internal val operators: Map<Char, List<TokenKind>> =
            entries.filter { it >= PLUS && it != SAFE_AS && it != UNDERSCORE }
                .sortedByDescending { it.text!!.length }
                .groupBy { it.text!![0] }
    }
}

/**
 * 字句 1 つ。範囲は [start] から [end] の直前まで。
 *
 * @property value 字句の表す値。値を持たない種類と、誤りがあって値が決まらない字句では null
 * - [TokenKind.IDENTIFIER]、[TokenKind.LABEL]、[TokenKind.LABEL_REFERENCE]: 名前(`String`。`` ` `` や `@` は含まない)。
 *   `` `data` `` と `data` は同じ値になる。soft keyword かどうかは、元の綴りで判定する(仕様書 2.1 の規則 3)
 * - [TokenKind.INT_LITERAL]、[TokenKind.BIGINT_LITERAL]: `BigInteger`
 * - [TokenKind.FLOAT_LITERAL]: `Double`、接尾辞 `f` があれば `Float`
 * - [TokenKind.CHAR_LITERAL]: `Char`
 * - [TokenKind.STRING_TEXT]、[TokenKind.STRING_ESCAPE]: 文字列に加わる内容(`String`)
 */
data class Token(
    val kind: TokenKind,
    override val start: Int,
    override val end: Int,
    val value: Any? = null,
) : SyntaxElement

/**
 * 字句解析の結果。[tokens] の範囲を順につなぐと、ソース全体になる。
 *
 * @property bracketEnds 閉じ忘れた `(` と `[` が、その前で終わったとみなした宣言かループの開始位置。[UnclosedBrackets] が決める
 */
class LexedSource(
    val source: SourceText, val tokens: List<Token>, val diagnostics: List<Diagnostic>, val bracketEnds: Set<Int> = emptySet(),
) {
    fun textOf(token: Token): String = source.text.substring(token.start, token.end)
}
