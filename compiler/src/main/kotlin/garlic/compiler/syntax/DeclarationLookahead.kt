package garlic.compiler.syntax

import garlic.compiler.syntax.TokenKind.*

/**
 * 字句を消費せずに、宣言の始まりを見分ける。構文解析と [UnclosedBrackets] が共通に使う。
 *
 * @property tokenAt 何個先かから、空白を除いた字句を得る。終わりより先では、いつも [END_OF_FILE] を返すこと
 * @property closing 何個先かの開きかっこに対応する閉じかっこが、何個先か。閉じていなければ null
 * @property isBracketEnd その字句の前で、閉じ忘れたかっこが終わったとみなしたか([LexedSource.bracketEnds])
 */
internal class DeclarationLookahead(
    val tokenAt: (Int) -> Token,
    private val textOf: (Token) -> String,
    private val closing: (Int) -> Int?,
    private val isBracketEnd: (Token) -> Boolean = { false },
) {
    /**
     * 修飾子とアノテーションの並び。
     *
     * @property end 並びの次の字句が、何個先か
     * @property words 並びにある修飾子。まだ対応していないものを含む
     * @property isSplit 修飾子の後で行が終わっているか(2.3 の規則 3 で誤り)
     */
    class Modifiers(val end: Int, val words: List<String>, val isSplit: Boolean) {
        val hasUnsupported: Boolean get() = words.any { it in UNSUPPORTED_MODIFIERS }
    }

    private fun kind(n: Int): TokenKind = tokenAt(n).kind

    private fun isWord(n: Int, word: String): Boolean = kind(n) == IDENTIFIER && textOf(tokenAt(n)) == word

    /** [from] 個先から始まる、修飾子とアノテーションの並び(2.7.6)。なければ空 */
    fun modifiers(from: Int = 0): Modifiers {
        val words = ArrayList<String>()
        var isSplit = false
        var n = from
        repeat(MAX_MODIFIERS) {
            if (kind(n) == AT) {
                n = afterAnnotation(n)
                while (kind(n) == SEMICOLON) n++
                return@repeat
            }
            val word = if (kind(n) == IDENTIFIER) textOf(tokenAt(n)) else return Modifiers(n, words, isSplit)
            if (word !in MODIFIERS && word !in UNSUPPORTED_MODIFIERS) return Modifiers(n, words, isSplit)
            if (words.size == MAX_WORDS) return Modifiers(n, words, isSplit)
            words += word
            n++
            val next = tokenAt(n)
            if (next.kind == SEMICOLON && next.start == next.end) {
                isSplit = true
                n++
            }
        }
        return Modifiers(n, words, isSplit)
    }

    /** `@` の後ろの、名前と引数の次の位置 */
    private fun afterAnnotation(at: Int): Int {
        var n = at + 1
        if (kind(n) == IDENTIFIER && kind(n + 1) == COLON) n += 2 // @file: など
        if (kind(n) == IDENTIFIER) n++
        while (kind(n) == DOT) n += if (kind(n + 1) == IDENTIFIER) 2 else 1
        if (kind(n) != LEFT_PAREN) return n
        closing(n)?.let { return it + 1 }
        // 閉じ忘れた引数は、次の宣言かループの前で終わる
        return (n + 1..n + MAX_HEADER).firstOrNull { isBracketEnd(tokenAt(it)) } ?: n
    }

    /** [n] 個先の `fun` が、無名関数ではなく名前のある関数の始まりか。最初の引数リストの直前が名前なら、そうみなす */
    fun isNamedFunction(n: Int = 0): Boolean {
        if (kind(n + 1) == LESS || kind(n + 1) == INTERFACE) return true // 無名関数は型引数を持てない
        var i = n + 1
        while (i <= n + MAX_HEADER) {
            when (kind(i)) {
                LEFT_PAREN -> when (kind(i - 1)) {
                    IDENTIFIER -> return true
                    FUN -> { // fun (A).f() の、かっこで囲んだレシーバ
                        i = closing(i) ?: return false
                        if (kind(i + 1) !in AFTER_RECEIVER) return false
                    }
                    DOT, QUESTION_DOT -> return false
                    else -> {} // 型引数の中のかっこ
                }
                SEMICOLON, LEFT_BRACE, RIGHT_BRACE, END_OF_FILE -> return false
                else -> {}
            }
            i++
        }
        return false
    }

    /** [n] 個先が、まだ対応していない `object` の宣言の始まりか。`object : T { }` は式 */
    fun isObjectDeclaration(n: Int, words: List<String>): Boolean =
        kind(n) == OBJECT && (kind(n + 1) == IDENTIFIER || "companion" in words)

    /** [n] 個先から、`test "..."` か、クラスの中の `init { }` か `constructor(...)` が始まりそうか */
    fun looksLikeSoftKeywordDeclaration(n: Int): Boolean =
        isWord(n, "test") && kind(n + 1) == STRING_START ||
            isWord(n, "init") && kind(n + 1) == LEFT_BRACE ||
            isWord(n, "constructor") && kind(n + 1) == LEFT_PAREN

    fun isTypeAlias(n: Int): Boolean =
        isWord(n, "typealias") && kind(n + 1) == IDENTIFIER && (kind(n + 2) == ASSIGN || kind(n + 2) == LESS)

    companion object {
        val MODIFIERS = setOf(
            "abstract", "const", "data", "enum", "infix", "inline", "internal", "open", "operator", "override",
            "private", "protected", "public", "sealed",
        )

        /** Garlic にない、またはまだ対応していない修飾子(2.9)と、その案内 */
        val UNSUPPORTED_MODIFIERS = mapOf(
            "annotation" to "Annotation classes are not yet supported; declare the annotation in Java",
            "companion" to "Companion objects are not yet supported",
            "crossinline" to "'crossinline' is not yet supported",
            "final" to "'final' is not yet supported; classes and members are final unless they are 'open'",
            "inner" to "Inner classes are not yet supported; pass the outer object to the constructor of a nested class",
            "lateinit" to "'lateinit' is not yet supported; use a nullable type or an initializer",
            "noinline" to "'noinline' is not yet supported",
            "suspend" to "Garlic does not support 'suspend', because it has no coroutines",
            "tailrec" to "'tailrec' is not yet supported; use a loop",
            "value" to "Value classes are not yet supported; use a data class",
        )

        /** [isNamedFunction] と [afterAnnotation] が先読みする字句の数 */
        private const val MAX_HEADER = 100

        /** 先読みする修飾子とアノテーションの数。`@A` だけの行が並んでも遅くならないように決めた */
        private const val MAX_MODIFIERS = 1000

        /** 先読みする修飾子の数。同じ修飾子は 2 回書けないので、正しいコードでは超えない */
        private const val MAX_WORDS = 50

        private val AFTER_RECEIVER = setOf(DOT, QUESTION_DOT, QUESTION)
    }
}
