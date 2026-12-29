package garlic.compiler.check

// 型検査の結果。構文木とは別の木で、バイトコードの出力に必要なことだけを持つ。位置はソースの中の添字。

/** @property main main 関数。なければ null */
class CheckedFile(val main: MainFunction?)

/** @property end 本体の `}` の位置 */
class MainFunction(val body: Block, val end: Int)

enum class Type(private val text: String) {
    INT("Int"),
    BOOLEAN("Boolean"),
    STRING("String"),

    /** 値を持たないものとして扱う。`Unit` の値を使う式には、まだ対応していない */
    UNIT("Unit"),

    /** 後に続く地点に届かない(6.1.2) */
    NOTHING("Nothing"),
    ;

    override fun toString() = text
}

/** ローカル変数。同じ名前の別の変数もあるので、オブジェクトの同一性で区別する */
class LocalVariable(val name: String, val type: Type)

/** ループの目印。`break` と `continue` の行き先を、オブジェクトの同一性で表す */
class LoopId

/**
 * 名前の有効範囲 1 つになる、文の並び。
 *
 * @property variables ここで宣言した変数
 * @property value ブロックの値になる式。値を使わないか、値がなければ null
 * @property valueStart [value] の位置
 */
class Block(val statements: List<Statement>, val variables: List<LocalVariable>, val value: Expression? = null, val valueStart: Int = 0)

/** @property start 文の始まりの位置 */
sealed interface Statement {
    val start: Int

    /** 代入。初期化子のある宣言と、値を使わない `x++` も、これで表す。初期化子のない宣言は、文として残さない */
    class Assign(val variable: LocalVariable, val value: Expression, override val start: Int) : Statement

    /** 値のない式を実行する。[expression] の型は [Type.UNIT] か [Type.NOTHING] */
    class Evaluate(val expression: Expression, override val start: Int) : Statement

    /**
     * `while` か `do`-`while`
     *
     * @property body `do`-`while` では、[Block.variables] を [condition] でも使える
     */
    class Loop(
        val id: LoopId, val isDoWhile: Boolean, val condition: Expression, val conditionStart: Int, val body: Block, override val start: Int,
    ) : Statement
}

/** 型の決まった式。誤りのあった式は、この木に入らない */
sealed interface Expression {
    val type: Type

    class Text(val value: String) : Expression {
        override val type get() = Type.STRING
    }

    class Int64(val value: Long) : Expression {
        override val type get() = Type.INT
    }

    class Bool(val value: Boolean) : Expression {
        override val type get() = Type.BOOLEAN
    }

    class Read(val variable: LocalVariable) : Expression {
        override val type get() = variable.type
    }

    /** @property operatorStart 演算子の位置。panic したときに、この行を示す */
    class Arithmetic(val operator: ArithmeticOperator, val left: Expression, val right: Expression, val operatorStart: Int) : Expression {
        override val type get() = Type.INT
    }

    class Negate(val operand: Expression, val operatorStart: Int) : Expression {
        override val type get() = Type.INT
    }

    /**
     * 値を使う `++` と `--`
     *
     * @property operator [ArithmeticOperator.PLUS] か [ArithmeticOperator.MINUS]
     * @property isPrefix 値が、変えた後のものか
     */
    class Increment(val variable: LocalVariable, val operator: ArithmeticOperator, val isPrefix: Boolean, val operatorStart: Int) : Expression {
        override val type get() = Type.INT
    }

    /** 左右の型は同じ。大小の比較なら [Type.INT] だけ */
    class Compare(val operator: ComparisonOperator, val left: Expression, val right: Expression, val operatorStart: Int) : Expression {
        override val type get() = Type.BOOLEAN
    }

    /** `&&` か `||` */
    class Logical(val isAnd: Boolean, val left: Expression, val right: Expression) : Expression {
        override val type get() = Type.BOOLEAN
    }

    class Not(val operand: Expression) : Expression {
        override val type get() = Type.BOOLEAN
    }

    /**
     * `if`。`else if` の連鎖は、[branches] に並べる。
     *
     * @property variables 初期化文で宣言した変数
     * @property type 値を使わなければ [Type.UNIT]
     */
    class If(val branches: List<Branch>, val otherwise: Block?, val variables: List<LocalVariable>, override val type: Type) : Expression {
        class Branch(val initializer: Statement?, val condition: Expression, val conditionStart: Int, val body: Block)
    }

    /** `break` か `continue` */
    class Jump(val loop: LoopId, val isBreak: Boolean) : Expression {
        override val type get() = Type.NOTHING
    }

    class Println(val argument: Expression, val start: Int) : Expression {
        override val type get() = Type.UNIT
    }
}

enum class ArithmeticOperator { PLUS, MINUS, TIMES, DIVIDE, REMAINDER }

enum class ComparisonOperator {
    EQUAL, NOT_EQUAL, LESS, LESS_EQUAL, GREATER, GREATER_EQUAL;

    val isEquality get() = this == EQUAL || this == NOT_EQUAL
}
