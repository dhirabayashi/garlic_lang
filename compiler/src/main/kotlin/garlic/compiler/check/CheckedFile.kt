package garlic.compiler.check

// 型検査の結果。構文木とは別の木で、バイトコードの出力に必要なことだけを持つ。位置はソースの中の添字。

/** @property main main 関数。なければ null */
class CheckedFile(val main: MainFunction?)

/** @property end 本体の `}` の位置 */
class MainFunction(val statements: List<Statement>, val end: Int)

enum class Type(private val text: String) {
    INT("Int"),
    STRING("String"),
    ;

    override fun toString() = text
}

/** ローカル変数。同じ名前の別の変数もあるので、オブジェクトの同一性で区別する */
class LocalVariable(val name: String, val type: Type)

/** @property start 文の始まりの位置 */
sealed interface Statement {
    val start: Int

    /** 代入。初期化子のある宣言と、値を使わない `x++` も、これで表す。初期化子のない宣言は、文として残さない */
    class Assign(val variable: LocalVariable, val value: Expression, override val start: Int) : Statement
    class Println(val argument: Expression, override val start: Int) : Statement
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
}

enum class ArithmeticOperator { PLUS, MINUS, TIMES, DIVIDE, REMAINDER }
