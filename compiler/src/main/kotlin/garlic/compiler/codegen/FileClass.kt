package garlic.compiler.codegen

import garlic.compiler.check.MainFunction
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

    /** @throws MethodTooLargeException メソッドが、クラスファイルの上限を超えるとき */
    fun build(main: MainFunction): ByteArray = try {
        write(main)
    } catch (e: IllegalArgumentException) {
        // 専用の例外がないので、メッセージで見分ける。ほかの原因なら、コンパイラの誤りとしてそのまま投げる
        val message = e.message.orEmpty()
        val isTooLarge = message.startsWith("Code length") || message.startsWith("Constant pool is too large") || "is not a valid index" in message
        if (!isTooLarge) throw e
        throw MethodTooLargeException()
    }

    private fun write(main: MainFunction): ByteArray = ClassFile.of().build(self) { builder ->
        builder.withVersion(CLASS_FILE_VERSION, 0)
        builder.withFlags(ClassFile.ACC_PUBLIC or ClassFile.ACC_FINAL or ClassFile.ACC_SUPER)
        builder.with(SourceFileAttribute.of(fileName))
        builder.with(RuntimeVisibleAnnotationsAttribute.of(Annotation.of(NULL_MARKED))) // 8.4.8
        builder.withMethodBody("main", MTD_void, PUBLIC_STATIC) { code ->
            FunctionBody(source, code).write(main)
        }
        // プログラムの入口(10.1.3)。ソースにないメソッドなので、synthetic にする
        builder.withMethodBody("main", MethodTypeDesc.of(CD_void, CD_String.arrayType()), PUBLIC_STATIC or ClassFile.ACC_SYNTHETIC) { code ->
            code.invokestatic(self, "main", MTD_void)
            code.return_()
        }
    }

    companion object {
        /** JVM 21 以降で動く形(docs/PLAN.md の決定) */
        const val CLASS_FILE_VERSION = ClassFile.JAVA_21_VERSION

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
