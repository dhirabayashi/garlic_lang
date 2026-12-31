package garlic.compiler.codegen

import garlic.compiler.check.ArithmeticOperator
import garlic.compiler.check.Block
import garlic.compiler.check.ComparisonOperator
import garlic.compiler.check.Expression
import garlic.compiler.check.LocalVariable
import garlic.compiler.check.Statement
import garlic.compiler.check.Type
import kotlin.math.abs

/**
 * 値が 32 ビットに収まると分かる `Int` の式を見分ける。64 ビットの添字は JIT の最適化が効きにくいので、
 * ループの変数と添字を、できるだけ JVM の `int` で扱うために使う(docs/PLAN.md の性能方針)。
 *
 * 変数の範囲は、その変数が持つことのある、すべての値の範囲とする。
 */
internal class IntRanges(body: Block) {
    /** 変数の値の下限と上限のうち、分かったもの。どれも 32 ビットに収まる */
    private val lowerBounds = HashMap<LocalVariable, Long>()
    private val upperBounds = HashMap<LocalVariable, Long>()

    init {
        val uses = VariableUses(body)
        // ほかの変数の範囲が分かると、新しく分かることがある。分かったことだけを使って進めるので、途中でやめても正しい
        var round = 0
        do {
            val known = lowerBounds.size + upperBounds.size
            for (each in uses.inOrder) {
                when (each) {
                    is VariableUses.For -> declare(each.loop)
                    is VariableUses.Changes -> declare(each)
                }
            }
        } while (++round < MAX_ROUNDS && lowerBounds.size + upperBounds.size > known)
    }

    /** 値をいつも `int` で持てるか。`for` の変数と、[VariableUses.Changes] の変数だけが対象 */
    fun isNarrow(variable: LocalVariable) = variable in lowerBounds && variable in upperBounds

    private fun declare(loop: Statement.ForRange) {
        val variable = loop.variable ?: return
        val from = of(loop.from) ?: return
        val to = of(loop.to) ?: return
        val last = if (loop.isInclusive) to.last else to.last - 1
        if (last !in INT) return // 要素がない
        lowerBounds[variable] = from.first
        upperBounds[variable] = last
    }

    /**
     * 足し引きは、どれも、同じ向きの限界を条件に持つ `while` の本体にあり、その `while` との間にほかのループがないとする。
     * すると、同じ足し引きをもう一度実行する前に、必ずその条件を通り、値は限界の内側に戻る。そのため、値は、限界か、
     * 代入した値から、足し算を 1 回ずつした値([total])を超えない。引き算も同じ
     */
    private fun declare(changes: VariableUses.Changes) {
        val variable = changes.variable
        if (isNarrow(variable)) return
        val values = changes.values.map { of(it) ?: return }
        if (values.isEmpty()) return
        val (increases, decreases) = changes.steps.partition { it.amount > 0 }
        val upper = increases.map { it.condition }.distinct().map { upperLimit(variable, it) }
        if (null !in upper) {
            val bound = maxOf(values.maxOf { it.last }, upper.filterNotNull().maxOrNull() ?: Long.MIN_VALUE) + total(increases)
            if (bound in INT) upperBounds[variable] = bound
        }
        val lower = decreases.map { it.condition }.distinct().map { lowerLimit(variable, it) }
        if (null !in lower) {
            val bound = minOf(values.minOf { it.first }, lower.filterNotNull().minOrNull() ?: Long.MAX_VALUE) - total(decreases)
            if (bound in INT) lowerBounds[variable] = bound
        }
    }

    /**
     * [steps] を 1 回ずつ実行したときの、変化の大きさの最大。`if` の分岐は、どれか 1 つだけを数える。分岐の中の足し引きを
     * 2 つの分岐で実行するには、`if` を 2 回通るので、その間に [declare] の条件を通る
     */
    private fun total(steps: List<VariableUses.Step>): Long {
        fun total(steps: List<Pair<VariableUses.Step, List<VariableUses.Branch>>>, depth: Int): Long {
            val (direct, nested) = steps.partition { (_, branches) -> branches.size == depth }
            val conditionals = nested.groupBy { (_, branches) -> branches[depth].conditional }.values
            return direct.sumOf { (step, _) -> abs(step.amount) } +
                conditionals.sumOf { inIf -> inIf.groupBy { (_, branches) -> branches[depth].index }.values.maxOf { total(it, depth + 1) } }
        }
        return total(steps.map { it to generateSequence(it.branch) { branch -> branch.outer }.toList().asReversed() }, 0)
    }

    /** [condition] が true のときの、[variable] の値の上限 */
    private fun upperLimit(variable: LocalVariable, condition: Expression?): Long? = comparisons(condition).mapNotNull { (left, operator, right) ->
        if ((left as? Expression.Read)?.variable !== variable) return@mapNotNull null
        val limit = (right as? Expression.Read)?.let { upperBounds[it.variable] } ?: of(right)?.last ?: return@mapNotNull null
        when (operator) {
            ComparisonOperator.LESS -> limit - 1
            ComparisonOperator.LESS_EQUAL -> limit
            else -> null
        }
    }.minOrNull()

    /** [condition] が true のときの、[variable] の値の下限 */
    private fun lowerLimit(variable: LocalVariable, condition: Expression?): Long? = comparisons(condition).mapNotNull { (left, operator, right) ->
        if ((left as? Expression.Read)?.variable !== variable) return@mapNotNull null
        val limit = (right as? Expression.Read)?.let { lowerBounds[it.variable] } ?: of(right)?.first ?: return@mapNotNull null
        when (operator) {
            ComparisonOperator.GREATER -> limit + 1
            ComparisonOperator.GREATER_EQUAL -> limit
            else -> null
        }
    }.maxOrNull()

    /** [condition] が true なら必ず成り立つ比較。左右を入れ替えた形も含む */
    private fun comparisons(condition: Expression?): List<Triple<Expression, ComparisonOperator, Expression>> {
        val found = ArrayList<Triple<Expression, ComparisonOperator, Expression>>()
        val rest = ArrayDeque(listOfNotNull(condition))
        while (rest.isNotEmpty()) {
            val each = rest.removeLast()
            if (each is Expression.Logical && each.isAnd) {
                rest += each.left
                rest += each.right
            } else if (each is Expression.Compare) {
                found += Triple(each.left, each.operator, each.right)
                val swapped = when (each.operator) {
                    ComparisonOperator.LESS -> ComparisonOperator.GREATER
                    ComparisonOperator.LESS_EQUAL -> ComparisonOperator.GREATER_EQUAL
                    ComparisonOperator.GREATER -> ComparisonOperator.LESS
                    ComparisonOperator.GREATER_EQUAL -> ComparisonOperator.LESS_EQUAL
                    ComparisonOperator.EQUAL, ComparisonOperator.NOT_EQUAL -> each.operator
                }
                found += Triple(each.right, swapped, each.left)
            }
        }
        return found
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
            is Expression.Read -> {
                val variable = expression.variable
                if (isNarrow(variable)) lowerBounds.getValue(variable)..upperBounds.getValue(variable) else variable.fixedValue?.let { of(it, depth - 1) }
            }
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
        const val MAX_ROUNDS = 8
        val INT = Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()
    }
}

/** [variable] に代入した [value] が、`variable` に定数を足し引きした値なら、その定数。引くなら負にする。ほかは null */
internal fun stepOf(variable: LocalVariable, value: Expression): Long? {
    if (value !is Expression.Arithmetic || (value.left as? Expression.Read)?.variable !== variable) return null
    val amount = (value.right as? Expression.Int64)?.value ?: return null
    if (amount !in -Int.MAX_VALUE..Int.MAX_VALUE) return null
    return when (value.operator) {
        ArithmeticOperator.PLUS -> amount
        ArithmeticOperator.MINUS -> -amount
        else -> null
    }
}

/** 関数の本体にある、範囲の `for` と、`Int` の変数への代入を集める */
private class VariableUses(body: Block) {
    sealed interface Use

    class For(val loop: Statement.ForRange) : Use

    /**
     * 初期化子のある `val` のほかの変数への、すべての代入
     *
     * @property values 足し引き([steps])でない代入の値
     */
    class Changes(val variable: LocalVariable) : Use {
        val values = ArrayList<Expression>()
        val steps = ArrayList<Step>()
    }

    /**
     * @property condition すぐ外側のループが `while` で、その本体にあれば、`while` の条件。ほかは null
     * @property branch すぐ外側の `if` の分岐
     */
    class Step(val amount: Long, val condition: Expression?, val branch: Branch?)

    /** `if` か `when` の [index] 番目の分岐。[outer] は、その `if` のある分岐 */
    class Branch(val outer: Branch?, val conditional: Expression.If, val index: Int)

    /** 文や式のある所。中身は [Step] と同じ */
    class Place(val condition: Expression?, val branch: Branch?)

    /** 書いた順に並ぶ */
    val inOrder = ArrayList<Use>()

    private val changes = HashMap<LocalVariable, Changes>()

    /** まだ見ていない文と式。式の入れ子はいくらでも深くなるので、再帰しない。次に見るものが最後にある */
    private val rest = ArrayList<Pending>()

    /** @property node [Statement]、[Expression]、[Block] のどれか */
    private class Pending(val node: Any, val place: Place)

    init {
        rest += Pending(body, Place(condition = null, branch = null))
        while (rest.isNotEmpty()) {
            val next = rest.removeLast()
            when (val node = next.node) {
                is Block -> push(next.place, *node.statements.toTypedArray(), node.value)
                is Statement -> statement(node, next.place)
                is Expression -> expression(node, next.place)
            }
        }
    }

    /** [nodes] を、この順に見る */
    private fun push(place: Place, vararg nodes: Any?) {
        for (node in nodes.reversed()) if (node != null) rest += Pending(node, place)
    }

    private fun statement(statement: Statement, place: Place) {
        when (statement) {
            is Statement.Assign -> {
                val variable = statement.variable
                if (variable.type == Type.INT && variable.fixedValue == null) {
                    val step = stepOf(variable, statement.value)
                    if (step != null) changesOf(variable).steps += Step(step, place.condition, place.branch) else changesOf(variable).values += statement.value
                }
                push(place, statement.value)
            }
            is Statement.AssignElement -> push(place, statement.element, statement.value)
            is Statement.UpdateElement -> push(place, statement.element, statement.operand)
            is Statement.Evaluate -> push(place, statement.expression)
            is Statement.Loop -> {
                push(Place(if (statement.isDoWhile) null else statement.condition, place.branch), statement.body)
                push(Place(condition = null, place.branch), statement.condition)
            }
            is Statement.ForRange -> {
                inOrder += For(statement)
                push(Place(condition = null, place.branch), statement.body)
                push(place, statement.from, statement.to)
            }
            is Statement.ForArray -> {
                push(Place(condition = null, place.branch), statement.body)
                push(place, statement.array)
            }
        }
    }

    private fun expression(expression: Expression, place: Place) {
        when (expression) {
            is Expression.Text, is Expression.Int64, is Expression.Bool, is Expression.Read, is Expression.Jump -> {}
            is Expression.Template -> push(place, *expression.parts.toTypedArray())
            is Expression.Arithmetic -> push(place, expression.left, expression.right)
            is Expression.Concatenation -> push(place, expression.left, expression.right)
            is Expression.Negate -> push(place, expression.operand)
            is Expression.Increment -> {
                val amount = if (expression.operator == ArithmeticOperator.PLUS) 1L else -1L
                changesOf(expression.variable).steps += Step(amount, place.condition, place.branch)
            }
            is Expression.Element -> push(place, expression.array, expression.index)
            is Expression.IncrementElement -> push(place, expression.element)
            is Expression.Size -> push(place, expression.array)
            is Expression.NewArray -> push(place, expression.size)
            is Expression.Compare -> push(place, expression.left, expression.right)
            is Expression.InRange -> push(place, expression.value, expression.from, expression.to)
            is Expression.Logical -> push(place, expression.left, expression.right)
            is Expression.Not -> push(place, expression.operand)
            is Expression.If -> {
                val branches = expression.branches
                expression.otherwise?.let { push(Place(place.condition, Branch(place.branch, expression, branches.size)), it) }
                for ((i, branch) in branches.withIndex().reversed()) {
                    push(Place(place.condition, Branch(place.branch, expression, i)), branch.body)
                    push(place, branch.initializer, branch.condition)
                }
            }
            is Expression.Return -> push(place, expression.value)
            is Expression.Call -> push(place, *expression.arguments.toTypedArray())
            is Expression.Println -> push(place, expression.argument)
        }
    }

    private fun changesOf(variable: LocalVariable) = changes.getOrPut(variable) { Changes(variable).also { inOrder += it } }
}
