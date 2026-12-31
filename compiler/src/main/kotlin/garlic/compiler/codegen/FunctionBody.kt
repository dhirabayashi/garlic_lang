package garlic.compiler.codegen

import garlic.compiler.check.ArithmeticOperator
import garlic.compiler.check.Block
import garlic.compiler.check.CheckedFunction
import garlic.compiler.check.ComparisonOperator
import garlic.compiler.check.Expression
import garlic.compiler.check.Function
import garlic.compiler.check.LocalVariable
import garlic.compiler.check.LoopId
import garlic.compiler.check.Statement
import garlic.compiler.check.Type
import garlic.compiler.syntax.SourceText
import java.lang.classfile.CodeBuilder
import java.lang.classfile.Label
import java.lang.classfile.Opcode
import java.lang.classfile.TypeKind
import java.lang.constant.ClassDesc
import java.lang.constant.ConstantDesc
import java.lang.constant.ConstantDescs
import java.lang.constant.ConstantDescs.CD_Object
import java.lang.constant.ConstantDescs.CD_String
import java.lang.constant.ConstantDescs.CD_boolean
import java.lang.constant.ConstantDescs.CD_int
import java.lang.constant.ConstantDescs.CD_long
import java.lang.constant.ConstantDescs.CD_void
import java.lang.constant.ConstantDescs.INIT_NAME
import java.lang.constant.ConstantDescs.MTD_void
import java.lang.constant.DirectMethodHandleDesc
import java.lang.constant.DynamicCallSiteDesc
import java.lang.constant.MethodTypeDesc

/**
 * 関数 1 つの本体のバイトコードを、[code] に書く。
 *
 * 届かない地点([isReachable] が false)のコードは書かない。
 *
 * @param self 関数のあるクラス
 */
internal class FunctionBody(private val source: SourceText, private val self: ClassDesc, private val code: CodeBuilder, private val function: CheckedFunction) {
    /**
     * @property start コードの並びで、最初の代入の直後。デバッガには、ここから有効範囲の終わりまで変数を見せる。
     * そのため、`if` の片方の分岐で初めて代入した変数は、もう片方の分岐では代入の前でも見え、無関係な値になる
     * @property isNarrowed `Int` の値を、JVM の `int` で持つか
     */
    private class Slot(val index: Int, val end: Int, val start: Label, val isNarrowed: Boolean)

    private val slots = HashMap<LocalVariable, Slot>()

    /** [slots] にある変数。場所を決めた順に並ぶ */
    private val allocated = ArrayList<LocalVariable>()
    private var nextLocal = 0

    private val ranges = IntRanges(function.body)

    /** @property isUsed ここに届くジャンプを書いたか */
    private class Target(val label: Label) {
        var isUsed = false
    }

    /** @property pendingCount ループの始まりでの [pending] の数 */
    private class OpenLoop(val breakTarget: Target, val continueTarget: Target, val pendingCount: Int)

    private val loops = HashMap<LoopId, OpenLoop>()

    /** 後の演算のために、スタックに積んだままにしている値 */
    private val pending = ArrayList<TypeKind>()

    private var isReachable = true

    /** 最後に行番号の表に書いた行 */
    private var currentLine = 0

    fun write() = scope(function.function.parameters) {
        for (parameter in function.function.parameters) allocate(parameter, code.startLabel())
        if (!function.function.isPrivate) checkArguments()
        block(function.body)
        if (isReachable) {
            check(function.returnType == Type.UNIT || function.body.value != null) { "'${function.function.name}' が値を返さずに終わる" }
            function.end?.let(::lineNumber)
            code.return_(resultKind(function.returnType))
        }
    }

    /** Java から null を渡されたら、本体を実行する前に panic する(8.4.9) */
    private fun checkArguments() {
        for (parameter in function.function.parameters) {
            if (kind(parameter.type) != TypeKind.REFERENCE) continue
            lineNumber(function.nameStart)
            load(parameter)
            loadString("The argument for the parameter '${parameter.name}' of the function '${function.function.name}' is null")
            code.invokestatic(OBJECTS, "requireNonNull", MethodTypeDesc.of(CD_Object, CD_Object, CD_String))
            code.pop()
        }
    }

    // ---- 文 ----

    /** ブロックの値があれば、スタックに積む */
    private fun block(block: Block) = scope(block.variables) { contents(block) }

    private fun contents(block: Block) {
        block.statements.forEach(::statement)
        val value = block.value ?: return
        lineNumber(block.valueStart)
        expression(value)
    }

    private fun statement(statement: Statement) {
        if (!isReachable) return
        lineNumber(statement.start)
        when (statement) {
            is Statement.Assign -> assign(statement)
            is Statement.Evaluate -> {
                expression(statement.expression)
                if (isReachable) pop(resultKind(statement.expression.type))
            }
            is Statement.AssignElement -> {
                val element = statement.element
                val isComplete = arrayAndIndex(element) { expression(statement.value) }
                if (!isComplete) return
                // 添字は、値を評価した後に調べる(6.4.2)
                val kind = kind(element.type)
                temporaries {
                    val value = newSlot(kind)
                    code.storeLocal(kind, value)
                    checkIndex(element)
                    code.loadLocal(kind, value)
                }
                code.arrayStore(kind)
            }
            is Statement.UpdateElement -> {
                if (!currentElement(statement.element)) return
                if (statement.element.type == Type.STRING) {
                    whilePending(TypeKind.REFERENCE, TypeKind.INT) { concatenate(statement.operand, statement.operatorStart, isAppending = true) }
                    if (isReachable) code.aastore()
                    return
                }
                whilePending(TypeKind.REFERENCE, TypeKind.INT, TypeKind.LONG) { expression(statement.operand) }
                if (!isReachable) return
                lineNumber(statement.operatorStart)
                arithmetic(statement.operator)
                code.lastore()
            }
            is Statement.Loop -> loop(statement)
            is Statement.ForRange -> forRange(statement)
            is Statement.ForArray -> forArray(statement)
        }
    }

    private fun assign(assignment: Statement.Assign) {
        val variable = assignment.variable
        val isNarrow = ranges.isNarrow(variable)
        val step = if (isNarrow) stepOf(variable, assignment.value) else null
        if (step != null) {
            step(variable, step)
            return
        }
        if (isNarrow) intExpression(assignment.value) else expression(assignment.value)
        if (!isReachable) return
        lineNumber(assignment.start)
        store(variable, isNarrow)
    }

    /** `int` で持つ変数に [amount] を足す。結果も 32 ビットに収まると分かっている */
    private fun step(variable: LocalVariable, amount: Long) {
        val slot = slots.getValue(variable)
        check(slot.isNarrowed)
        if (amount in Short.MIN_VALUE..Short.MAX_VALUE) code.iinc(slot.index, amount.toInt())
        else code.iload(slot.index).loadConstant(amount.toInt()).iadd().istore(slot.index)
    }

    private fun loop(loop: Statement.Loop) {
        val start = Target(code.newLabel())
        val end = Target(code.newLabel())
        bind(start)
        if (loop.isDoWhile) {
            val condition = Target(code.newLabel())
            loops[loop.id] = OpenLoop(end, condition, pending.size)
            scope(loop.body.variables) {
                contents(loop.body)
                bind(condition)
                lineNumber(loop.conditionStart)
                jumpIf(true, loop.condition, start)
            }
        } else {
            loops[loop.id] = OpenLoop(end, start, pending.size)
            lineNumber(loop.conditionStart)
            jumpIf(false, loop.condition, end)
            block(loop.body)
            jump(start)
        }
        bind(end)
    }

    /**
     * 変数は代入できず、ラムダにはまだ対応していないので、変数の場所をそのまま数えるのに使う。
     * 両端が 32 ビットに収まると分かれば、`int` で数える
     */
    private fun forRange(loop: Statement.ForRange) = temporaries {
        val isNarrow = ranges.of(loop.from) != null && ranges.of(loop.to) != null
        val kind = if (isNarrow) TypeKind.INT else TypeKind.LONG
        val bound: (Expression) -> Unit = if (isNarrow) ::intExpression else ::expression
        bound(loop.from)
        whilePending(kind) { bound(loop.to) }
        if (!isReachable) return
        lineNumber(loop.start)
        val last = newSlot(kind)
        code.storeLocal(kind, last)
        scope(listOfNotNull(loop.variable)) {
            val counter = nextLocal
            code.storeLocal(kind, counter)
            if (loop.variable != null) {
                allocate(loop.variable, code.newBoundLabel(), isNarrow)
            } else {
                newSlot(kind)
            }
            val end = Target(code.newLabel())
            fun leaveIf(ifInt: Opcode, ifLong: Opcode) {
                code.loadLocal(kind, counter).loadLocal(kind, last)
                if (!isNarrow) code.lcmp()
                branch(if (isNarrow) ifInt else ifLong, end)
            }
            if (loop.isInclusive) leaveIf(Opcode.IF_ICMPGT, Opcode.IFGT)
            val start = Target(code.newLabel())
            bind(start)
            if (!loop.isInclusive) leaveIf(Opcode.IF_ICMPGE, Opcode.IFGE)
            iteration(loop.id, loop.body, end, loop.start) {
                // 最後の要素が型の最大値でも、次の値を計算せずに終わる(6.5.1)。そのため、足し算はあふれない
                if (loop.isInclusive) leaveIf(Opcode.IF_ICMPEQ, Opcode.IFEQ)
                if (isNarrow) code.iinc(counter, 1) else code.lload(counter).lconst_1().ladd().lstore(counter)
            }
            jump(start)
            bind(end)
        }
    }

    private fun forArray(loop: Statement.ForArray) = temporaries {
        expression(loop.array)
        if (!isReachable) return
        lineNumber(loop.start)
        val array = newSlot(TypeKind.REFERENCE)
        code.astore(array)
        val index = newSlot(TypeKind.INT)
        code.iconst_0().istore(index)
        val end = Target(code.newLabel())
        val start = Target(code.newLabel())
        bind(start)
        code.iload(index).aload(array).arraylength()
        branch(Opcode.IF_ICMPGE, end)
        scope(listOfNotNull(loop.variable)) {
            if (loop.variable != null) {
                code.aload(array).iload(index).arrayLoad(kind(loop.variable.type))
                store(loop.variable)
            }
            iteration(loop.id, loop.body, end, loop.start) { code.iinc(index, 1) }
        }
        jump(start)
        bind(end)
    }

    /** 本体と、次の要素に進むコード [next]。`continue` は [next] に進む */
    private inline fun iteration(id: LoopId, body: Block, end: Target, start: Int, next: () -> Unit) {
        val following = Target(code.newLabel())
        loops[id] = OpenLoop(end, following, pending.size)
        block(body)
        bind(following)
        if (!isReachable) return
        lineNumber(start)
        next()
    }

    // ---- 配列 ----

    /**
     * 配列と添字([indexKind] の値)をスタックに積み、[write] を実行する。
     *
     * @return 終わりに届くか
     */
    private inline fun arrayAndIndex(element: Expression.Element, write: () -> Unit = {}): Boolean {
        expression(element.array)
        val kind = indexKind(element)
        whilePending(TypeKind.REFERENCE) { if (kind == TypeKind.INT) intExpression(element.index) else expression(element.index) }
        if (isReachable) whilePending(TypeKind.REFERENCE, kind) { write() }
        return isReachable
    }

    /** 範囲を調べる前の添字の種類。32 ビットに収まると分かる添字だけを `int` にする */
    private fun indexKind(element: Expression.Element): TypeKind = if (ranges.of(element.index) != null) TypeKind.INT else TypeKind.LONG

    /** [arrayAndIndex] が積んだ添字を、範囲を調べた `int` の添字にする。`long` の添字は、64 ビットのまま調べる(4.8) */
    private fun checkIndex(element: Expression.Element) {
        lineNumber(element.bracketStart)
        if (indexKind(element) == TypeKind.INT) {
            code.swap().dup_x1().arraylength()
            code.invokestatic(OBJECTS, "checkIndex", MethodTypeDesc.of(CD_int, CD_int, CD_int))
            return
        }
        temporaries {
            val index = newSlot(TypeKind.LONG)
            val length = newSlot(TypeKind.INT)
            code.lstore(index).dup().arraylength().istore(length)
            code.lload(index).iload(length).i2l()
            code.invokestatic(OBJECTS, "checkIndex", MethodTypeDesc.of(CD_long, CD_long, CD_long))
            code.l2i()
        }
    }

    /**
     * 後で代入する要素を読む。スタックには、配列、`int` の添字、今の値が順に残る
     *
     * @return 終わりに届くか
     */
    private fun currentElement(element: Expression.Element): Boolean {
        if (!arrayAndIndex(element)) return false
        checkIndex(element)
        code.dup2().arrayLoad(kind(element.type))
        return true
    }

    /** 3.4.4 */
    private fun newArray(array: Expression.NewArray) {
        expression(array.size)
        if (!isReachable) return
        lineNumber(array.start)
        temporaries {
            val size = newSlot(TypeKind.LONG)
            code.lstore(size)
            val isNotNegative = code.newLabel()
            code.lload(size).lconst_0().lcmp().ifge(isNotNegative)
            panicWithSize("java.lang.NegativeArraySizeException", "The array size is negative: ", size)
            code.labelBinding(isNotNegative)
            val fits = code.newLabel()
            code.lload(size).loadConstant(Int.MAX_VALUE.toLong()).lcmp().ifle(fits)
            panicWithSize("java.lang.IllegalArgumentException", "The array size is greater than ${Int.MAX_VALUE}: ", size)
            code.labelBinding(fits)
            code.lload(size).l2i()
        }
        val element = array.type.element
        val kind = kind(element)
        if (kind != TypeKind.REFERENCE) {
            code.newarray(kind)
            return
        }
        check(element == Type.STRING) { "$element のゼロ値は分からない" }
        code.anewarray(CD_String).dup().ldc(code.constantPool().stringEntry(""))
        code.invokestatic(ClassDesc.of("java.util.Arrays"), "fill", MethodTypeDesc.of(CD_void, CD_Object.arrayType(), CD_Object))
    }

    private fun panicWithSize(exception: String, message: String, size: Int) {
        val type = ClassDesc.of(exception)
        code.new_(type).dup().ldc(code.constantPool().stringEntry(message)).lload(size)
        code.invokestatic(CD_String, "valueOf", MethodTypeDesc.of(CD_String, CD_long))
        code.invokevirtual(CD_String, "concat", MethodTypeDesc.of(CD_String, CD_String))
        code.invokespecial(type, INIT_NAME, MethodTypeDesc.of(CD_void, CD_String)).athrow()
    }

    // ---- ジャンプ ----

    private fun jump(target: Target) {
        if (!isReachable) return
        code.goto_(target.label)
        target.isUsed = true
        isReachable = false
    }

    private fun branch(opcode: Opcode, target: Target) {
        code.branch(opcode, target.label)
        target.isUsed = true
    }

    private fun bind(target: Target) {
        code.labelBinding(target.label)
        isReachable = isReachable || target.isUsed
    }

    /** [condition] の値が [expected] なら [target] に飛び、そうでなければ次に進む */
    private fun jumpIf(expected: Boolean, condition: Expression, target: Target) {
        if (!isReachable) return
        when (condition) {
            is Expression.Bool -> if (condition.value == expected) jump(target)
            is Expression.Not -> {
                // 入れ子はいくらでも深くなるので、再帰しない
                val chain = generateSequence(condition) { it.operand as? Expression.Not }.toList()
                jumpIf(if (chain.size % 2 == 0) expected else !expected, chain.last().operand, target)
            }
            is Expression.Logical -> {
                val chain = generateSequence(condition) { left -> (left.left as? Expression.Logical)?.takeIf { it.isAnd == condition.isAnd } }.toList()
                val operands = listOf(chain.last().left) + chain.asReversed().map { it.right }
                if (expected != condition.isAnd) { // 1 つでも expected なら、全体が決まる
                    for (operand in operands) jumpIf(expected, operand, target)
                } else {
                    val next = Target(code.newLabel())
                    for (operand in operands.dropLast(1)) jumpIf(!expected, operand, next)
                    jumpIf(expected, operands.last(), target)
                    bind(next)
                }
            }
            is Expression.Compare -> {
                // a == b == c の左への入れ子はいくらでも深くなるので、再帰しない。途中の結果は次の比較の左の値になるので、スタックに積む
                val chain = generateSequence(condition) { it.left as? Expression.Compare }.toList()
                expression(chain.last().left)
                for (comparison in chain.drop(1).asReversed()) {
                    val whenTrue = Target(code.newLabel())
                    compare(comparison, true, whenTrue)
                    loadJumpResult(whenTrue, ifJumped = true)
                }
                compare(condition, expected, target)
            }
            is Expression.InRange -> inRange(condition, expected, target)
            else -> {
                expression(condition)
                if (isReachable) branch(if (expected) Opcode.IFNE else Opcode.IFEQ, target)
            }
        }
    }

    /** 左の値がスタックにあるときに、右の値と比べ、結果が [expected] なら [target] に飛ぶ */
    private fun compare(comparison: Expression.Compare, expected: Boolean, target: Target) {
        val kind = kind(comparison.left.type)
        whilePending(kind) { expression(comparison.right) }
        if (!isReachable) return
        lineNumber(comparison.operatorStart)
        when (kind) {
            TypeKind.LONG -> code.lcmp()
            TypeKind.REFERENCE -> { // 5.8.1。equals は、等しければ 0 以外を返す
                val owner = if (comparison.left.type == Type.STRING) CD_String else CD_Object // 配列は、同じ配列かどうかを比べる
                code.invokevirtual(owner, "equals", MethodTypeDesc.of(CD_boolean, CD_Object))
                branch(if ((comparison.operator == ComparisonOperator.EQUAL) == expected) Opcode.IFNE else Opcode.IFEQ, target)
                return
            }
            else -> code.ixor() // 等しければ 0
        }
        branch(opcode(comparison.operator, expected), target)
    }

    /** 値が範囲に入っているかどうかが [expected] と同じなら [target] に飛ぶ。空の範囲には、どの値も入らない(5.7.4) */
    private fun inRange(test: Expression.InRange, expected: Boolean, target: Target) = temporaries {
        /** 式の値をスタックに積むコード。後で何度でも積めるように、値を一時変数に入れておく */
        fun evaluate(expression: Expression): () -> Unit {
            expression(expression)
            if (!isReachable) return {}
            val slot = newSlot(TypeKind.LONG)
            code.lstore(slot)
            return { code.lload(slot) }
        }
        // 両端が定数か変数なら、評価しても何も起きないので、比べるときに積む
        val areBoundsSimple = isSimple(test.from) && isSimple(test.to)
        val value = if (areBoundsSimple && isSimple(test.value)) ({ expression(test.value) }) else evaluate(test.value)
        val from = if (areBoundsSimple) ({ expression(test.from) }) else evaluate(test.from)
        val to = if (areBoundsSimple) ({ expression(test.to) }) else evaluate(test.to)
        if (!isReachable) return
        lineNumber(test.operatorStart)
        val outside = if (expected) Target(code.newLabel()) else target
        value()
        from()
        code.lcmp()
        branch(Opcode.IFLT, outside)
        value()
        to()
        code.lcmp()
        if (expected) {
            branch(if (test.isInclusive) Opcode.IFLE else Opcode.IFLT, target)
            bind(outside)
        } else {
            branch(if (test.isInclusive) Opcode.IFGT else Opcode.IFGE, target)
        }
    }

    private fun isSimple(expression: Expression) = expression is Expression.Int64 || expression is Expression.Read

    /** [target] に飛んでいれば [ifJumped] を、そうでなければ逆の値を、スタックに積む */
    private fun loadJumpResult(target: Target, ifJumped: Boolean) {
        val end = Target(code.newLabel())
        if (isReachable) code.loadConstant(if (ifJumped) 0 else 1)
        jump(end)
        bind(target)
        if (isReachable) code.loadConstant(if (ifJumped) 1 else 0)
        bind(end)
    }

    /** 0 と比べた結果が [expected] なら飛ぶ命令 */
    private fun opcode(operator: ComparisonOperator, expected: Boolean): Opcode = when (operator) {
        ComparisonOperator.EQUAL -> if (expected) Opcode.IFEQ else Opcode.IFNE
        ComparisonOperator.NOT_EQUAL -> if (expected) Opcode.IFNE else Opcode.IFEQ
        ComparisonOperator.LESS -> if (expected) Opcode.IFLT else Opcode.IFGE
        ComparisonOperator.LESS_EQUAL -> if (expected) Opcode.IFLE else Opcode.IFGT
        ComparisonOperator.GREATER -> if (expected) Opcode.IFGT else Opcode.IFLE
        ComparisonOperator.GREATER_EQUAL -> if (expected) Opcode.IFGE else Opcode.IFLT
    }

    // ---- 式 ----

    /** スタックに [kinds] の値が残っている間に、[write] を実行する */
    private inline fun whilePending(vararg kinds: TypeKind, write: () -> Unit) {
        pending += kinds
        write()
        repeat(kinds.size) { pending.removeLast() }
    }

    /** 式の値をスタックに積む。値のない式([Type.UNIT] と [Type.NOTHING])なら、何も積まない */
    private fun expression(expression: Expression) {
        if (!isReachable) return
        when (expression) {
            is Expression.Text -> loadString(expression.value)
            is Expression.Int64 -> code.loadConstant(expression.value)
            is Expression.Read -> load(expression.variable)
            is Expression.Arithmetic -> {
                // 左への入れ子はいくらでも深くなるので、再帰しない
                val chain = generateSequence(expression) { it.left as? Expression.Arithmetic }.toList()
                expression(chain.last().left)
                for (operation in chain.asReversed()) {
                    whilePending(TypeKind.LONG) { expression(operation.right) }
                    if (!isReachable) return
                    lineNumber(operation.operatorStart)
                    arithmetic(operation.operator)
                }
            }
            is Expression.Template -> concatenate(expression, expression.start)
            is Expression.Concatenation -> concatenate(expression, expression.operatorStart)
            is Expression.Negate -> {
                val chain = generateSequence(expression) { it.operand as? Expression.Negate }.toList()
                expression(chain.last().operand)
                if (!isReachable) return
                for (operation in chain.asReversed()) {
                    lineNumber(operation.operatorStart)
                    code.invokestatic(MATH, "negateExact", MethodTypeDesc.of(CD_long, CD_long))
                }
            }
            is Expression.Increment if ranges.isNarrow(expression.variable) -> {
                if (!expression.isPrefix) load(expression.variable)
                step(expression.variable, if (expression.operator == ArithmeticOperator.PLUS) 1 else -1)
                if (expression.isPrefix) load(expression.variable)
            }
            is Expression.Increment -> {
                load(expression.variable)
                if (!expression.isPrefix) code.dup2()
                code.loadConstant(1L)
                lineNumber(expression.operatorStart)
                arithmetic(expression.operator)
                if (expression.isPrefix) code.dup2()
                store(expression.variable)
            }
            is Expression.Element -> {
                if (!arrayAndIndex(expression)) return
                checkIndex(expression)
                code.arrayLoad(kind(expression.type))
            }
            is Expression.IncrementElement -> {
                if (!currentElement(expression.element)) return
                // 式の値を、配列と添字の下に写しておく
                if (!expression.isPrefix) code.dup2_x2()
                code.lconst_1()
                lineNumber(expression.operatorStart)
                arithmetic(expression.operator)
                if (expression.isPrefix) code.dup2_x2()
                code.lastore()
            }
            is Expression.Size -> {
                expression(expression.array)
                if (isReachable) code.arraylength().i2l()
            }
            is Expression.NewArray -> newArray(expression)
            is Expression.Bool -> code.loadConstant(if (expression.value) 1 else 0)
            is Expression.Compare, is Expression.InRange, is Expression.Logical, is Expression.Not -> {
                val otherwise = Target(code.newLabel())
                jumpIf(false, expression, otherwise)
                loadJumpResult(otherwise, ifJumped = false)
            }
            is Expression.If -> conditional(expression)
            is Expression.Jump -> {
                val loop = loops.getValue(expression.loop)
                // 行き先では、ループの始まりと同じ数の値だけがスタックにある
                for (kind in pending.drop(loop.pendingCount).asReversed()) pop(kind)
                jump(if (expression.isBreak) loop.breakTarget else loop.continueTarget)
            }
            is Expression.Return -> { // スタックに残っている値は、JVM が捨てる
                expression.value?.let(::expression)
                if (!isReachable) return
                code.return_(resultKind(expression.value?.type ?: Type.UNIT))
                isReachable = false
            }
            is Expression.Call -> {
                arguments(expression)
                if (!isReachable) return
                lineNumber(expression.start)
                code.invokestatic(self, expression.function.name, descriptor(expression.function, expression.type))
            }
            is Expression.Println -> {
                code.getstatic(SYSTEM, "out", PRINT_STREAM)
                whilePending(TypeKind.REFERENCE) { expression(expression.argument) }
                if (!isReachable) return
                lineNumber(expression.start)
                code.invokevirtual(PRINT_STREAM, "println", MethodTypeDesc.of(CD_void, if (expression.argument.type is Type.Array) CD_Object else descriptor(expression.argument.type)))
            }
        }
    }

    /** [IntRanges.of] で 32 ビットに収まると分かった式の値を、`int` でスタックに積む */
    private fun intExpression(expression: Expression) {
        if (!isReachable) return
        when (expression) {
            is Expression.Int64 -> code.loadConstant(expression.value.toInt())
            is Expression.Size -> {
                expression(expression.array)
                if (isReachable) code.arraylength()
            }
            is Expression.Read -> {
                val slot = slots.getValue(expression.variable)
                if (slot.isNarrowed) code.iload(slot.index) else code.lload(slot.index).l2i()
            }
            is Expression.Arithmetic -> {
                intExpression(expression.left)
                whilePending(TypeKind.INT) { intExpression(expression.right) }
                if (!isReachable) return
                when (expression.operator) { // あふれず、0 で割ることもないので、検査しない
                    ArithmeticOperator.PLUS -> code.iadd()
                    ArithmeticOperator.MINUS -> code.isub()
                    ArithmeticOperator.DIVIDE -> code.idiv()
                    ArithmeticOperator.TIMES, ArithmeticOperator.REMAINDER -> error("${expression.operator} の値の範囲は分からない")
                }
            }
            else -> error("値の範囲が分からない式")
        }
    }

    /**
     * [expression] を文字列に変えた値を、スタックに積む(5.3、5.7.2)。
     *
     * 値は、評価するたびに文字列に変える規則だが、今ある型の値の文字列は後から変わらないので、まとめて変える。
     * 中身の変わる値(クラスなど)に対応するときは、次の式を評価する前に変えること
     *
     * @param isAppending スタックにある `String` の後につなぐか
     */
    private fun concatenate(expression: Expression, start: Int, isAppending: Boolean = false) {
        val outerPending = pending.size
        val recipe = StringBuilder() // StringConcatFactory に渡す形。引数の入る所は ARGUMENT で表す
        val types = ArrayList<ClassDesc>()
        fun argument(type: ClassDesc) {
            recipe.append(ARGUMENT)
            types += type
            pending += TypeKind.from(type)
        }
        /** ここまでを 1 つの文字列にして、スタックに積む */
        fun join() {
            lineNumber(start)
            when {
                types.isEmpty() -> loadString(recipe.toString())
                recipe.length > 1 -> {
                    val constant: Any = recipe.toString() // Kotlin の String は、ConstantDesc の部分型とみなされない
                    code.invokedynamic(DynamicCallSiteDesc.of(CONCAT, "makeConcatWithConstants", MethodTypeDesc.of(CD_String, types), constant as ConstantDesc))
                }
                types[0] != CD_String -> code.invokestatic(CD_String, "valueOf", MethodTypeDesc.of(CD_String, types[0]))
            }
            while (pending.size > outerPending) pending.removeLast()
            recipe.clear()
            types.clear()
        }
        if (isAppending) argument(CD_String)
        for (part in partsOf(expression)) {
            val text = (part as? Expression.Text)?.value
            if (text != null && recipe.length + text.length <= MAX_RECIPE && text.none { it == ARGUMENT || it == CONSTANT }) {
                recipe.append(text)
                continue
            }
            if (types.sumOf { TypeKind.from(it).slotSize() } + 2 > MAX_CONCAT_SLOTS) {
                join()
                argument(CD_String)
            }
            if (text != null) loadString(text) else expression(part)
            if (!isReachable) break
            argument(if (text != null) CD_String else if (part.type is Type.Array) CD_Object else descriptor(part.type))
        }
        if (isReachable) join()
        while (pending.size > outerPending) pending.removeLast()
    }

    /** つなぐ値を、評価する順に並べる。続いた定数は、1 つの [Expression.Text] にする。入れ子はいくらでも深くなるので、再帰しない */
    private fun partsOf(expression: Expression): List<Expression> {
        val parts = ArrayList<Expression>()
        val constant = StringBuilder()
        fun endConstant() {
            if (constant.isNotEmpty()) parts += Expression.Text(constant.toString())
            constant.clear()
        }
        val rest = arrayListOf(expression)
        while (rest.isNotEmpty()) {
            when (val next = rest.removeLast()) {
                is Expression.Template -> rest += next.parts.asReversed()
                is Expression.Concatenation -> {
                    rest += next.right
                    rest += next.left
                }
                else -> {
                    val text = constantText(next)
                    if (text != null) {
                        constant.append(text)
                    } else {
                        endConstant()
                        parts += next
                    }
                }
            }
        }
        endConstant()
        return parts
    }

    /** コンパイル時に分かる値なら、文字列に変えたもの */
    private fun constantText(expression: Expression): String? = when (expression) {
        is Expression.Text -> expression.value
        is Expression.Int64 -> expression.value.toString()
        is Expression.Bool -> expression.value.toString()
        else -> null
    }

    /** 引数の値を、関数の引数の順にスタックに積む。評価は、書いた順にする(5.1.1) */
    private fun arguments(call: Expression.Call) {
        val isInOrder = call.parameterIndices.withIndex().all { (i, index) -> i == index }
        if (isInOrder) {
            val outerPending = pending.size
            for (argument in call.arguments) {
                expression(argument)
                if (!isReachable) break
                pending += kind(argument.type)
            }
            while (pending.size > outerPending) pending.removeLast()
            return
        }
        // 書いた順に一時変数に入れてから、並べ直す
        temporaries {
            val values = arrayOfNulls<Pair<TypeKind, Int>>(call.arguments.size)
            for ((argument, index) in call.arguments.zip(call.parameterIndices)) {
                expression(argument)
                if (!isReachable) return
                val kind = kind(argument.type)
                val slot = newSlot(kind)
                code.storeLocal(kind, slot)
                values[index] = kind to slot
            }
            for ((kind, slot) in values.requireNoNulls()) code.loadLocal(kind, slot)
        }
    }

    private fun pop(kind: TypeKind) {
        when (kind.slotSize()) {
            1 -> code.pop()
            2 -> code.pop2()
        }
    }

    private fun conditional(conditional: Expression.If) = scope(conditional.variables) {
        val end = Target(code.newLabel())
        for (branch in conditional.branches) {
            val next = Target(code.newLabel())
            branch.initializer?.let(::statement)
            lineNumber(branch.conditionStart)
            jumpIf(false, branch.condition, next)
            block(branch.body)
            jump(end)
            bind(next)
        }
        conditional.otherwise?.let(::block)
        bind(end)
    }

    /** 4.5.2。あふれたときと、0 で割ったときは ArithmeticException になる(9.2.3) */
    private fun arithmetic(operator: ArithmeticOperator) {
        val method = when (operator) {
            ArithmeticOperator.PLUS -> "addExact"
            ArithmeticOperator.MINUS -> "subtractExact"
            ArithmeticOperator.TIMES -> "multiplyExact"
            ArithmeticOperator.DIVIDE -> "divideExact" // ldiv は、最小値を -1 で割るとあふれる
            ArithmeticOperator.REMAINDER -> {
                code.lrem() // 最小値を -1 で割った余りは 0
                return
            }
        }
        code.invokestatic(MATH, method, MethodTypeDesc.of(CD_long, CD_long, CD_long))
    }

    // ---- ローカル変数 ----

    private fun load(variable: LocalVariable) {
        val slot = slots.getValue(variable)
        if (slot.isNarrowed) code.iload(slot.index).i2l() else code.loadLocal(kind(variable.type), slot.index)
    }

    /** 変数の場所は、最初の代入で決める。[isNarrow] なら、スタックにあるのは `int` */
    private fun store(variable: LocalVariable, isNarrow: Boolean = false) {
        val kind = if (isNarrow) TypeKind.INT else kind(variable.type)
        val slot = slots[variable]
        if (slot != null) {
            check(slot.isNarrowed == isNarrow) { "変数 '${variable.name}' の持ち方が、代入によって違う" }
            code.storeLocal(kind, slot.index)
            return
        }
        code.storeLocal(kind, nextLocal)
        allocate(variable, code.newBoundLabel(), isNarrow)
    }

    /** 次の場所を [variable] のものにする */
    private fun allocate(variable: LocalVariable, start: Label, isNarrowed: Boolean = false) {
        val index = newSlot(if (isNarrowed) TypeKind.INT else kind(variable.type))
        slots[variable] = Slot(index, nextLocal, start, isNarrowed)
        allocated += variable
    }

    private fun newSlot(kind: TypeKind): Int {
        val index = nextLocal
        nextLocal += kind.slotSize()
        if (nextLocal > MAX_LOCALS) throw MethodTooLargeException()
        return index
    }

    /** [allocated] の [from] 番目より後の変数の、場所の終わり。なければ null */
    private fun endOfSlots(from: Int): Int? = allocated.drop(from).maxOfOrNull { slots.getValue(it).end }

    /** [write] の中で [newSlot] が決めた一時変数の場所を、後で空ける。外側の変数に初めて代入していれば、その場所は残す */
    private inline fun temporaries(write: () -> Unit) {
        val outerCount = allocated.size
        val outerNext = nextLocal
        try {
            write()
        } finally { // write の途中で関数から戻ることもある
            nextLocal = endOfSlots(outerCount) ?: outerNext
        }
    }

    /** [write] の後で、[variables] の場所を空ける */
    private inline fun scope(variables: List<LocalVariable>, write: () -> Unit) {
        val outerCount = allocated.size
        val outerNext = nextLocal
        write()
        val inner = allocated.subList(outerCount, allocated.size)
        if (inner.isEmpty()) return
        val end = code.newBoundLabel()
        val ended = variables.toSet()
        for (variable in inner.filter { it in ended }) {
            val slot = slots.remove(variable)!!
            // 定数プールに入らない長さの名前は、デバッガに見せない
            if (!variable.isHidden && variable.name.length <= MAX_CHUNK) {
                code.localVariable(slot.index, variable.name, if (slot.isNarrowed) CD_int else descriptor(variable.type), slot.start, end)
            }
        }
        inner.removeAll(ended)
        // 外側で宣言した変数に、この中で初めて代入していれば、その場所は残す
        nextLocal = endOfSlots(outerCount) ?: outerNext
    }

    private fun kind(type: Type): TypeKind = TypeKind.from(descriptor(type))

    /** 式を実行した後に、スタックにある値。なければ [TypeKind.VOID] */
    private fun resultKind(type: Type): TypeKind = TypeKind.from(resultDescriptor(type))

    // ---- 行番号と定数 ----

    /** これから書くコードの行を記録する。行番号の表には 65535 行までしか書けないので、それより後の行は記録しない */
    private fun lineNumber(position: Int) {
        if (!isReachable) return
        val line = source.lineAt(position)
        if (line == currentLine || line > MAX_LINE) return
        code.lineNumber(line)
        currentLine = line
    }

    /** 文字列の定数は 65535 バイトまでなので、長ければ分けてつなぐ */
    private fun loadString(value: String) {
        if (value.length <= MAX_CHUNK) {
            code.ldc(code.constantPool().stringEntry(value))
            return
        }
        code.new_(STRING_BUILDER).dup().invokespecial(STRING_BUILDER, INIT_NAME, MTD_void)
        for (chunk in value.chunked(MAX_CHUNK)) {
            code.ldc(code.constantPool().stringEntry(chunk))
            code.invokevirtual(STRING_BUILDER, "append", MethodTypeDesc.of(STRING_BUILDER, CD_String))
        }
        code.invokevirtual(STRING_BUILDER, "toString", MethodTypeDesc.of(CD_String))
    }

    private companion object {
        const val MAX_LINE = 65535
        const val MAX_LOCALS = 65535

        /** クラスファイルの中では、UTF-16 の 1 単位が最大で 3 バイトになる */
        const val MAX_CHUNK = 65535 / 3

        /** [StringConcatFactory][java.lang.invoke.StringConcatFactory] の形の中で、引数と定数の入る所を表す文字 */
        const val ARGUMENT = '\u0001'
        const val CONSTANT = '\u0002'

        /** StringConcatFactory が 1 回に受け取る引数の上限。`long` は 2 つ分に数える */
        const val MAX_CONCAT_SLOTS = 200

        /** 形も文字列の定数なので、引数を表す文字の分を残しておく */
        const val MAX_RECIPE = MAX_CHUNK - MAX_CONCAT_SLOTS

        val CONCAT: DirectMethodHandleDesc = ConstantDescs.ofCallsiteBootstrap(
            ClassDesc.of("java.lang.invoke.StringConcatFactory"), "makeConcatWithConstants", ConstantDescs.CD_CallSite, CD_String, CD_Object.arrayType(),
        )
        val OBJECTS: ClassDesc = ClassDesc.of("java.util.Objects")
        val MATH: ClassDesc = ClassDesc.of("java.lang.Math")
        val SYSTEM: ClassDesc = ClassDesc.of("java.lang.System")
        val PRINT_STREAM: ClassDesc = ClassDesc.of("java.io.PrintStream")
        val STRING_BUILDER: ClassDesc = ClassDesc.of("java.lang.StringBuilder")
    }
}

private fun descriptor(type: Type): ClassDesc = when (type) {
    Type.INT -> CD_long
    Type.BOOLEAN -> CD_boolean
    Type.STRING -> CD_String
    is Type.Array -> descriptor(type.element).arrayType()
    Type.UNIT, Type.NOTHING -> throw IllegalArgumentException("$type の値はない")
}

private fun resultDescriptor(type: Type): ClassDesc = if (type == Type.UNIT) CD_void else descriptor(type)

/** 関数の JVM での型(8.4.7) */
internal fun descriptor(function: Function, returnType: Type): MethodTypeDesc =
    MethodTypeDesc.of(resultDescriptor(returnType), function.parameters.map { descriptor(it.type) })
