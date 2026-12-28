package garlic.compiler.syntax

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/**
 * ソースファイルの中身。位置はすべて [text] の中の UTF-16 の添字で表す。
 *
 * @property isMalformed 元のファイルが UTF-8 として正しくなかったか(報告は [decode] で済んでいる)
 */
class SourceText(val path: String, val text: String, val isMalformed: Boolean = false) {
    private val lineStarts: IntArray = buildList {
        add(0)
        var i = 0
        while (i < text.length) {
            val length = newlineLength(text, i)
            i += maxOf(length, 1)
            if (length > 0) add(i)
        }
    }.toIntArray()

    /** 位置 [offset] のある行の番号(1 始まり) */
    fun lineAt(offset: Int): Int {
        val found = lineStarts.binarySearch(offset)
        return if (found >= 0) found + 1 else -found - 1
    }

    /** 位置 [offset] の、行の中での番号(1 始まり)。エディターに合わせて UTF-16 の単位で数え、先頭の BOM は数えない */
    fun columnAt(offset: Int): Int {
        val line = lineAt(offset)
        val bom = if (line == 1 && offset > 0 && text.startsWith('\uFEFF')) 1 else 0
        return offset - lineStarts[line - 1] - bom + 1
    }

    companion object {
        /**
         * UTF-8 のバイト列を読む。UTF-8 として正しくない場合は、最初の誤りの位置を [diagnostics] に加え、
         * 誤った部分を U+FFFD に置き換えて続ける。
         */
        fun decode(path: String, bytes: ByteArray, diagnostics: MutableList<Diagnostic>): SourceText {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val decoded = CharBuffer.allocate(bytes.size)
            val isMalformed = decoder.decode(ByteBuffer.wrap(bytes), decoded, true).isError
            if (isMalformed) {
                val at = decoded.position()
                diagnostics += Diagnostic(at, at + 1, "The source file is not well-formed UTF-8")
            }
            return SourceText(path, String(bytes, Charsets.UTF_8), isMalformed)
        }
    }
}

/** [at] から始まる行末の長さ。行末でなければ 0 */
internal fun newlineLength(text: String, at: Int): Int = when (text.getOrNull(at)) {
    '\n' -> 1
    '\r' -> if (text.getOrNull(at + 1) == '\n') 2 else 1
    else -> 0
}
