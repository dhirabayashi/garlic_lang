package garlic.compiler.check

// 型検査の結果。構文木とは別の木で、バイトコードの出力に必要なことだけを持つ。位置はソースの中の添字。

/** @property main main 関数。なければ null */
class CheckedFile(val main: MainFunction?)

/** @property end 本体の `}` の位置 */
class MainFunction(val statements: List<PrintlnCall>, val end: Int)

class PrintlnCall(val argument: Constant, val start: Int)

sealed interface Constant {
    class Text(val value: String) : Constant
    class Int64(val value: Long) : Constant
}
