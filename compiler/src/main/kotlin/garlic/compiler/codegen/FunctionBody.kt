package garlic.compiler.codegen

import garlic.compiler.check.ArithmeticOperator
import garlic.compiler.check.Expression
import garlic.compiler.check.LocalVariable
import garlic.compiler.check.MainFunction
import garlic.compiler.check.Statement
import garlic.compiler.check.Type
import garlic.compiler.syntax.SourceText
import java.lang.classfile.CodeBuilder
import java.lang.classfile.Label
import java.lang.classfile.TypeKind
import java.lang.constant.ClassDesc
import java.lang.constant.ConstantDescs.CD_String
import java.lang.constant.ConstantDescs.CD_long
import java.lang.constant.ConstantDescs.CD_void
import java.lang.constant.ConstantDescs.INIT_NAME
import java.lang.constant.ConstantDescs.MTD_void
import java.lang.constant.MethodTypeDesc

/** 関数 1 つの本体のバイトコードを、[code] に書く。 */
internal class FunctionBody(private val source: SourceText, private val code: CodeBuilder) {
    /** @property start 最初の代入の直後 */
    private class Slot(val index: Int, val start: Label)

    private val slots = LinkedHashMap<LocalVariable, Slot>()

    /** 最後に行番号の表に書いた行 */
    private var currentLine = 0

    fun write(main: MainFunction) {
        main.statements.forEach(::statement)
        lineNumber(main.end)
        code.return_()
        val end = code.newBoundLabel()
        for ((variable, slot) in slots) {
            // 定数プールに入らない長さの名前は、デバッガに見せない
            if (variable.name.length <= MAX_CHUNK) code.localVariable(slot.index, variable.name, descriptor(variable.type), slot.start, end)
        }
    }

    private fun statement(statement: Statement) {
        lineNumber(statement.start)
        when (statement) {
            is Statement.Assign -> {
                expression(statement.value)
                store(statement.variable)
            }
            is Statement.Println -> {
                code.getstatic(SYSTEM, "out", PRINT_STREAM)
                expression(statement.argument)
                lineNumber(statement.start)
                code.invokevirtual(PRINT_STREAM, "println", MethodTypeDesc.of(CD_void, descriptor(statement.argument.type)))
            }
        }
    }

    /** 式の値をスタックに積む */
    private fun expression(expression: Expression) {
        when (expression) {
            is Expression.Text -> loadString(expression.value)
            is Expression.Int64 -> code.loadConstant(expression.value)
            is Expression.Read -> load(expression.variable)
            is Expression.Arithmetic -> {
                // 左への入れ子はいくらでも深くなるので、再帰しない
                val chain = generateSequence(expression) { it.left as? Expression.Arithmetic }.toList()
                expression(chain.last().left)
                for (operation in chain.asReversed()) {
                    expression(operation.right)
                    lineNumber(operation.operatorStart)
                    arithmetic(operation.operator)
                }
            }
            is Expression.Negate -> {
                val chain = generateSequence(expression) { it.operand as? Expression.Negate }.toList()
                expression(chain.last().operand)
                for (operation in chain.asReversed()) {
                    lineNumber(operation.operatorStart)
                    code.invokestatic(MATH, "negateExact", MethodTypeDesc.of(CD_long, CD_long))
                }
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
        }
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
        code.loadLocal(kind(variable.type), slots.getValue(variable).index)
    }

    /** 変数の場所は、最初の代入で決める */
    private fun store(variable: LocalVariable) {
        val kind = kind(variable.type)
        val slot = slots[variable]
        if (slot != null) {
            code.storeLocal(kind, slot.index)
            return
        }
        val index = code.allocateLocal(kind)
        if (index + kind.slotSize() > MAX_LOCALS) throw MethodTooLargeException()
        code.storeLocal(kind, index)
        slots[variable] = Slot(index, code.newBoundLabel())
    }

    private fun kind(type: Type): TypeKind = TypeKind.from(descriptor(type))

    private fun descriptor(type: Type): ClassDesc = when (type) {
        Type.INT -> CD_long
        Type.STRING -> CD_String
    }

    // ---- 行番号と定数 ----

    /** これから書くコードの行を記録する。行番号の表には 65535 行までしか書けないので、それより後の行は記録しない */
    private fun lineNumber(position: Int) {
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

        val MATH: ClassDesc = ClassDesc.of("java.lang.Math")
        val SYSTEM: ClassDesc = ClassDesc.of("java.lang.System")
        val PRINT_STREAM: ClassDesc = ClassDesc.of("java.io.PrintStream")
        val STRING_BUILDER: ClassDesc = ClassDesc.of("java.lang.StringBuilder")
    }
}
