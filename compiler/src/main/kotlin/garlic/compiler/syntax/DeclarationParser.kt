package garlic.compiler.syntax

import garlic.compiler.syntax.NodeKind.*
import garlic.compiler.syntax.TokenKind.*

/** 宣言(仕様書 2.3、2.4)と、宣言の始まりの見分け(2.7.6)。式と文は [Parser] にある。 */
internal abstract class DeclarationParser(lexed: LexedSource) : TypeParser(lexed) {

    /** 宣言の場所。書ける宣言が変わる */
    protected enum class Scope { TOP_LEVEL, CLASS_BODY, BLOCK }

    protected abstract fun expression()
    protected abstract fun block()
    protected abstract fun valueArguments()
    protected abstract fun stringLiteral()
    protected abstract fun localVariable(start: Int)
    protected abstract fun canBeginExpression(): Boolean
    protected abstract fun separatedList(what: String, canBegin: () -> Boolean, item: () -> Unit)

    // ---- 宣言の始まり ----

    /**
     * 今の字句から始まる宣言を読む。
     *
     * @return 宣言があったか。なければ何も読まない
     */
    protected fun declaration(scope: Scope): Boolean {
        val modifiers = lookahead.modifiers()
        if (!isDeclaration(scope, modifiers)) return false
        val start = mark()
        modifiers(modifiers)
        when (current.kind) {
            FUN -> if (peek(1) == INTERFACE) {
                reportCurrent("'fun interface' is not yet supported; Garlic converts lambdas only to functional interfaces of Java")
                single(SKIPPED)
                classDeclaration(start, scope, isEnum = false)
            } else {
                functionDeclaration(start)
            }
            VAL, VAR -> if (scope == Scope.BLOCK) localVariable(start) else propertyDeclaration(start)
            CLASS, INTERFACE -> classDeclaration(start, scope, isEnum = "enum" in modifiers.words)
            OBJECT -> unsupported(start, if ("companion" in modifiers.words) null else "Object declarations are not yet supported")
            else -> when (textOf(current)) {
                "constructor" -> secondaryConstructor(start)
                "init" -> initializer(start, modifiers)
                "test" -> testDeclaration(start, scope, modifiers)
                else -> unsupported(start, "Type aliases are not yet supported")
            }
        }
        return true
    }

    private fun isDeclaration(scope: Scope, modifiers: DeclarationLookahead.Modifiers): Boolean {
        val n = modifiers.end
        return when (peek(n)) {
            // value や final は仕様書にない修飾子なので、value data fun(x) { } は中置の呼び出しとして読む
            FUN -> !(scope == Scope.BLOCK && modifiers.hasUnsupported) || lookahead.isNamedFunction(n)
            CLASS, INTERFACE -> true
            // ローカル変数に付く修飾子はないので、名前だけの行の後の val は、修飾子の付いた宣言とはみなさない
            VAL, VAR -> !(scope == Scope.BLOCK && modifiers.isSplit)
            OBJECT -> lookahead.isObjectDeclaration(n, modifiers.words)
            IDENTIFIER -> when (textOf(peekToken(n))) {
                "constructor" -> scope == Scope.CLASS_BODY
                "init" -> scope == Scope.CLASS_BODY &&
                    (peek(n + 1) == LEFT_BRACE || peek(n + 1) == SEMICOLON && peek(n + 2) == LEFT_BRACE)
                // ブロックの中の data test "x" は中置の呼び出し(2.7.6)
                "test" -> peek(n + 1) == STRING_START && (scope != Scope.BLOCK || n == 0)
                else -> lookahead.isTypeAlias(n)
            }
            else -> false
        }
    }

    /** まだ対応していない宣言を読み飛ばす。[message] が null なら、修飾子の場所で報告済み */
    private fun unsupported(start: Int, message: String?) {
        message?.let(::reportCurrent)
        if (!at(END_OF_FILE)) bump()
        skipGarbage(stopAtComma = false)
        wrap(start, ERROR)
    }

    /** 宣言でないものを、[message] で報告して読み飛ばす。中の誤りは報告しない */
    protected fun misplaced(message: String) {
        val start = mark()
        reportCurrent(message)
        if (!skipGarbage(stopAtComma = false)) { // 行頭の for など
            bump()
            skipGarbage(stopAtComma = false)
        }
        wrap(start, ERROR)
    }

    /** 先頭の修飾子とアノテーションの後に、宣言が続かないことを報告する */
    protected fun modifiersWithoutDeclaration(message: String) {
        val start = mark()
        val modifiers = lookahead.modifiers()
        val end = peekToken(modifiers.end)
        reportCurrent(message)
        while (current !== end && !at(END_OF_FILE)) bump()
        skipGarbage(stopAtComma = false)
        wrap(start, ERROR)
    }

    // ---- 修飾子とアノテーション(2.3) ----

    /** [modifiers] の範囲を読む。空なら、節を作らない */
    private fun modifiers(modifiers: DeclarationLookahead.Modifiers) {
        if (modifiers.end == 0) return
        val start = mark()
        val end = peekToken(modifiers.end)
        while (current !== end && current.start <= end.start && !at(END_OF_FILE)) {
            when {
                at(AT) -> annotation()
                at(SEMICOLON) -> bump()
                else -> {
                    val word = textOf(current)
                    val message = DeclarationLookahead.UNSUPPORTED_MODIFIERS[word]
                    val next = peekToken(1)
                    if (next.kind == SEMICOLON) {
                        report(current.start, peekToken(2).end, "'$word' must be on the same line as the declaration it modifies")
                    } else {
                        message?.let(::reportCurrent)
                    }
                    if (message == null) bump() else single(SKIPPED)
                }
            }
        }
        wrap(start, MODIFIERS)
    }

    private fun annotation(isFileAnnotation: Boolean = false) {
        val start = mark()
        bump()
        if (isAtLineStart() || current.start != previousEnd) {
            if (at(IDENTIFIER)) reportCurrent("There must be no whitespace between '@' and the name of the annotation")
        }
        if (at(IDENTIFIER) && peek(1) == COLON) {
            when {
                isFileAnnotation -> {
                    if (peekToken(1).start != current.end) reportCurrent("There must be no whitespace in '@file:'")
                    bump()
                    bump()
                }
                else -> {
                    val target = textOf(current)
                    reportCurrent(
                        if (target == "file") "File annotations must come before the package header, the imports, and the declarations"
                        else "Annotation targets such as '@$target:' are not yet supported"
                    )
                    val skipped = mark()
                    bump()
                    bump()
                    wrap(skipped, SKIPPED)
                }
            }
        }
        annotationName()
        if (at(LEFT_PAREN)) valueArguments()
        wrap(start, if (isFileAnnotation) FILE_ANNOTATION else ANNOTATION)
    }

    /** 名前がなければ、次の字句は読まない。`@` の後の `class` などが、宣言の始まりかもしれないため */
    private fun annotationName() {
        val start = mark()
        do {
            if (at(IDENTIFIER)) {
                bump()
            } else {
                expected("the name of an annotation")
                missing()
            }
        } while (eat(DOT))
        wrap(start, QUALIFIED_NAME)
    }

    private fun atFileAnnotation(): Boolean =
        at(AT) && peek(1) == IDENTIFIER && textOf(peekToken(1)) == "file" && peek(2) == COLON

    protected fun fileAnnotations() {
        while (true) {
            while (eat(SEMICOLON)) { /* 空の並び */ }
            if (!atFileAnnotation()) return
            annotation(isFileAnnotation = true)
        }
    }

    /** 式の前のアノテーション。まだ対応していない */
    protected fun annotationsBeforeExpression(isStatement: Boolean) {
        reportCurrent("Annotations on expressions are not yet supported")
        while (at(AT)) {
            annotation()
            while (at(SEMICOLON) && isStatement) bump() // 次の行の文に付けたとみなす
        }
    }

    protected fun qualifiedName(what: String) {
        val start = mark()
        name(what)
        while (at(DOT) && peek(1) != STAR) { // import a.*
            bump()
            nameAfterDot()
        }
        wrap(start, QUALIFIED_NAME)
    }

    /** 次の行の [kind] を、報告したうえでヘッダの続きとして読めるようにする。[kind] から始まる宣言や文はないこと */
    private fun joinNextLine(kind: TokenKind) {
        if (!at(SEMICOLON) || current.start != current.end || peek(1) != kind) return
        bump()
        reportCurrent("'${kind.text}' must be on the same line as the end of the header")
    }

    // ---- 関数(2.4.1、2.4.2) ----

    private fun functionDeclaration(start: Int) {
        bump()
        if (at(LESS)) typeParameters()
        receiverAndName("a function name")
        misplacedTypeParameters("fun <T> f(...)")
        if (at(LEFT_PAREN)) {
            functionParameters()
        } else {
            expected("'('")
            missing()
        }
        joinNextLine(COLON)
        if (eat(COLON)) type()
        typeConstraints()
        functionBody()
        wrap(start, FUNCTION_DECLARATION)
    }

    /** `fun f<T>()` のように、名前の後に書いた型引数の宣言 */
    private fun misplacedTypeParameters(example: String) {
        if (!at(LESS)) return
        reportCurrent("Type parameters must come before the name: $example")
        val start = mark()
        typeParameters()
        wrap(start, SKIPPED)
    }

    /** @return 本体があったか */
    private fun functionBody(): Boolean {
        joinNextLine(ASSIGN)
        if (eat(ASSIGN)) {
            expression()
            return true
        }
        return blockBody()
    }

    private fun blockBody(): Boolean {
        joinNextLine(LEFT_BRACE)
        if (!at(LEFT_BRACE)) return false
        block()
        return true
    }

    protected fun functionParameters() {
        val start = mark()
        bracketed(LEFT_PAREN, RIGHT_PAREN) {
            commaList(RIGHT_PAREN, "a parameter", { canBeginParameter() && !isAfterUnclosedBracket() }) {
                val parameter = mark()
                parameterModifiers(isClassParameter = false)
                if (at(VAL) || at(VAR)) {
                    reportCurrent("Remove '${textOf(current)}': only the parameters of a primary constructor can declare properties")
                    single(SKIPPED)
                }
                parameterNameAndType()
                if (eat(ASSIGN)) expression()
                wrap(parameter, FUNCTION_PARAMETER)
            }
        }
        wrap(start, FUNCTION_PARAMETERS)
    }

    /** `in: Int` のようにキーワードを名前にした誤りも、案内を出すために読む */
    private fun canBeginParameter(): Boolean = at(IDENTIFIER) || at(AT) || at(VAL) || at(VAR) ||
        (current.kind.isHardKeyword || at(UNDERSCORE)) && peek(1) == COLON

    private fun parameterNameAndType() {
        name("a parameter name")
        if (eat(COLON)) {
            type()
        } else {
            expected("':' and a type")
            if (canBeginType() && !isAtLineStart()) type() else missing() // x Int
        }
    }

    /** 引数の修飾子とアノテーション。`data: Int` の `data` は名前(2.7.6) */
    private fun parameterModifiers(isClassParameter: Boolean) {
        val start = mark()
        var hasVararg = false
        while (true) {
            if (at(AT)) {
                if (hasVararg && isClassParameter) reportCurrent("Annotations must come before 'vararg'")
                annotation()
                continue
            }
            if (!at(IDENTIFIER) || peek(1) !in AFTER_PARAMETER_MODIFIER) break
            val word = textOf(current)
            val message = DeclarationLookahead.UNSUPPORTED_MODIFIERS[word]
            when {
                word == "vararg" -> {
                    if (hasVararg && isClassParameter) reportCurrent("'vararg' can be written only once")
                    hasVararg = true
                    bump()
                }
                message != null -> {
                    reportCurrent(message)
                    single(SKIPPED)
                }
                word !in DeclarationLookahead.MODIFIERS -> break
                isClassParameter -> {
                    if (hasVararg) reportCurrent("'$word' must come before 'vararg'")
                    bump()
                }
                else -> {
                    reportCurrent("'$word' is not permitted on a function parameter")
                    single(SKIPPED)
                }
            }
        }
        if (mark() > start) wrap(start, MODIFIERS)
    }

    private fun typeParameters() {
        val start = mark()
        bump()
        commaList(GREATER, "a type parameter", { at(IDENTIFIER) || at(IN) || at(AT) }, canSkip = false, ::typeParameter)
        closeAngle()
        wrap(start, TYPE_PARAMETERS)
    }

    private fun typeParameter() {
        val start = mark()
        while (true) {
            when {
                at(AT) -> {
                    annotation()
                    while (eat(SEMICOLON)) { /* アノテーションの後の改行(2.4.2) */ }
                }
                at(IN) -> bump()
                (atSoftKeyword("out") || atSoftKeyword("reified")) && peek(1) in AFTER_TYPE_PARAMETER_MODIFIER -> bump()
                else -> break
            }
        }
        if (mark() > start) wrap(start, MODIFIERS)
        name("the name of a type parameter")
        if (eat(COLON)) type()
        wrap(start, TYPE_PARAMETER)
    }

    private fun typeConstraints() {
        if (at(SEMICOLON) && current.start == current.end && isWhere(1) && peek(2) == IDENTIFIER && peek(3) == COLON) {
            bump()
            reportCurrent("'where' must be on the same line as the end of the header")
        }
        if (!isWhere(0)) return
        val start = mark()
        bump()
        do {
            val constraint = mark()
            name("the name of a type parameter")
            if (eat(COLON)) {
                type()
            } else {
                expected("':' and a type")
                missing()
            }
            wrap(constraint, TYPE_CONSTRAINT)
        } while (eat(COMMA))
        wrap(start, TYPE_CONSTRAINTS)
    }

    private fun isWhere(n: Int) = peek(n) == IDENTIFIER && textOf(peekToken(n)) == "where"

    // ---- プロパティ(2.4.3) ----

    private fun propertyDeclaration(start: Int) {
        bump()
        if (at(LESS)) typeParameters()
        if (at(LEFT_PAREN) && !hasParenthesizedReceiver()) {
            reportCurrent("A destructuring declaration can be used only in a block, in 'for', or as a lambda parameter")
            skipGarbage(kind = ERROR, stopAtComma = false)
            wrap(start, ERROR)
            return
        }
        receiverAndName("a property name")
        misplacedTypeParameters("val <T> List<T>.x")
        if (eat(COLON)) type()
        typeConstraints()
        delegation()
        joinNextLine(ASSIGN)
        val hasInitializer = eat(ASSIGN)
        if (hasInitializer) expression()
        accessors(hasInitializer)
        wrap(start, PROPERTY_DECLARATION)
    }

    /** `val x by lazy { }` */
    protected fun delegation() {
        if (!atSoftKeyword("by")) return
        reportCurrent("Delegation with 'by' is not yet supported")
        val start = mark()
        bump()
        if (canBeginExpression()) expression()
        wrap(start, SKIPPED)
    }

    private fun accessors(hasInitializer: Boolean) {
        val read = HashSet<String>()
        while (true) {
            var n = 0
            while (peek(n) == SEMICOLON) n++
            val modifiers = lookahead.modifiers(n)
            if (peek(modifiers.end) != IDENTIFIER) return
            val word = textOf(peekToken(modifiers.end))
            if (word != "get" && word != "set") return
            if (n == 0 && hasInitializer && read.isEmpty()) { // 2.4.3 の規則 4
                reportCurrent("An accessor must be on a line after the initializer")
            }
            while (eat(SEMICOLON)) { /* 2.7.5 */ }
            val start = mark()
            modifiers(DeclarationLookahead.Modifiers(modifiers.end - n, modifiers.words, modifiers.isSplit))
            if (!read.add(word)) reportCurrent("A property can have only one '$word'")
            accessor(start, isSetter = word == "set")
        }
    }

    private fun accessor(start: Int, isSetter: Boolean) {
        bump()
        if (at(LEFT_PAREN)) {
            bracketed(LEFT_PAREN, RIGHT_PAREN) { if (isSetter) setterParameter() }
            if (!isSetter) {
                joinNextLine(COLON)
                if (eat(COLON)) type()
            }
            if (!functionBody()) {
                expected("a body")
                missing()
            }
        } else if (at(ASSIGN) || at(LEFT_BRACE)) {
            expected(if (isSetter) "'(value)'" else "'()'")
            functionBody()
        }
        wrap(start, if (isSetter) SETTER else GETTER)
    }

    private fun setterParameter() {
        val start = mark()
        parameterModifiers(isClassParameter = false)
        if (!eat(UNDERSCORE)) name("a parameter name")
        if (eat(COLON)) type()
        wrap(start, FUNCTION_PARAMETER)
    }

    // ---- クラスとインターフェース(2.4.4) ----

    private fun classDeclaration(start: Int, scope: Scope, isEnum: Boolean) {
        bump()
        name(if (previousKind == CLASS) "a class name" else "an interface name")
        if (at(LESS)) typeParameters()
        primaryConstructor()
        joinNextLine(COLON)
        if (at(COLON)) supertypes()
        typeConstraints()
        if (scope != Scope.BLOCK) joinNextLine(LEFT_BRACE) // ブロックの中では、次の行の { はラムダの始まり
        if (at(LEFT_BRACE)) classBody(isEnum)
        wrap(start, CLASS_DECLARATION)
    }

    private fun primaryConstructor() {
        val start = mark()
        val modifiers = lookahead.modifiers()
        val hasKeyword = !modifiers.isSplit && peek(modifiers.end) == IDENTIFIER && textOf(peekToken(modifiers.end)) == "constructor"
        if (!hasKeyword && !at(LEFT_PAREN)) return
        if (hasKeyword) {
            modifiers(modifiers)
            bump()
        }
        if (at(LEFT_PAREN)) {
            classParameters()
        } else {
            expected("'('")
            missing()
        }
        wrap(start, PRIMARY_CONSTRUCTOR)
    }

    private fun classParameters() {
        val start = mark()
        bracketed(LEFT_PAREN, RIGHT_PAREN) {
            commaList(RIGHT_PAREN, "a parameter", ::canBeginParameter) {
                val parameter = mark()
                parameterModifiers(isClassParameter = true)
                if (at(VAL) || at(VAR)) {
                    val keyword = textOf(current)
                    bump()
                    while (at(IDENTIFIER) && peek(1) == IDENTIFIER && (atSoftKeyword("vararg") || textOf(current) in DeclarationLookahead.MODIFIERS)) {
                        reportCurrent("'${textOf(current)}' must come before '$keyword'")
                        single(SKIPPED)
                    }
                }
                parameterNameAndType()
                if (eat(ASSIGN)) expression()
                wrap(parameter, CLASS_PARAMETER)
            }
        }
        wrap(start, CLASS_PARAMETERS)
    }

    private fun supertypes() {
        val start = mark()
        bump()
        do {
            val supertype = mark()
            if (at(IDENTIFIER)) {
                userType()
                if (at(QUESTION)) {
                    reportCurrent("A supertype cannot be nullable")
                    single(SKIPPED)
                }
            } else {
                expected("the name of a class or an interface")
                missing()
                withoutBody { skipGarbage() }
            }
            if (at(LEFT_PAREN)) valueArguments()
            wrap(supertype, SUPERTYPE)
            if (atSoftKeyword("by")) {
                reportCurrent("Delegation with 'by' is not yet supported")
                withoutBody { skipGarbage() }
            }
        } while (eat(COMMA))
        wrap(start, SUPERTYPES)
    }

    /** 後ろの `{` をクラスの本体として残して、[parse] で読む */
    private fun withoutBody(parse: () -> Unit) = withMode(Mode.CONDITION, parse)

    private fun classBody(isEnum: Boolean) {
        val start = mark()
        braced {
            if (isEnum) enumEntries()
            classMembers()
        }
        wrap(start, CLASS_BODY)
    }

    private fun classMembers() = separatedList("a class member", { at(IMPORT) || at(PACKAGE) || canBeginItem() }) {
        if (declaration(Scope.CLASS_BODY)) return@separatedList
        if (lookahead.modifiers().end > 0 && !isCallOrAssignment()) {
            modifiersWithoutDeclaration("Expected 'fun', 'val', 'var', 'class', or another declaration after '${describeModifiers()}'")
        } else {
            misplaced("Expected a class member; statements can be written only in functions and in 'init { ... }'")
        }
    }

    /** `open(x)` や `data.x = 1` のように、修飾子と同じ名前から始まる文か */
    protected fun isCallOrAssignment(): Boolean = at(IDENTIFIER) && peek(1) in AFTER_NAME_IN_STATEMENT

    protected fun describeModifiers(): String = if (at(AT)) "the annotation" else textOf(current)

    /** 宣言か、宣言の代わりに誤って書いた文が、今の字句から始まるか */
    protected fun canBeginItem(): Boolean = current.kind in DECLARATION_START || canBeginExpression()

    /** メンバーの前までの列挙子を読む */
    private fun enumEntries() {
        while ((at(IDENTIFIER) || at(AT)) && !atMember()) {
            enumEntry()
            if (eat(COMMA)) continue
            if (at(IDENTIFIER) && !isAtLineStart() || at(SEMICOLON) && isEntryAfterSemicolon()) {
                eat(SEMICOLON)
                reportCurrent("Enum entries must be separated by ','")
                continue
            }
            break
        }
        if (atMember()) reportCurrent("A ';' is needed between the enum entries and the members")
    }

    private fun atMember(): Boolean = current.kind in DECLARATION_START - AT && !at(IDENTIFIER) ||
        // data の行の後にメンバーが続くなら、data は最後の列挙子
        (at(IDENTIFIER) || at(AT)) && lookahead.modifiers().let { !it.isSplit && peek(it.end) in MEMBER_KEYWORDS }

    /** 挿入されたセミコロンの後に、コンマを忘れた列挙子があるか。メンバーの始まりなら違う */
    private fun isEntryAfterSemicolon(): Boolean {
        if (current.start != current.end) return false
        val modifiers = lookahead.modifiers(1)
        if (peek(modifiers.end) in MEMBER_KEYWORDS) return false
        var name = 1
        if (peek(1) == AT) { // @B の後の列挙子
            name = modifiers.end - modifiers.words.size
        }
        if (peek(name) != IDENTIFIER || peek(name + 1) !in AFTER_ENUM_ENTRY) return false
        val word = textOf(peekToken(name))
        return !(word == "constructor" && peek(name + 1) == LEFT_PAREN || word == "init" && peek(name + 1) == LEFT_BRACE)
    }

    private fun enumEntry() {
        val start = mark()
        while (at(AT)) {
            annotation()
            while (eat(SEMICOLON)) { /* アノテーションの後の改行 */ }
        }
        if (mark() > start) wrap(start, MODIFIERS)
        name("the name of an enum entry")
        if (at(LEFT_PAREN)) valueArguments()
        if (at(LEFT_BRACE)) classBody(isEnum = false)
        wrap(start, ENUM_ENTRY)
    }

    private fun secondaryConstructor(start: Int) {
        bump()
        if (at(LEFT_PAREN)) {
            functionParameters()
        } else {
            expected("'('")
            missing()
        }
        joinNextLine(COLON)
        if (eat(COLON)) {
            val call = mark()
            if (eat(THIS) || eat(SUPER)) {
                if (at(LEFT_PAREN)) {
                    valueArguments()
                } else {
                    expected("'('")
                    missing()
                }
                wrap(call, CONSTRUCTOR_DELEGATION)
            } else {
                expected("'this(...)' or 'super(...)'")
                missing()
                withoutBody { skipGarbage() }
            }
        }
        blockBody()
        wrap(start, SECONDARY_CONSTRUCTOR)
    }

    private fun initializer(start: Int, modifiers: DeclarationLookahead.Modifiers) {
        rejectModifiers(modifiers, "'init'")
        bump()
        blockBody()
        wrap(start, INITIALIZER)
    }

    // ---- テスト(2.4.5) ----

    private fun testDeclaration(start: Int, scope: Scope, modifiers: DeclarationLookahead.Modifiers) {
        if (scope != Scope.TOP_LEVEL) reportCurrent("A test can be declared only at the top level of a file")
        rejectModifiers(modifiers, "a test")
        bump()
        stringLiteral()
        lastNode!!.node(TEMPLATE)?.let { report(it.start, it.end, "The name of a test cannot contain templates") }
        if (!blockBody()) {
            expected("'{'")
            missing()
        }
        wrap(start, TEST_DECLARATION)
    }

    private fun rejectModifiers(modifiers: DeclarationLookahead.Modifiers, what: String) {
        if (modifiers.end == 0) return
        val node = lastNode!!
        report(node.start, node.end, "Modifiers and annotations are not permitted on $what")
    }

    private companion object {
        /** 宣言の始まりになる字句。修飾子などの soft keyword は [IDENTIFIER] */
        val DECLARATION_START = setOf(AT, FUN, VAL, VAR, CLASS, INTERFACE, OBJECT, IDENTIFIER, FOR, WHILE, DO, LABEL)

        val MEMBER_KEYWORDS = setOf(FUN, VAL, VAR, CLASS, INTERFACE, OBJECT)

        val AFTER_ENUM_ENTRY = setOf(SEMICOLON, COMMA, LEFT_PAREN, LEFT_BRACE, RIGHT_BRACE)

        val AFTER_NAME_IN_STATEMENT = setOf(LEFT_PAREN, LEFT_BRACKET, LEFT_BRACE, DOT, QUESTION_DOT, ASSIGN, PLUS_PLUS, MINUS_MINUS)

        /** 引数の修飾子の後に来られる字句。`:` が続けば、修飾子ではなく名前(2.7.6) */
        val AFTER_PARAMETER_MODIFIER = setOf(IDENTIFIER, VAL, VAR, AT, UNDERSCORE)

        val AFTER_TYPE_PARAMETER_MODIFIER = setOf(IDENTIFIER, IN, AT)
    }
}
