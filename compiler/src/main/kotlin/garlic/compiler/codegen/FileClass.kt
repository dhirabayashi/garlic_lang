package garlic.compiler.codegen

import garlic.compiler.check.Constant
import garlic.compiler.check.MainFunction
import garlic.compiler.check.PrintlnCall
import garlic.compiler.syntax.SourceText
import java.io.File
import java.lang.classfile.Annotation
import java.lang.classfile.ClassFile
import java.lang.classfile.CodeBuilder
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute
import java.lang.classfile.attribute.SourceFileAttribute
import java.lang.constant.ClassDesc
import java.lang.constant.ConstantDescs.CD_String
import java.lang.constant.ConstantDescs.CD_long
import java.lang.constant.ConstantDescs.CD_void
import java.lang.constant.ConstantDescs.INIT_NAME
import java.lang.constant.ConstantDescs.MTD_void
import java.lang.constant.MethodTypeDesc

/** ファイルクラス(仕様書 8.4.1)のバイトコードを作る。 */
internal class FileClass(private val source: SourceText) {
    private val fileName = File(source.path).name
    val name: String = nameOf(fileName)
    private val self = ClassDesc.of(name)

    /** @throws IllegalArgumentException メソッドのコードが、クラスファイルの上限(65535 バイト)を超えるとき */
    fun build(main: MainFunction): ByteArray = ClassFile.of().build(self) { builder ->
        builder.withVersion(CLASS_FILE_VERSION, 0)
        builder.withFlags(ClassFile.ACC_PUBLIC or ClassFile.ACC_FINAL or ClassFile.ACC_SUPER)
        builder.with(SourceFileAttribute.of(fileName))
        builder.with(RuntimeVisibleAnnotationsAttribute.of(Annotation.of(NULL_MARKED))) // 8.4.8
        builder.withMethodBody("main", MTD_void, PUBLIC_STATIC) { code ->
            main.statements.forEach { println(code, it) }
            lineNumber(code, main.end)
            code.return_()
        }
        // プログラムの入口(10.1.3)。ソースにないメソッドなので、synthetic にする
        builder.withMethodBody("main", MethodTypeDesc.of(CD_void, CD_String.arrayType()), PUBLIC_STATIC or ClassFile.ACC_SYNTHETIC) { code ->
            code.invokestatic(self, "main", MTD_void)
            code.return_()
        }
    }

    private fun println(code: CodeBuilder, call: PrintlnCall) {
        lineNumber(code, call.start)
        code.getstatic(SYSTEM, "out", PRINT_STREAM)
        val type = when (val argument = call.argument) {
            is Constant.Text -> {
                loadString(code, argument.value)
                CD_String
            }
            is Constant.Int64 -> {
                code.loadConstant(argument.value)
                CD_long
            }
        }
        code.invokevirtual(PRINT_STREAM, "println", MethodTypeDesc.of(CD_void, type))
    }

    /** 行番号の表には 65535 行までしか書けないので、それより後の行は記録しない */
    private fun lineNumber(code: CodeBuilder, position: Int) {
        val line = source.lineAt(position)
        if (line <= MAX_LINE) code.lineNumber(line)
    }

    /** 文字列の定数は 65535 バイトまでなので、長ければ分けてつなぐ */
    private fun loadString(code: CodeBuilder, value: String) {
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

    companion object {
        /** JVM 21 以降で動く形(docs/PLAN.md の決定) */
        const val CLASS_FILE_VERSION = ClassFile.JAVA_21_VERSION

        private const val PUBLIC_STATIC = ClassFile.ACC_PUBLIC or ClassFile.ACC_STATIC

        private const val MAX_LINE = 65535

        /** クラスファイルの中では、UTF-16 の 1 単位が最大で 3 バイトになる */
        private const val MAX_CHUNK = 65535 / 3

        private val SYSTEM = ClassDesc.of("java.lang.System")
        private val PRINT_STREAM = ClassDesc.of("java.io.PrintStream")
        private val STRING_BUILDER = ClassDesc.of("java.lang.StringBuilder")
        private val NULL_MARKED = ClassDesc.of("org.jspecify.annotations.NullMarked")

        /** 8.4.1 の規則 1 */
        fun nameOf(fileName: String): String {
            val name = StringBuilder()
            fileName.substringBeforeLast('.').codePoints().forEach { c ->
                if (Character.isJavaIdentifierPart(c)) name.appendCodePoint(c) else name.append('_')
            }
            if (name.isNotEmpty() && !Character.isJavaIdentifierStart(name.codePointAt(0))) name.insert(0, '_')
            if (name.isNotEmpty() && name[0] in 'a'..'z') name[0] = name[0].uppercaseChar()
            return "${name}Garlic"
        }
    }
}
