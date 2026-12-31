package garlic.compiler.codegen

import garlic.compiler.check.CheckedFile
import garlic.compiler.check.CheckedFunction
import garlic.compiler.syntax.SourceText
import java.io.File
import java.lang.classfile.Annotation
import java.lang.classfile.ClassFile
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute
import java.lang.classfile.attribute.SourceFileAttribute
import java.lang.constant.ClassDesc
import java.lang.constant.ConstantDescs.CD_String
import java.lang.constant.ConstantDescs.CD_void
import java.lang.constant.ConstantDescs.MTD_void
import java.lang.constant.MethodTypeDesc

/** コードが 65535 バイトを超えるか、ローカル変数か定数が多すぎる */
internal class MethodTooLargeException : RuntimeException()

/** ファイルクラス(仕様書 8.4.1)のバイトコードを作る。 */
internal class FileClass(private val source: SourceText) {
    private val fileName = File(source.path).name
    val name: String = nameOf(fileName)
    private val self = ClassDesc.of(name)

    /** @throws MethodTooLargeException メソッドかクラスが、クラスファイルの上限を超えるとき */
    fun build(file: CheckedFile): ByteArray = build(file.functions, hasMain = file.main != null)

    /** [build] が失敗したときに、それだけで上限を超える関数を探す。どれも 1 つなら収まるときは、空 */
    fun tooLarge(file: CheckedFile): List<CheckedFunction> = if (file.functions.size >= MAX_METHODS) emptyList() else file.functions.filter {
        try {
            build(listOf(it), hasMain = false)
            false
        } catch (_: MethodTooLargeException) {
            true
        }
    }

    private fun build(functions: List<CheckedFunction>, hasMain: Boolean): ByteArray = try {
        // ClassFile API は、メソッドの数を調べずに、壊れたクラスファイルを作る
        if (functions.size + (if (hasMain) 1 else 0) > MAX_METHODS) throw MethodTooLargeException()
        write(functions, hasMain)
    } catch (e: IllegalArgumentException) {
        // 専用の例外がないので、メッセージで見分ける。ほかの原因なら、コンパイラの誤りとしてそのまま投げる
        val message = e.message.orEmpty()
        val isTooLarge = message.startsWith("Code length") || message.startsWith("Constant pool is too large") || "is not a valid index" in message
        if (!isTooLarge) throw e
        throw MethodTooLargeException()
    }

    private fun write(functions: List<CheckedFunction>, hasMain: Boolean): ByteArray = ClassFile.of().build(self) { builder ->
        builder.withVersion(CLASS_FILE_VERSION, 0)
        builder.withFlags(ClassFile.ACC_PUBLIC or ClassFile.ACC_FINAL or ClassFile.ACC_SUPER)
        builder.with(SourceFileAttribute.of(fileName))
        builder.with(RuntimeVisibleAnnotationsAttribute.of(Annotation.of(NULL_MARKED))) // 8.4.8
        for (function in functions) {
            val visibility = if (function.function.isPrivate) ClassFile.ACC_PRIVATE else ClassFile.ACC_PUBLIC // 8.4.2
            builder.withMethodBody(function.function.name, descriptor(function.function, function.returnType), visibility or ClassFile.ACC_STATIC) { code ->
                FunctionBody(source, self, code, function).write()
            }
        }
        if (!hasMain) return@build
        // プログラムの入口(10.1.3)。ソースにないメソッドなので、synthetic にする
        builder.withMethodBody("main", MethodTypeDesc.of(CD_void, CD_String.arrayType()), PUBLIC_STATIC or ClassFile.ACC_SYNTHETIC) { code ->
            code.invokestatic(self, "main", MTD_void)
            code.return_()
        }
    }

    companion object {
        /** JVM 21 以降で動く形(docs/PLAN.md の決定) */
        const val CLASS_FILE_VERSION = ClassFile.JAVA_21_VERSION

        private const val MAX_METHODS = 65535
        private const val PUBLIC_STATIC = ClassFile.ACC_PUBLIC or ClassFile.ACC_STATIC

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
