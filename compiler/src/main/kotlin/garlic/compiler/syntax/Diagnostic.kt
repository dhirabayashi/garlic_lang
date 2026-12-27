package garlic.compiler.syntax

/** コンパイルエラー。範囲は [start] から [end] の直前まで。 */
data class Diagnostic(val start: Int, val end: Int, val message: String)
