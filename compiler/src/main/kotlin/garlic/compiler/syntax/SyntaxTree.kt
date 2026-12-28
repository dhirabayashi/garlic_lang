package garlic.compiler.syntax

/** 構文木の要素。字句([Token])か節([SyntaxNode])。範囲は [start] から [end] の直前まで。 */
sealed interface SyntaxElement {
    val start: Int
    val end: Int
}

/**
 * 構文木の節。
 *
 * [children] の範囲はすき間なく並び、空白・コメント・誤った部分もすべて含む。
 * 節の前後の空白とコメントは、その節ではなく、それを囲む節に入る。
 */
class SyntaxNode(
    val kind: NodeKind,
    val children: List<SyntaxElement>,
    override val start: Int,
    override val end: Int,
) : SyntaxElement {
    /** 子のうち、節だけを並べたもの */
    val nodes: List<SyntaxNode> get() = children.filterIsInstance<SyntaxNode>()

    /** 子のうち、空白・コメント・誤った文字を除いた字句 */
    val tokens: List<Token> get() = children.filterIsInstance<Token>().filter { !it.kind.isSkipped }

    fun nodes(kind: NodeKind): List<SyntaxNode> = nodes.filter { it.kind == kind }
    fun node(kind: NodeKind): SyntaxNode? = nodes.firstOrNull { it.kind == kind }
    fun token(kind: TokenKind): Token? = tokens.firstOrNull { it.kind == kind }
}

/** 構文解析の結果。[diagnostics] は、字句解析のエラーも含めて位置の順に並ぶ。 */
class SyntaxTree(val source: SourceText, val root: SyntaxNode, val diagnostics: List<Diagnostic>) {
    fun textOf(element: SyntaxElement): String = source.text.substring(element.start, element.end)
}

/**
 * 節の種類。式の節の子は、`left` や `callee` のような式の位置に必ず節を持つ。
 * ソースにその式がなければ、そこに [MISSING] が入る。
 */
enum class NodeKind {
    /** 型か式を 1 つだけ、または文の並びを読んだときの根 */
    FRAGMENT,
    SOURCE_FILE,

    /** 式・型・名前など、あるはずのものがない。長さ 0 */
    MISSING,

    /** `)` や `>` などの記号がない。長さ 0 */
    MISSING_TOKEN,

    /** 式や型の位置にある、構文に合わない部分。エラーは報告済み */
    ERROR,

    /** 回復のために読み飛ばした、余分な字句。式や型の位置には来ない。エラーは報告済み */
    SKIPPED,

    // 型(2.5)
    /** [SIMPLE_USER_TYPE] を `.` でつないだもの */
    USER_TYPE,
    SIMPLE_USER_TYPE,
    NULLABLE_TYPE,
    PARENTHESIZED_TYPE,
    FUNCTION_TYPE,
    FUNCTION_TYPE_PARAMETERS,
    FUNCTION_TYPE_PARAMETER,
    TYPE_ARGUMENTS,
    TYPE_PROJECTION,

    // 式(2.6.4 から 2.6.12)
    /** 演算子 1 つと左右の式。`in` と `?:` と範囲を含む */
    BINARY_EXPRESSION,

    /** `a shl b`。演算子は識別子 */
    INFIX_CALL_EXPRESSION,
    IS_EXPRESSION,
    AS_EXPRESSION,
    PREFIX_EXPRESSION,

    /** 後置の `++`・`--`・`!!`・`?` */
    POSTFIX_EXPRESSION,
    CALL_EXPRESSION,
    VALUE_ARGUMENTS,
    VALUE_ARGUMENT,
    INDEX_EXPRESSION,
    MEMBER_EXPRESSION,

    /** `::f`・`String::length`・`String::class` */
    REFERENCE_EXPRESSION,
    PARENTHESIZED_EXPRESSION,
    NAME_EXPRESSION,
    LITERAL_EXPRESSION,
    STRING_LITERAL,

    /** `$name` か `${ 式 }` */
    TEMPLATE,
    THIS_EXPRESSION,
    SUPER_EXPRESSION,
    RETURN_EXPRESSION,
    BREAK_EXPRESSION,
    CONTINUE_EXPRESSION,

    // ブロックを含む式(2.6.5、2.6.8、2.6.9、2.6.11)
    /** `式 else { ... }` */
    ELSE_EXPRESSION,
    IF_EXPRESSION,
    WHEN_EXPRESSION,
    WHEN_SUBJECT,
    WHEN_ENTRY,

    /** `式`・`in 式`・`is 型` */
    WHEN_CONDITION,
    WHEN_GUARD,
    LAMBDA_EXPRESSION,
    LAMBDA_PARAMETERS,
    ANONYMOUS_FUNCTION,
    FUNCTION_PARAMETERS,
    FUNCTION_PARAMETER,

    // 文(2.6.1 から 2.6.3)
    /** `{` 文の並び `}`。波括弧を忘れた本体では、文 1 つだけを持つ */
    BLOCK,

    /** `val` か `var` のローカル変数 */
    VARIABLE_DECLARATION,

    /** `for` の変数・ラムダの引数・分割代入の要素。名前か `_` か [DESTRUCTURING] と、型 */
    VARIABLE,
    DESTRUCTURING,
    ASSIGNMENT,
    FOR_LOOP,
    WHILE_LOOP,
    DO_WHILE_LOOP,

    // ファイルと宣言(2.2 から 2.4)
    FILE_ANNOTATION,
    PACKAGE_HEADER,
    IMPORT_DIRECTIVE,

    /** `java.util`。import の `.*` は含まない */
    QUALIFIED_NAME,

    /** 修飾子と [ANNOTATION] の並び。`vararg`・`in`・`out`・`reified` を含む。1 つもなければ、節もない */
    MODIFIERS,
    ANNOTATION,
    FUNCTION_DECLARATION,
    TYPE_PARAMETERS,
    TYPE_PARAMETER,

    /** `where` とその後の並び */
    TYPE_CONSTRAINTS,
    TYPE_CONSTRAINT,

    /** 最上位かクラスのプロパティ。[GETTER] と [SETTER] を含む */
    PROPERTY_DECLARATION,
    GETTER,
    SETTER,

    /** クラスかインターフェース */
    CLASS_DECLARATION,
    PRIMARY_CONSTRUCTOR,
    CLASS_PARAMETERS,
    CLASS_PARAMETER,

    /** `:` と [SUPERTYPE] の並び */
    SUPERTYPES,
    SUPERTYPE,
    CLASS_BODY,
    ENUM_ENTRY,
    SECONDARY_CONSTRUCTOR,

    /** `this(...)` か `super(...)` */
    CONSTRUCTOR_DELEGATION,
    INITIALIZER,
    TEST_DECLARATION,
}
