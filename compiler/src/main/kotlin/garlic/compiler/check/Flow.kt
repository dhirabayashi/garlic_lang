package garlic.compiler.check

import garlic.compiler.syntax.ExpressionSyntax
import java.util.BitSet

/**
 * プログラムのある地点に、どの経路で届くか(6.1.2、6.2.3)。変数は [Local.index] で表す。
 *
 * 届かない地点には経路がないので、どの変数も、読むことも代入することもできる。
 */
internal class Flow private constructor(val isReachable: Boolean, private val assigned: BitSet, private val maybeAssigned: BitSet) {
    constructor() : this(isReachable = true, BitSet(), BitSet())

    /** すべての経路で代入済みか */
    fun isAssigned(local: Local) = !isReachable || assigned[local.index]

    /** 代入済みの経路があるか */
    fun mayBeAssigned(local: Local) = isReachable && maybeAssigned[local.index]

    fun declare(local: Local, isAssigned: Boolean) {
        assigned[local.index] = isAssigned
        maybeAssigned[local.index] = isAssigned
    }

    fun assign(local: Local) = declare(local, isAssigned = true)

    fun copy() = Flow(isReachable, assigned.clone() as BitSet, maybeAssigned.clone() as BitSet)

    /** 2 つの経路が合流した地点。元の 2 つは、もう使わないこと */
    fun merge(other: Flow): Flow {
        if (!isReachable) return other
        if (!other.isReachable) return this
        assigned.and(other.assigned)
        maybeAssigned.or(other.maybeAssigned)
        return this
    }

    companion object {
        fun unreachable() = Flow(isReachable = false, BitSet(), BitSet())
    }
}

/**
 * 宣言されたローカル変数
 *
 * @property variable 型が分からなければ null
 * @property index 関数の中での通し番号
 * @property loopDepth 宣言を囲むループの数
 * @property fixedAs 宣言した所でしか値の決まらない変数(6.4.1)なら、何の変数か。エラーに使う
 */
internal class Local(val isVar: Boolean, val variable: LocalVariable?, val index: Int, val loopDepth: Int, val fixedAs: String? = null) {
    val isParameter get() = fixedAs == PARAMETER

    companion object {
        /** 引数の [fixedAs] */
        const val PARAMETER = "a parameter"
    }
}

/** 名前の有効範囲(6.2.2)。[variables] には、ここで宣言した変数を集める */
internal class Scope(val parent: Scope?, val variables: MutableList<LocalVariable> = mutableListOf()) {
    val locals = HashMap<String, Local>()

    /** ここで宣言した、対応していない関数とクラスの名前 */
    val unknownNames = HashSet<String>()

    /** 対応していない宣言が表す名前かもしれないか */
    fun isUnknown(name: String): Boolean = generateSequence(this) { it.parent }.any { name in it.unknownNames }

    fun find(name: String): Local? = generateSequence(this) { it.parent }.firstNotNullOfOrNull { it.locals[name] }
}

/** 検査中のループ */
internal class OpenLoop(val label: String?) {
    val id = LoopId()

    /** 本体を検査している間だけ true。条件の中の `break` は、外側のループを指す(6.5.3) */
    var isInBody = false

    var breaks = Flow.unreachable()
    var continues = Flow.unreachable()

    /** ループの外で宣言した `val` への代入。前の回の代入が届くなら、誤りになる(6.2.3 の規則 2) */
    val assignments = mutableListOf<Pair<Local, ExpressionSyntax>>()
}
