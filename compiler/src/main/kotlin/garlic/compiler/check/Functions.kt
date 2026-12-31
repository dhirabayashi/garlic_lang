package garlic.compiler.check

import garlic.compiler.syntax.*
import java.util.TreeSet

/**
 * ファイルのトップレベル関数を集め、本体を検査する。
 *
 * 本体の検査は [BodyChecker] に任せる。戻り値の型を推論する関数は、それを呼び出す本体より先に検査する。
 */
internal class Functions(
    private val tree: SyntaxTree, private val file: SourceFile, private val diagnostics: MutableList<Diagnostic>, private val warnings: MutableList<Diagnostic>,
) {
    /**
     * 呼び出しの候補になる関数
     *
     * @property declaredType 書いてある戻り値の型。推論するなら null
     */
    class Declared(val syntax: FunctionDeclaration, val function: Function, val declaredType: Type?) {
        /** [infer] が始めたか */
        var isInProgress = false

        /** 推論が終わったか。[declaredType] があれば使わない */
        var isChecked = false

        /** 推論するために型を調べた、同じく推論する関数 */
        val dependencies = LinkedHashSet<Declared>()

        /** 検査の後で決まる。誤りがあって決まらなければ null */
        var returnType: Type? = declaredType
        var result: CheckedFunction? = null

        /** 本体の警告。誤りが見つかれば、的外れになりうるので出さない */
        var warnings: List<Diagnostic> = emptyList()
    }

    private val declared = ArrayList<Declared>()
    private val byName = HashMap<String, MutableList<Declared>>()

    /** 対応していない宣言の名前。報告済みなので、呼び出しでは何も報告しない */
    private val unknownNames = HashSet<String>()

    /** 本体を検査している、推論する関数 */
    private var inferring: Declared? = null
    private var hasCycle = false

    fun named(name: String): List<Declared> = byName[name].orEmpty()

    /** [name] が、対応していない宣言や、別のファイルにあるかもしれないか */
    fun isUnknown(name: String): Boolean =
        name in unknownNames || name !in byName && name != "println" && name != "Array" && (file.packageName != null || file.imports.isNotEmpty())

    /** 名前だけを覚える */
    fun addUnknown(name: Token?) {
        (name?.value as String?)?.let(unknownNames::add)
    }

    fun add(syntax: FunctionDeclaration) {
        val name = syntax.name!!
        val signature = signature(syntax)
        if (signature == null) {
            addUnknown(name)
            return
        }
        declared += signature
        val overloads = byName.getOrPut(signature.function.name) { mutableListOf() }
        val types = signature.function.parameters.map { it.type }
        if (overloads.any { other -> other.function.parameters.map { it.type } == types }) { // 7.2.5 の規則 3
            report(name, "The function '${name.value}' is already declared in this file" + if (types.isEmpty()) "" else " with the same parameter types")
        } else {
            overloads += signature
        }
    }

    /** @return 対応していないものがあって、呼び出しも本体も調べられなければ null */
    private fun signature(syntax: FunctionDeclaration): Declared? {
        val name = syntax.name!!
        val before = diagnostics.size
        val modifiers = syntax.modifiers
        modifiers.annotations.forEach { unsupported(it.node, "Annotations are") }
        modifiers.keywords.firstOrNull { it.value == "inline" }?.let { unsupported(it, "Inline functions are") }
        if (syntax.typeParameters.isNotEmpty() || syntax.constraints.isNotEmpty()) { // 引数の型は、型パラメータかもしれないので調べない
            unsupported(name, "Generic functions are")
            return null
        }
        syntax.receiver?.let { unsupported(it.node, "Extension functions are") }
        val types = syntax.parameters.map { parameter ->
            if (parameter!!.modifiers.annotations.isNotEmpty()) unsupported(parameter.node, "Annotations are")
            if (parameter.isVararg) unsupported(parameter.node, "A 'vararg' parameter is")
            if (parameter.default != null) unsupported(parameter.node, "A default value is")
            type(parameter.type!!, isReturnType = false)
        }
        // 戻り値の型によっては、プログラムの入口になる(10.1.1)。入口として呼び出す処理は、まだない
        if (name.value == "main" && types.singleOrNull() == Type.Array(Type.STRING)) unsupported(syntax.parameters[0]!!.type!!.node, "A 'main' with this parameter is")
        val declaredType = syntax.returnType?.let { type(it, isReturnType = true) } ?: if (syntax.body != null) Type.UNIT else null
        if (diagnostics.size > before) return null

        checkModifiers(modifiers.keywords)
        if (!syntax.hasBody) report(syntax.node, "The function '${name.value}' needs a body") // 7.5.1 の規則 4
        val names = HashSet<Any?>()
        for (parameter in syntax.parameters) { // 7.5.1 の規則 1
            val parameterName = parameter!!.name!!
            if (!names.add(parameterName.value)) report(parameterName, "The parameter '${parameterName.value}' is already declared")
        }
        if (types.sumOf { if (it == Type.INT) 2L else 1L } > MAX_PARAMETER_SLOTS) {
            report(name, "The function '${name.value}' has too many parameters for a JVM method")
        }
        if (utf8Length(name.value as String) > MAX_NAME_LENGTH) report(name, "The name of this function is too long for a class file")
        val parameters = syntax.parameters.zip(types) { parameter, type -> LocalVariable(parameter!!.name!!.value as String, type!!) }
        return Declared(syntax, Function(name.value, parameters, isPrivate = modifiers.keywords.any { it.value == "private" }), declaredType)
    }

    /** 7.3 と 7.4。レシーバのないトップレベル関数だけを受け取る */
    private fun checkModifiers(keywords: List<Token>) {
        val seen = HashSet<Any?>()
        var visibility: Token? = null
        for (keyword in keywords) {
            val word = keyword.value
            when {
                !seen.add(word) -> report(keyword, "The modifier '$word' appears more than once")
                word == "infix" || word == "operator" -> report(keyword, "'$word' can be used only on a member or an extension function")
                word != "public" && word != "internal" && word != "private" -> report(keyword, "'$word' cannot be used on a top-level function")
                visibility != null -> report(keyword, "'$word' cannot be used together with '${visibility.value}'")
                else -> visibility = keyword
            }
        }
    }

    /** すべての本体を検査する。誤りのあった関数は、結果に入らない */
    fun checkAll(): CheckedFile {
        // 先に戻り値の型を決めておくと、ほかの本体は 1 回で検査できる
        declared.filter { it.declaredType == null }.forEach(::infer)
        declared.filter { it.declaredType != null }.forEach(::check)
        if (hasCycle) reportCycles()
        val functions = declared.mapNotNull { it.result }
        val main = functions.firstOrNull { it.function.name == "main" && it.function.parameters.isEmpty() && it.returnType == Type.UNIT }
        val others = declared.filter { it.function.name == "main" }
        if (main == null && "main" !in unknownNames && others.isNotEmpty() && others.all { it.returnType != null && it.result != null }) {
            for (other in others) other.warnings += notMainWarning(other)
        }
        addWarnings()
        return CheckedFile(functions, main)
    }

    /** 誤りのない関数の警告だけを加える。循環などの誤りは本体の後で見つかるので、すべての検査の後に呼ぶ */
    private fun addWarnings() {
        val errors = diagnostics.mapTo(TreeSet()) { it.start }
        for (function in declared) {
            val node = function.syntax.node
            val firstError = errors.ceiling(node.start)
            if (firstError == null || firstError >= node.end) warnings += function.warnings
        }
    }

    /** 10.1.1。満たしていない条件も伝える */
    private fun notMainWarning(other: Declared): Diagnostic {
        val name = other.syntax.name!!
        val reasons = listOfNotNull(
            "its parameters must be none, or one of the type Array<String>".takeIf { other.function.parameters.isNotEmpty() },
            "its return type must be Unit or Result<Unit, E>, not ${other.returnType}".takeIf { other.returnType != Type.UNIT },
        )
        return Diagnostic(name.start, name.end, "The program cannot be started with this 'main': ${reasons.joinToString("; ")}", Warning.NO_MAIN_FUNCTION)
    }

    /** 検査中の本体が、まだ推論していない [called] の型を必要とした */
    private class NeedsType(val called: Declared) : RuntimeException(null, null, false, false)

    /**
     * 呼び出しの型。誤りがあって決まらなければ null
     *
     * @throws NeedsType 先に [called] を推論する必要があるとき。[infer] が受け止める
     */
    fun returnType(called: Declared): Type? {
        if (called.declaredType != null) return called.declaredType
        inferring?.let { it.dependencies += called }
        if (called.isChecked) return called.returnType
        if (!called.isInProgress) throw NeedsType(called)
        hasCycle = true
        return null
    }

    /**
     * 戻り値の型を推論する。呼び出しの連鎖はいくらでも長くなるので、再帰しない。
     * 型の分からない関数を呼んでいたら、検査をやめ、その関数を推論してからやり直す。
     */
    private fun infer(target: Declared) {
        if (target.isChecked) return
        val waiting = arrayListOf(target)
        while (waiting.isNotEmpty()) {
            val current = waiting.last()
            current.isInProgress = true
            inferring = current
            val before = diagnostics.size
            try {
                check(current)
                current.isChecked = true
                waiting.removeLast()
            } catch (e: NeedsType) {
                diagnostics.subList(before, diagnostics.size).clear() // やり直すときに、もう一度報告する
                waiting += e.called
            }
        }
        inferring = null
    }

    /** 3.14 の規則 3。循環に入っている関数を、すべて報告する。循環を呼ぶだけの関数は、報告しない */
    private fun reportCycles() {
        val callers = HashMap<Declared, MutableList<Declared>>()
        for (function in declared) for (called in function.dependencies) callers.getOrPut(called) { mutableListOf() } += function
        val isVisited = HashSet<Declared>()
        val group = HashMap<Declared, Declared>()
        // 呼び出しをたどって最後まで調べ終えた順の逆に、呼び出し元の向きへたどると、互いに届く関数の組が分かれる
        val finished = declared.flatMap { reach(it, isVisited) { function -> function.dependencies } }
        isVisited.clear()
        for (root in finished.asReversed()) for (member in reach(root, isVisited) { callers[it].orEmpty() }) group[member] = root
        for (function in declared) {
            if (function.dependencies.none { group[it] === group[function] }) continue
            val name = function.syntax.name!!
            report(name, "The return type of '${name.value}' depends on itself; write the return type")
        }
    }

    /** [start] から届く、まだ [isVisited] にない関数。先を調べ終えた順に並ぶ */
    private inline fun reach(start: Declared, isVisited: MutableSet<Declared>, next: (Declared) -> Collection<Declared>): List<Declared> {
        val finished = ArrayList<Declared>()
        if (!isVisited.add(start)) return finished
        val path = arrayListOf(start to next(start).iterator())
        while (path.isNotEmpty()) {
            val (function, rest) = path.last()
            if (!rest.hasNext()) {
                finished += function
                path.removeLast()
                continue
            }
            val following = rest.next()
            if (isVisited.add(following)) path += following to next(following).iterator()
        }
        return finished
    }

    private fun check(target: Declared) {
        val syntax = target.syntax
        val parameters = syntax.parameters.map { it!!.name!! }.zip(target.function.parameters)
        val bodyWarnings = mutableListOf<Diagnostic>()
        val checker = BodyChecker(tree, this, diagnostics, bodyWarnings, FunctionContext(target.function.name, target.declaredType))
        val before = diagnostics.size
        val body = syntax.body
        val expression = syntax.expression
        val block = if (body != null) checker.check(parameters, body) else checker.check(parameters, expression ?: return)
        if (target.declaredType == null) {
            val type = block?.value?.type
            if (type == Type.NOTHING) unsupported(expression!!.node, "A function whose return type is inferred as Nothing is")
            target.returnType = type.takeUnless { it == Type.NOTHING }
        }
        val returnType = target.returnType
        if (block == null || returnType == null || diagnostics.size > before) return
        target.warnings = bodyWarnings
        val name = syntax.name!!
        target.result = CheckedFunction(target.function, returnType, block, name.start, name.end, end = body?.let { it.node.end - 1 })
    }

    private fun type(type: TypeSyntax, isReturnType: Boolean): Type? {
        val result = builtInType(type)
        if (result == null || result == Type.UNIT && !isReturnType) {
            unsupported(type.node, "This type is")
            return null
        }
        return result
    }

    private fun report(at: SyntaxElement, message: String) {
        diagnostics += Diagnostic(at.start, at.end, message)
    }

    private fun unsupported(at: SyntaxElement, what: String) {
        diagnostics += unsupportedDiagnostic(at, what)
    }

    private companion object {
        /** JVM のメソッドの引数の上限。`Int` は 2 つと数える */
        const val MAX_PARAMETER_SLOTS = 255
        const val MAX_NAME_LENGTH = 65535

        /** クラスファイルの中での長さ */
        fun utf8Length(name: String): Int = name.sumOf { c ->
            val length: Int = if (c in '\u0001'..'\u007F') 1 else if (c <= '\u07FF') 2 else 3
            length
        }
    }
}

/** 検査中の関数。[returnType] は、推論するなら null */
internal class FunctionContext(val name: String, val returnType: Type?)

/** 対応している型なら、それを返す。そうでなければ null */
internal fun builtInType(type: TypeSyntax): Type? {
    if (type is ParenthesizedType) return builtInType(type.type!!)
    val part = (type as? UserType)?.parts?.singleOrNull() ?: return null
    if (part.name?.value == "Array") return part.typeArguments.singleOrNull()?.let(::elementType)?.let { Type.Array(it) }
    if (part.typeArguments.isNotEmpty()) return null
    return when (part.name?.value) {
        "Int" -> Type.INT
        "Boolean" -> Type.BOOLEAN
        "String" -> Type.STRING
        "Unit" -> Type.UNIT
        else -> null
    }
}

/** 対応している配列の要素の型なら、それを返す。そうでなければ null */
internal fun elementType(argument: TypeProjection): Type? {
    if (argument.isStar || argument.variance != null) return null
    return builtInType(argument.type!!).takeIf { it == Type.INT || it == Type.BOOLEAN || it == Type.STRING }
}
