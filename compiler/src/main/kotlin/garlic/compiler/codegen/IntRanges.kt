package garlic.compiler.codegen

import garlic.compiler.check.ArithmeticOperator
import garlic.compiler.check.Expression
import garlic.compiler.check.LocalVariable

/**
 * 値が 32 ビットに収まると分かる `Int` の式を見分ける。64 ビットの添字は JIT の最適化が効きにくいので、
 * `for` の変数と添字を、できるだけ JVM の `int` で扱うために使う(docs/PLAN.md の性能方針)。
 */
internal class IntRanges {
    private val loopVariables = HashMap<LocalVariable, LongRange>()

    /** `for` の変数の値の範囲を決める。[from] と [to] は、両端の式の [of] の結果 */
    fun declare(variable: LocalVariable, from: LongRange, to: LongRange, isInclusive: Boolean) {
        loopVariables[variable] = from.first..(if (isInclusive) to.last else to.last - 1)
    }

    /**
     * [expression] の値の範囲。null でなければ、途中の値も含めてすべて 32 ビットに収まるので、
     * `int` で計算しても、結果は同じで、あふれない。
     *
     * @param depth 調べる深さ。長い式や、`val` をいくつもたどる式に時間をかけないため、限りを付ける
     */
    fun of(expression: Expression, depth: Int = MAX_DEPTH): LongRange? {
        if (depth == 0) return null
        val range = when (expression) {
            is Expression.Int64 -> expression.value..expression.value
            is Expression.Size -> 0L..Int.MAX_VALUE
            is Expression.Read -> loopVariables[expression.variable] ?: expression.variable.fixedValue?.let { of(it, depth - 1) }
            is Expression.Arithmetic -> arithmetic(expression, depth)
            else -> null
        } ?: return null
        return range.takeIf { it.first in INT && it.last in INT }
    }

    private fun arithmetic(expression: Expression.Arithmetic, depth: Int): LongRange? {
        val left = of(expression.left, depth - 1) ?: return null
        val right = of(expression.right, depth - 1) ?: return null
        return when (expression.operator) { // 両端は 32 ビットなので、Long の計算はあふれない
            ArithmeticOperator.PLUS -> left.first + right.first..left.last + right.last
            ArithmeticOperator.MINUS -> left.first - right.last..left.last - right.first
            // 正の定数で割るときだけ。0 で割る panic と、最小値を -1 で割るあふれは起きない
            ArithmeticOperator.DIVIDE -> if (right.first == right.last && right.first > 0) left.first / right.first..left.last / right.first else null
            ArithmeticOperator.TIMES, ArithmeticOperator.REMAINDER -> null
        }
    }

    private companion object {
        const val MAX_DEPTH = 8
        val INT = Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()
    }
}
