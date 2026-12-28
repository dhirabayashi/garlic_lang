package garlic.compiler.syntax

import garlic.compiler.syntax.NodeKind.*
import garlic.compiler.syntax.TokenKind.*

// 構文木の節に重ねる、型付きの読み取り口。木は写さず、必要なときに節から読む。
// ソースに誤りがあって部品が欠けていれば null を返す。並びの途中の要素が欠けていれば、その位置に null を入れる。

/** 文の節。式も文になる */
sealed interface StatementSyntax {
    val node: SyntaxNode

    companion object {
        /** [node] を文として読む。[MISSING] なら null */
        fun of(node: SyntaxNode): StatementSyntax? = when (node.kind) {
            ASSIGNMENT -> Assignment(node)
            FOR_LOOP -> ForLoop(node)
            WHILE_LOOP -> WhileLoop(node)
            DO_WHILE_LOOP -> DoWhileLoop(node)
            else -> DeclarationSyntax.of(node) ?: ExpressionSyntax.of(node)
        }
    }
}

/** 式の節 */
sealed interface ExpressionSyntax : StatementSyntax {

    companion object {
        /** [node] を式として読む。[MISSING] なら null */
        fun of(node: SyntaxNode): ExpressionSyntax? = when (node.kind) {
            MISSING -> null
            ERROR -> ErrorExpression(node)
            BINARY_EXPRESSION -> BinaryExpression(node)
            INFIX_CALL_EXPRESSION -> InfixCallExpression(node)
            IS_EXPRESSION -> IsExpression(node)
            AS_EXPRESSION -> AsExpression(node)
            PREFIX_EXPRESSION -> PrefixExpression(node)
            POSTFIX_EXPRESSION -> PostfixExpression(node)
            CALL_EXPRESSION -> CallExpression(node)
            INDEX_EXPRESSION -> IndexExpression(node)
            MEMBER_EXPRESSION -> MemberExpression(node)
            REFERENCE_EXPRESSION -> ReferenceExpression(node)
            PARENTHESIZED_EXPRESSION -> ParenthesizedExpression(node)
            NAME_EXPRESSION -> NameExpression(node)
            LITERAL_EXPRESSION -> LiteralExpression(node)
            STRING_LITERAL -> StringLiteral(node)
            THIS_EXPRESSION -> ThisExpression(node)
            SUPER_EXPRESSION -> SuperExpression(node)
            RETURN_EXPRESSION -> ReturnExpression(node)
            BREAK_EXPRESSION -> BreakExpression(node)
            CONTINUE_EXPRESSION -> ContinueExpression(node)
            ELSE_EXPRESSION -> ElseExpression(node)
            IF_EXPRESSION -> IfExpression(node)
            WHEN_EXPRESSION -> WhenExpression(node)
            LAMBDA_EXPRESSION -> LambdaExpression(node)
            ANONYMOUS_FUNCTION -> AnonymousFunction(node)
            else -> throw IllegalArgumentException("${node.kind} は式ではない")
        }
    }
}

private fun SyntaxNode.firstExpression() = ExpressionSyntax.of(nodes.first())
private fun SyntaxNode.lastExpression() = ExpressionSyntax.of(nodes.last())

/** コンマ区切りの並びの要素。欠けた要素の [MISSING] を含み、読み飛ばした字句は含まない */
internal fun SyntaxNode.items() = nodes.filter { it.kind != SKIPPED && it.kind != MISSING_TOKEN }
private fun SyntaxNode.name() = tokens.lastOrNull()?.takeIf { it.kind == IDENTIFIER }

/** 構文に合わない式。エラーは報告済み */
class ErrorExpression(override val node: SyntaxNode) : ExpressionSyntax

class BinaryExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val left get() = node.firstExpression()
    val right get() = node.lastExpression()

    /** `a & b` や `a >> b` のような、Garlic にない演算子なら null */
    val operator: Token? get() = node.tokens.firstOrNull()
}

class InfixCallExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val left get() = node.firstExpression()
    val right get() = node.lastExpression()
    val function: Token get() = node.tokens.first()
}

class IsExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val operand get() = node.firstExpression()
    val type get() = TypeSyntax.of(node.nodes.last())
    val isNegated: Boolean get() = node.token(NOT_IS) != null
}

class AsExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val operand get() = node.firstExpression()
    val type get() = TypeSyntax.of(node.nodes.last())

    /** `as?` か */
    val isSafe: Boolean get() = node.token(SAFE_AS) != null
}

class PrefixExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val operator: Token get() = node.tokens.first()
    val operand get() = node.lastExpression()
}

class PostfixExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val operand get() = node.firstExpression()
    val operator: Token get() = node.tokens.first()
}

class CallExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val callee get() = node.firstExpression()
    val typeArguments: List<TypeProjection?> get() = node.typeArguments()
    val arguments: List<ValueArgument?> get() = node.valueArguments().orEmpty()
    val trailingLambda: LambdaExpression?
        get() = node.nodes.drop(1).firstOrNull { it.kind == LAMBDA_EXPRESSION }?.let(::LambdaExpression)
}

/** かっこがなければ null */
internal fun SyntaxNode.valueArguments(): List<ValueArgument?>? =
    node(VALUE_ARGUMENTS)?.items()?.map { if (it.kind == MISSING) null else ValueArgument(it) }

class ValueArgument(val node: SyntaxNode) {
    val name: Token? get() = if (node.token(ASSIGN) != null) node.tokens.first() else null
    val isSpread: Boolean get() = node.token(STAR) != null
    val expression get() = node.lastExpression()
}

class IndexExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val receiver get() = node.firstExpression()
    val indices: List<ExpressionSyntax?> get() = node.items().drop(1).map(ExpressionSyntax::of)
}

class MemberExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val receiver get() = node.firstExpression()
    val name: Token? get() = node.name()

    /** `?.` か */
    val isSafe: Boolean get() = node.token(QUESTION_DOT) != null
}

class ReferenceExpression(override val node: SyntaxNode) : ExpressionSyntax {
    /** `::f` なら null */
    val receiver: ExpressionSyntax?
        get() = (node.children.first() as? SyntaxNode)?.let(ExpressionSyntax::of)
    val typeArguments: List<TypeProjection?> get() = node.typeArguments()

    /** `String::class` なら null */
    val name: Token? get() = node.name()
    val isClass: Boolean get() = node.token(CLASS) != null
}

class ParenthesizedExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val expression get() = node.firstExpression()
}

class NameExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val name: Token get() = node.tokens.first()
}

class LiteralExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val literal: Token get() = node.tokens.first()
}

class StringLiteral(override val node: SyntaxNode) : ExpressionSyntax {
    sealed interface Part

    /** [value] はエスケープを展開した内容。誤ったエスケープなら null */
    data class Text(val value: String?) : Part

    /** [expression] は、`${}` のように式がなければ null */
    data class Template(val expression: ExpressionSyntax?) : Part

    val parts: List<Part>
        get() = node.children.mapNotNull {
            when (it) {
                is SyntaxNode -> Template(it.firstExpression())
                is Token -> if (it.kind == STRING_TEXT || it.kind == STRING_ESCAPE) Text(it.value as String?) else null
            }
        }
}

class ThisExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val label: Token? get() = node.token(LABEL_REFERENCE)
}

class SuperExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val label: Token? get() = node.token(LABEL_REFERENCE)
    val type: TypeSyntax? get() = node.nodes.firstOrNull()?.let(TypeSyntax::of)
}

class ReturnExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val label: Token? get() = node.token(LABEL_REFERENCE)
    val value: ExpressionSyntax? get() = node.nodes.firstOrNull()?.let(ExpressionSyntax::of)
}

class BreakExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val label: Token? get() = node.token(LABEL_REFERENCE)
}

class ContinueExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val label: Token? get() = node.token(LABEL_REFERENCE)
}

class ElseExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val operand get() = node.firstExpression()
    val block: Block? get() = Block.of(node.nodes.last())
}

class IfExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val initializer: VariableDeclaration? get() = node.node(VARIABLE_DECLARATION)?.let(::VariableDeclaration)

    /** 条件、本体、あれば `else` の後 */
    private val parts get() = node.items().filter { it.kind != VARIABLE_DECLARATION }
    val condition get() = ExpressionSyntax.of(parts[0])
    val thenBlock: Block? get() = Block.of(parts[1])
    val hasElse: Boolean get() = node.token(ELSE) != null
    val elseBlock: Block? get() = parts.getOrNull(2)?.let(Block::of)
    val elseIf: IfExpression? get() = parts.getOrNull(2)?.takeIf { it.kind == IF_EXPRESSION }?.let(::IfExpression)
}

class WhenExpression(override val node: SyntaxNode) : ExpressionSyntax {
    private val subjectNode get() = node.node(WHEN_SUBJECT)
    val hasSubject: Boolean get() = subjectNode != null
    val subject: ExpressionSyntax? get() = subjectNode?.lastExpression()

    /** `when val r = ...` の `r` */
    val subjectName: Token? get() = subjectNode?.token(IDENTIFIER)
    val subjectType: TypeSyntax? get() = subjectNode?.typeAfterColon()
    val entries: List<WhenEntry> get() = node.nodes(WHEN_ENTRY).map(::WhenEntry)
}

class WhenEntry(val node: SyntaxNode) {
    val isElse: Boolean get() = node.token(ELSE) != null
    val conditions: List<WhenCondition> get() = node.nodes(WHEN_CONDITION).map(::WhenCondition)
    val guard: ExpressionSyntax? get() = node.node(WHEN_GUARD)?.lastExpression()

    /** 本体がブロックなら [body]、文 1 つなら [statement] が null でない */
    val body: Block? get() = Block.of(node.nodes.last())
    val statement: StatementSyntax? get() = node.nodes.last().takeIf { it.kind != BLOCK }?.let(StatementSyntax::of)
}

class WhenCondition(val node: SyntaxNode) {
    /** `in`・`!in`・`is`・`!is`。式だけの条件なら null */
    val operator: Token? get() = node.tokens.firstOrNull()
    private val isType get() = operator?.kind == IS || operator?.kind == NOT_IS
    val expression: ExpressionSyntax? get() = if (isType) null else node.firstExpression()
    val type: TypeSyntax? get() = if (isType) TypeSyntax.of(node.nodes.first()) else null
}

class LambdaExpression(override val node: SyntaxNode) : ExpressionSyntax {
    val label: Token? get() = node.token(LABEL)

    /** `->` がなければ null。`{ -> 42 }` なら空 */
    val parameters: List<Variable?>?
        get() = node.node(LAMBDA_PARAMETERS)?.items()?.map { if (it.kind == MISSING) null else Variable(it) }
    val statements: List<StatementSyntax> get() = node.statements()
}

class AnonymousFunction(override val node: SyntaxNode) : ExpressionSyntax {
    val receiver: TypeSyntax? get() = node.nodes.first().takeIf { it.isType() || it.kind == ERROR }?.let(TypeSyntax::of)
    val parameters: List<FunctionParameter?>
        get() = node.node(FUNCTION_PARAMETERS)?.items().orEmpty().map { if (it.kind == MISSING) null else FunctionParameter(it) }
    val returnType: TypeSyntax? get() = node.typeAfterColon()

    /** 本体がブロックなら [body]、`= 式` なら [expression] が null でない */
    val body: Block? get() = Block.of(node.nodes.last())
    val expression: ExpressionSyntax? get() = if (node.token(ASSIGN) != null) node.lastExpression() else null
}

class FunctionParameter(val node: SyntaxNode) {
    /** `vararg` とアノテーション */
    val modifiers: Modifiers get() = Modifiers(node.node(MODIFIERS))

    /** `set(_)` では null */
    val name: Token? get() = node.token(IDENTIFIER)
    val isVararg: Boolean get() = modifiers.keywords.isNotEmpty()
    val type: TypeSyntax? get() = node.typeAfterColon()
    val default: ExpressionSyntax? get() = if (node.token(ASSIGN) != null) node.lastExpression() else null
}

/** ブロック。波括弧を忘れた本体も、文 1 つのブロックになる */
class Block(val node: SyntaxNode) {
    val statements: List<StatementSyntax> get() = node.statements()

    companion object {
        /** [node] がブロックでなければ null */
        fun of(node: SyntaxNode): Block? = if (node.kind == BLOCK) Block(node) else null
    }
}

private fun SyntaxNode.statements(): List<StatementSyntax> =
    items().filter { it.kind != LAMBDA_PARAMETERS }.mapNotNull(StatementSyntax::of)

internal fun SyntaxNode.isType() = kind in setOf(USER_TYPE, NULLABLE_TYPE, PARENTHESIZED_TYPE, FUNCTION_TYPE)

/** 直接の子の `:` の後の型 */
internal fun SyntaxNode.typeAfterColon(): TypeSyntax? {
    val colon = children.indexOfFirst { it is Token && it.kind == COLON }
    if (colon < 0) return null
    return children.drop(colon).firstNotNullOfOrNull { it as? SyntaxNode }?.let(TypeSyntax::of)
}

/** `for` の変数・ラムダの引数・分割代入の要素 */
class Variable(val node: SyntaxNode) {
    /** 名前が `_` か、分割代入なら null */
    val name: Token? get() = node.token(IDENTIFIER)
    val isUnderscore: Boolean get() = node.token(UNDERSCORE) != null
    val destructuring: List<Variable?>? get() = node.destructuring()
    val type: TypeSyntax? get() = node.typeAfterColon()
}

private fun SyntaxNode.destructuring(): List<Variable?>? =
    node(DESTRUCTURING)?.items()?.map { if (it.kind == MISSING) null else Variable(it) }

/** `val` か `var` のローカル変数 */
class VariableDeclaration(override val node: SyntaxNode) : DeclarationSyntax {
    val isVar: Boolean get() = node.token(VAR) != null

    /** 分割代入なら null */
    val name: Token? get() = node.token(IDENTIFIER)
    val destructuring: List<Variable?>? get() = node.destructuring()
    val type: TypeSyntax? get() = node.typeAfterColon()
    val initializer: ExpressionSyntax? get() = if (node.token(ASSIGN) != null) node.lastExpression() else null
}

class Assignment(override val node: SyntaxNode) : StatementSyntax {
    val target get() = node.firstExpression()
    val operator: Token get() = node.tokens.first()
    val value get() = node.lastExpression()
}

class ForLoop(override val node: SyntaxNode) : StatementSyntax {
    val label: Token? get() = node.token(LABEL)
    val variable: Variable? get() = node.items()[0].takeIf { it.kind == VARIABLE }?.let(::Variable)
    val iterable get() = ExpressionSyntax.of(node.items()[1])
    val body: Block? get() = Block.of(node.items()[2])
}

class WhileLoop(override val node: SyntaxNode) : StatementSyntax {
    val label: Token? get() = node.token(LABEL)
    val condition get() = ExpressionSyntax.of(node.items()[0])
    val body: Block? get() = Block.of(node.items()[1])
}

class DoWhileLoop(override val node: SyntaxNode) : StatementSyntax {
    val label: Token? get() = node.token(LABEL)
    val body: Block? get() = Block.of(node.items()[0])
    val condition get() = ExpressionSyntax.of(node.items()[1])
}

/** 型の節 */
sealed interface TypeSyntax {
    val node: SyntaxNode

    companion object {
        /** [node] を型として読む。[MISSING] なら null */
        fun of(node: SyntaxNode): TypeSyntax? = when (node.kind) {
            MISSING -> null
            ERROR -> ErrorType(node)
            USER_TYPE -> UserType(node)
            NULLABLE_TYPE -> NullableType(node)
            PARENTHESIZED_TYPE -> ParenthesizedType(node)
            FUNCTION_TYPE -> FunctionType(node)
            else -> throw IllegalArgumentException("${node.kind} は型ではない")
        }
    }
}

/** 構文に合わない型。エラーは報告済み */
class ErrorType(override val node: SyntaxNode) : TypeSyntax

class UserType(override val node: SyntaxNode) : TypeSyntax {
    /** `java.` のように名前が欠けているか、`java.in` のように誤っていれば、[name] は null */
    class Part(val name: Token?, val typeArguments: List<TypeProjection?>)

    /** `java.util.List<String>` なら `java`・`util`・`List<String>` */
    val parts: List<Part> get() = node.nodes.map {
        if (it.kind == SIMPLE_USER_TYPE) Part(it.tokens.first(), it.typeArguments()) else Part(null, emptyList())
    }
}

class NullableType(override val node: SyntaxNode) : TypeSyntax {
    val type get() = TypeSyntax.of(node.nodes.first())
}

class ParenthesizedType(override val node: SyntaxNode) : TypeSyntax {
    val type get() = TypeSyntax.of(node.nodes.first())
}

class FunctionType(override val node: SyntaxNode) : TypeSyntax {
    val receiver: TypeSyntax?
        get() = node.nodes.first().takeIf { it.kind != FUNCTION_TYPE_PARAMETERS }?.let(TypeSyntax::of)
    val parameters: List<FunctionTypeParameter?>
        get() = node.node(FUNCTION_TYPE_PARAMETERS)!!.items().map { if (it.kind == MISSING) null else FunctionTypeParameter(it) }
    val result get() = TypeSyntax.of(node.nodes.last())
}

class FunctionTypeParameter(val node: SyntaxNode) {
    val name: Token? get() = if (node.token(COLON) != null) node.tokens.first() else null
    val type get() = TypeSyntax.of(node.nodes.last())
}

/** 型引数 1 つ。`*` なら [type] は null */
class TypeProjection(val node: SyntaxNode) {
    val isStar: Boolean get() = node.token(STAR) != null

    /** `in` か `out`。なければ null */
    val variance: Token? get() = node.tokens.firstOrNull { it.kind == IN || it.kind == IDENTIFIER }
    val type: TypeSyntax? get() = node.nodes.lastOrNull()?.let(TypeSyntax::of)
}

private fun SyntaxNode.typeArguments(): List<TypeProjection?> =
    node(TYPE_ARGUMENTS)?.items().orEmpty().map { if (it.kind == MISSING) null else TypeProjection(it) }
