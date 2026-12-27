package garlic.compiler.syntax

/**
 * 識別子に使える文字の判定(仕様書 1.1.2)。Unicode の版は、コンパイラを動かす JDK で決まる(JDK 25 では 16.0)。
 *
 * Java の API は `XID_Start` / `XID_Continue` ではなく `ID_Start` / `ID_Continue` に基づくため、差を補正する。
 * 差は、Unicode 16.0 の DerivedCoreProperties.txt と全コードポイントで比べて求めた。
 */
internal object IdentifierCharacters {
    fun isStart(c: Int): Boolean = when {
        c < 0x80 -> c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code
        else -> Character.isUnicodeIdentifierStart(c) && !isInNeither(c) && !isContinueOnly(c)
    }

    fun isContinue(c: Int): Boolean = when {
        c < 0x80 -> isStart(c) || c in '0'.code..'9'.code || c == '_'.code
        // ZWNJ と ZWJ は XID_Continue だが、Java では「無視できる文字」にも含まれる
        c == 0x200C || c == 0x200D -> true
        else -> Character.isUnicodeIdentifierPart(c) && !Character.isIdentifierIgnorable(c) && !isInNeither(c)
    }

    /** Java では識別子に使えるが、XID_Start でも XID_Continue でもない文字 */
    private fun isInNeither(c: Int): Boolean = when (c) {
        0x037A, 0x2E2F, 0x309B, 0x309C, in 0xFC5E..0xFC63, 0xFDFA, 0xFDFB -> true
        in 0xFE70..0xFE7E -> c % 2 == 0
        else -> false
    }

    /** Java では識別子の先頭に使えるが、XID_Continue でしかない文字 */
    private fun isContinueOnly(c: Int): Boolean = c == 0x0E33 || c == 0x0EB3 || c == 0xFF9E || c == 0xFF9F
}
