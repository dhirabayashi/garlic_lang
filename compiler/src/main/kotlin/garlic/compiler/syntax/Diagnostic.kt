package garlic.compiler.syntax

/**
 * コンパイルエラーか警告。範囲は [start] から [end] の直前まで。
 *
 * @property warning 警告の種類。エラーなら null
 */
data class Diagnostic(val start: Int, val end: Int, val message: String, val warning: Warning? = null) {
    val isError get() = warning == null

    /** 利用者に見せる 1 行 */
    fun render(source: SourceText): String {
        val position = "${source.path}:${source.lineAt(start)}:${source.columnAt(start)}"
        return if (isError) "$position: error: $message" else "$position: warning: $message [$warning]"
    }
}

/**
 * 警告の種類。定数の名前が、そのまま利用者に見せる名前になる(仕様書 7.11.1)。
 * Kotlin に同じ意味の警告があれば、同じ名前にする。加えたら docs/WARNINGS.md の表にも同じ順で書く。
 */
enum class Warning {
    NAME_SHADOWING,
    NO_MAIN_FUNCTION,
    UNREACHABLE_CODE,
}
