package garlic.compiler.syntax

import garlic.compiler.syntax.NodeKind.*
import garlic.compiler.syntax.TokenKind.*

// ファイルと宣言の読み取り口。方針は SyntaxViews.kt と同じ。

/** ファイル全体([SOURCE_FILE])。構文に合わない部分は含まない */
class SourceFile(val node: SyntaxNode) {
    val annotations: List<Annotation> get() = node.nodes(FILE_ANNOTATION).map(::Annotation)
    val packageName: QualifiedName? get() = node.node(PACKAGE_HEADER)?.node(QUALIFIED_NAME)?.let(::QualifiedName)
    val imports: List<ImportDirective> get() = node.nodes(IMPORT_DIRECTIVE).map(::ImportDirective)
    val declarations: List<DeclarationSyntax> get() = node.declarations()
}

private fun SyntaxNode.declarations() = nodes.mapNotNull(DeclarationSyntax::of)

/** `a.b.c`。欠けた名前は null */
class QualifiedName(val node: SyntaxNode) {
    val names: List<Token?> get() = node.children.filter { it is SyntaxNode || (it as Token).kind == IDENTIFIER }.map { it as? Token }
}

class ImportDirective(val node: SyntaxNode) {
    val name: QualifiedName? get() = node.node(QUALIFIED_NAME)?.let(::QualifiedName)

    /** `import a.*` か */
    val isAll: Boolean get() = node.token(STAR) != null

    /** `as` の後の名前 */
    val alias: Token? get() = node.token(IDENTIFIER)
}

class Annotation(val node: SyntaxNode) {
    val name: QualifiedName? get() = node.node(QUALIFIED_NAME)?.let(::QualifiedName)

    /** かっこがなければ null */
    val arguments: List<ValueArgument?>? get() = node.valueArguments()
}

/** 修飾子とアノテーションの並び。まだ対応していない修飾子は含まない */
class Modifiers(val node: SyntaxNode?) {
    val annotations: List<Annotation> get() = node?.nodes(ANNOTATION).orEmpty().map(::Annotation)
    val keywords: List<Token> get() = node?.tokens.orEmpty().filter { it.kind != SEMICOLON }
}

/** 宣言の節。ローカル変数の [VariableDeclaration] も含む */
sealed interface DeclarationSyntax : StatementSyntax {
    val modifiers: Modifiers get() = node.modifiers()

    companion object {
        /** [node] が宣言でなければ null */
        fun of(node: SyntaxNode): DeclarationSyntax? = when (node.kind) {
            VARIABLE_DECLARATION -> VariableDeclaration(node)
            FUNCTION_DECLARATION -> FunctionDeclaration(node)
            PROPERTY_DECLARATION -> PropertyDeclaration(node)
            CLASS_DECLARATION -> ClassDeclaration(node)
            SECONDARY_CONSTRUCTOR -> SecondaryConstructor(node)
            INITIALIZER -> Initializer(node)
            TEST_DECLARATION -> TestDeclaration(node)
            else -> null
        }
    }
}

private fun SyntaxNode.modifiers() = Modifiers(node(MODIFIERS))

/** 宣言の名前より前にあるレシーバの型 */
private fun SyntaxNode.receiver(): TypeSyntax? = children
    .takeWhile { !(it is Token && (it.kind == IDENTIFIER || it.kind == COLON) || it is SyntaxNode && it.kind == FUNCTION_PARAMETERS) }
    .filterIsInstance<SyntaxNode>()
    .takeIf { nodes -> token(DOT) != null || nodes.any { it.kind == MISSING_TOKEN } }
    ?.firstOrNull { it.isType() || it.kind == ERROR }
    ?.let(TypeSyntax::of)

private fun SyntaxNode.typeParameters(): List<TypeParameter?> =
    node(TYPE_PARAMETERS)?.items().orEmpty().map { if (it.kind == MISSING) null else TypeParameter(it) }

private fun SyntaxNode.typeConstraints(): List<TypeConstraint> =
    node(TYPE_CONSTRAINTS)?.nodes(TYPE_CONSTRAINT).orEmpty().map(::TypeConstraint)

private fun SyntaxNode.functionParameters(): List<FunctionParameter?> =
    node(FUNCTION_PARAMETERS)?.items().orEmpty().map { if (it.kind == MISSING) null else FunctionParameter(it) }

/** `=` の後の式 */
private fun SyntaxNode.expressionAfterAssign(): ExpressionSyntax? {
    val assign = children.indexOfFirst { it is Token && it.kind == ASSIGN }
    if (assign < 0) return null
    return children.drop(assign).firstNotNullOfOrNull { it as? SyntaxNode }?.let(ExpressionSyntax::of)
}

class TypeParameter(val node: SyntaxNode) {
    /** `in`・`out`・`reified` を含む */
    val modifiers: Modifiers get() = node.modifiers()
    val name: Token? get() = node.token(IDENTIFIER)
    val bound: TypeSyntax? get() = node.typeAfterColon()
}

class TypeConstraint(val node: SyntaxNode) {
    val name: Token? get() = node.token(IDENTIFIER)
    val bound: TypeSyntax? get() = TypeSyntax.of(node.nodes.last())
}

class FunctionDeclaration(override val node: SyntaxNode) : DeclarationSyntax {
    val typeParameters: List<TypeParameter?> get() = node.typeParameters()
    val receiver: TypeSyntax? get() = node.receiver()
    val name: Token? get() = node.token(IDENTIFIER)
    val parameters: List<FunctionParameter?> get() = node.functionParameters()
    val returnType: TypeSyntax? get() = node.typeAfterColon()
    val constraints: List<TypeConstraint> get() = node.typeConstraints()

    /** 本体がブロックなら [body]、`= 式` なら [expression] が null でない。[hasBody] が false なら、どちらもない */
    val body: Block? get() = node.node(BLOCK)?.let(::Block)
    val expression: ExpressionSyntax? get() = node.expressionAfterAssign()
    val hasBody: Boolean get() = body != null || node.token(ASSIGN) != null
}

class PropertyDeclaration(override val node: SyntaxNode) : DeclarationSyntax {
    val isVar: Boolean get() = node.token(VAR) != null
    val typeParameters: List<TypeParameter?> get() = node.typeParameters()
    val receiver: TypeSyntax? get() = node.receiver()
    val name: Token? get() = node.token(IDENTIFIER)
    val type: TypeSyntax? get() = node.typeAfterColon()
    val constraints: List<TypeConstraint> get() = node.typeConstraints()
    val initializer: ExpressionSyntax? get() = node.expressionAfterAssign()
    val getter: Accessor? get() = node.node(GETTER)?.let(::Accessor)
    val setter: Accessor? get() = node.node(SETTER)?.let(::Accessor)
}

/** `get` か `set`。`private set` のように、本体のないものもある */
class Accessor(val node: SyntaxNode) {
    val modifiers: Modifiers get() = node.modifiers()

    /** `set` の引数 */
    val parameter: FunctionParameter? get() = node.node(FUNCTION_PARAMETER)?.let(::FunctionParameter)

    /** `get` の `:` の後の型 */
    val returnType: TypeSyntax? get() = node.typeAfterColon()
    val body: Block? get() = node.node(BLOCK)?.let(::Block)
    val expression: ExpressionSyntax? get() = node.expressionAfterAssign()
}

/** クラスかインターフェース。`enum` かどうかは [modifiers] で決まる */
class ClassDeclaration(override val node: SyntaxNode) : DeclarationSyntax {
    val isInterface: Boolean get() = node.token(INTERFACE) != null
    val name: Token? get() = node.token(IDENTIFIER)
    val typeParameters: List<TypeParameter?> get() = node.typeParameters()
    val primaryConstructor: PrimaryConstructor? get() = node.node(PRIMARY_CONSTRUCTOR)?.let(::PrimaryConstructor)
    val supertypes: List<Supertype> get() = node.node(SUPERTYPES)?.nodes(SUPERTYPE).orEmpty().map(::Supertype)
    val constraints: List<TypeConstraint> get() = node.typeConstraints()
    val hasBody: Boolean get() = node.node(CLASS_BODY) != null
    val entries: List<EnumEntry> get() = node.node(CLASS_BODY)?.nodes(ENUM_ENTRY).orEmpty().map(::EnumEntry)
    val members: List<DeclarationSyntax> get() = node.node(CLASS_BODY)?.declarations().orEmpty()
}

class PrimaryConstructor(val node: SyntaxNode) {
    val modifiers: Modifiers get() = node.modifiers()
    val parameters: List<ClassParameter?>
        get() = node.node(CLASS_PARAMETERS)?.items().orEmpty().map { if (it.kind == MISSING) null else ClassParameter(it) }
}

class ClassParameter(val node: SyntaxNode) {
    /** `vararg` を含む */
    val modifiers: Modifiers get() = node.modifiers()

    /** `val` か `var`。なければ、プロパティを宣言しない */
    val propertyKeyword: Token? get() = node.token(VAL) ?: node.token(VAR)
    val name: Token? get() = node.token(IDENTIFIER)
    val type: TypeSyntax? get() = node.typeAfterColon()
    val default: ExpressionSyntax? get() = node.expressionAfterAssign()
}

class Supertype(val node: SyntaxNode) {
    val type: TypeSyntax? get() = TypeSyntax.of(node.nodes.first())

    /** コンストラクタの呼び出しでなければ null */
    val arguments: List<ValueArgument?>? get() = node.valueArguments()
}

class EnumEntry(val node: SyntaxNode) {
    val annotations: List<Annotation> get() = node.modifiers().annotations
    val name: Token? get() = node.token(IDENTIFIER)

    /** かっこがなければ null */
    val arguments: List<ValueArgument?>? get() = node.valueArguments()
    val hasBody: Boolean get() = node.node(CLASS_BODY) != null
    val members: List<DeclarationSyntax> get() = node.node(CLASS_BODY)?.declarations().orEmpty()
}

class SecondaryConstructor(override val node: SyntaxNode) : DeclarationSyntax {
    val parameters: List<FunctionParameter?> get() = node.functionParameters()

    /** `: this(...)` か `: super(...)` */
    val delegation: ConstructorDelegation? get() = node.node(CONSTRUCTOR_DELEGATION)?.let(::ConstructorDelegation)
    val body: Block? get() = node.node(BLOCK)?.let(::Block)
}

class ConstructorDelegation(val node: SyntaxNode) {
    val isSuper: Boolean get() = node.token(SUPER) != null
    val arguments: List<ValueArgument?>? get() = node.valueArguments()
}

class Initializer(override val node: SyntaxNode) : DeclarationSyntax {
    val body: Block? get() = node.node(BLOCK)?.let(::Block)
}

class TestDeclaration(override val node: SyntaxNode) : DeclarationSyntax {
    val name: StringLiteral get() = StringLiteral(node.node(STRING_LITERAL)!!)
    val body: Block? get() = node.node(BLOCK)?.let(::Block)
}
