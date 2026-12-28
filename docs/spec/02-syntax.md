# 2. Syntax

This chapter specifies the context-free syntax of Garlic: how the sequence of tokens produced by chapter 1 is structured into source files, declarations, statements, types, and expressions.

This chapter specifies syntax only. A program that conforms to the grammar can still be invalid under the rules of later chapters (for example, an `if` expression without `else` whose value is used, or an expression statement whose value is not used). Those rules are stated in the chapters that define the meaning of each construct.

## 2.1 Notation and terminals

The grammar uses the notation of [README.md](README.md#grammar-notation). In addition:

1. The terminals are the tokens of chapter 1. `identifier`, `label`, `label_reference`, `int_literal`, `bigint_literal`, `float_literal`, and `char_literal` denote tokens of those kinds. `StringLiteral` denotes an escaped or raw string token ([2.6.12](#2612-string-literals)).
2. A hard keyword or an operator in quotes (`"fun"`, `"->"`) denotes that token.
3. A soft keyword in quotes (`"data"`, `"get"`) denotes an identifier token that is a *plain* identifier with that name. A quoted identifier never acts as a soft keyword: `` `data` `` is always an ordinary identifier.
4. `";"` denotes a semicolon token, explicit or inserted ([1.5](01-lexical-structure.md#15-semicolons)).
5. Where the grammar is ambiguous, the rules in [2.7](#27-disambiguation) decide. Where a production is followed by a rule in prose, the prose restricts the production.

The following helper productions are used throughout:

```
Semi          = ";" { ";" } .
QualifiedName = identifier { "." identifier } .
```

### 2.1.1 Separated lists

Statements, class members, top-level declarations, and `when` entries are separated by semicolons. Each such list has the form

```
{ ";" } [ Item { Semi Item } [ Semi ] ]
```

That is:

- Two items MUST be separated by at least one semicolon. Because semicolons are inserted at line ends ([1.5.2](01-lexical-structure.md#152-automatic-semicolon-insertion)), items on separate lines need no explicit `;`, but two items on the same line need one.
- Empty statements are allowed: any number of extra semicolons may appear before, between, and after items.
- The semicolon after the last item is optional, so `{ x }` is a valid block on one line.

## 2.2 Source files

```
SourceFile          = { ";" }
                      { FileAnnotation { ";" } }
                      [ PackageHeader Semi ]
                      { ImportDirective Semi }
                      [ TopLevelDeclaration { Semi TopLevelDeclaration } [ Semi ] ] .
FileAnnotation      = "@" "file" ":" AnnotationName [ ValueArguments ] .
PackageHeader       = "package" QualifiedName .
ImportDirective     = "import" QualifiedName [ "." "*" | "as" identifier ] .
TopLevelDeclaration = Modifiers ( ClassDeclaration | FunctionDeclaration | PropertyDeclaration )
                    | TestDeclaration .
```

Rules:

1. File annotations MUST appear before the package header and imports. In a `FileAnnotation`, there MUST be no whitespace between `@`, `file`, and `:`.
2. `import a.b.*` imports all accessible members of the package or class `a.b`. `import a.b.C as D` imports `C` under the name `D`. Import resolution is specified in chapter 7.
3. A statement at the top level of a file is a compile-time error. There is no script form: every program starts with a function `main` ([10.1.1](10-program-execution.md#1011-the-function-main)).

```kotlin
@file:Suppress("unused")

package garlic.example

import java.nio.file.Files
import java.util.*
import garlic.collections.TreeMultiset as Multiset

fun main() {
    println("Hello")
}
```

## 2.3 Annotations and modifiers

```
Modifiers      = { Annotation { ";" } | Modifier } .
Annotation     = "@" AnnotationName [ ValueArguments ] .
AnnotationName = QualifiedName .
Modifier       = "abstract" | "const" | "data" | "enum" | "infix" | "inline"
               | "internal" | "open" | "operator" | "override" | "private"
               | "protected" | "public" | "sealed" .
```

Rules:

1. There MUST be no whitespace between `@` and the annotation name.
2. Semicolons MAY follow an annotation. Therefore an annotation on its own line, which is followed by an inserted semicolon, applies to the declaration on the next line.
3. Semicolons MUST NOT follow a modifier. A modifier on its own line, such as `private` followed by `fun f()` on the next line, is a compile-time error, because a semicolon is inserted after the identifier `private`.
4. Annotations may appear only where the grammar names `Annotation` or `FileAnnotation` directly or through `Modifiers`, `ParameterModifiers`, `ClassParameterModifiers`, or `TypeParameterModifier`: on declarations, on parameters, on type parameters, on enum entries, and on files. **[Open]** Annotations on expressions, and use-site targets other than `file` (such as `@get:` and `@field:`), are not yet part of the language.
5. Which modifiers are permitted on which declarations, and how many times, is specified in chapter 7.

```kotlin
@BufferedOutput
fun main() { }

@Suppress("unused") private inline fun <T> id(x: T): T = x
```

## 2.4 Declarations

### 2.4.1 Functions

```
FunctionDeclaration     = "fun" [ TypeParameters ] [ ReceiverType "." ] identifier
                          FunctionValueParameters [ ":" Type ] [ TypeConstraints ]
                          [ FunctionBody ] .
FunctionBody            = Block | "=" Expression .
FunctionValueParameters = "(" [ FunctionValueParameter { "," FunctionValueParameter } [ "," ] ] ")" .
FunctionValueParameter  = ParameterModifiers identifier ":" Type [ "=" Expression ] .
ParameterModifiers      = { Annotation | "vararg" } .
ReceiverType            = NonFunctionType .
```

Rules:

1. In `fun A.B.f()`, the function name is the last identifier before `FunctionValueParameters`, and the receiver type is `A.B`. The receiver type ends at the last `.` before the function name.
2. A function without a body is an abstract function or an interface function without a default implementation. Whether it is permitted is specified in chapter 7.
3. The `{` that begins a block body MUST be on the same line as the end of the header. Otherwise a semicolon is inserted and the declaration has no body ([1.5.3](01-lexical-structure.md#153-consequences-informative)).

```kotlin
fun add(a: Int, b: Int): Int = a + b
fun <T : Comparable<T>> List<T>.isSorted(): Boolean { ... }
infix fun Int.divides(n: Int): Boolean = n % this == 0
fun sum(vararg xs: Int): Int { ... }
```

### 2.4.2 Type parameters and constraints

```
TypeParameters        = "<" TypeParameter { "," TypeParameter } [ "," ] ">" .
TypeParameter         = { TypeParameterModifier } identifier [ ":" Type ] .
TypeParameterModifier = "in" | "out" | "reified" | Annotation { ";" } .
TypeConstraints       = "where" TypeConstraint { "," TypeConstraint } .
TypeConstraint        = identifier ":" Type .
```

The `where` clause MUST begin on the same line as the end of the header it belongs to.

### 2.4.3 Properties and local variables

```
PropertyDeclaration      = ( "val" | "var" ) [ TypeParameters ] [ ReceiverType "." ]
                           VariableDeclaration [ TypeConstraints ]
                           [ "=" Expression ] [ PropertyAccessors ] .
LocalVariableDeclaration = ( "val" | "var" ) ( VariableDeclaration | DestructuringDeclaration )
                           [ "=" Expression ] .
VariableDeclaration      = identifier [ ":" Type ] .
DestructuringDeclaration = "(" DestructuringEntry { "," DestructuringEntry } [ "," ] ")" .
DestructuringEntry       = ( identifier | "_" ) [ ":" Type ] .
PropertyAccessors        = [ Semi ] Getter [ [ Semi ] Setter ]
                         | [ Semi ] Setter [ [ Semi ] Getter ] .
Getter                   = Modifiers "get" [ "(" ")" [ ":" Type ] FunctionBody ] .
Setter                   = Modifiers "set" [ "(" ParameterModifiers ( identifier | "_" ) [ ":" Type ] ")" FunctionBody ] .
```

Rules:

1. `PropertyDeclaration` is used at the top level and in class bodies. `LocalVariableDeclaration` is used in blocks and in the initializer of `if` ([2.6.8](#268-if-expressions)).
2. Destructuring declarations are permitted only as local variables, `for` variables, and lambda parameters.
3. Property accessors may be written on the lines after the property, because a semicolon between the property and the accessor is permitted ([2.7.5](#275-property-accessors-after-a-semicolon)).
4. If the property has an initializer (`= Expression`), its accessors MUST be on a later line, separated by a semicolon. On the same line, `var count = 0 private set` would continue the initializer as the infix call `0 private set`. Without an initializer, an accessor may be on the same line: `val isEmpty: Boolean get() = size == 0`.
5. In `val A.B.x`, the receiver type and the property name are determined as for functions ([2.4.1](#241-functions)): the property name is the last identifier, and the receiver type ends at the last `.` before it.
6. **[Open]** How an accessor refers to the backing field (Kotlin's `field`) is specified in chapter 7, and is not yet decided.

```kotlin
const val MOD = 998_244_353
val Int.isEven: Boolean
    get() = this % 2 == 0
var count = 0
    private set
val (q, r) = divmod(a, b)     // only in a block (rule 2)
```

### 2.4.4 Classes and interfaces

```
ClassDeclaration          = ( "class" | "interface" ) identifier [ TypeParameters ]
                            [ PrimaryConstructor ] [ ":" SupertypeList ] [ TypeConstraints ]
                            [ ClassBody | EnumClassBody ] .
PrimaryConstructor        = [ Modifiers "constructor" ] ClassParameters .
ClassParameters           = "(" [ ClassParameter { "," ClassParameter } [ "," ] ] ")" .
ClassParameter            = ClassParameterModifiers [ "val" | "var" ] identifier ":" Type [ "=" Expression ] .
ClassParameterModifiers   = { Annotation | Modifier | "vararg" } .
SupertypeList             = Supertype { "," Supertype } .
Supertype                 = UserType [ ValueArguments ] .
ClassBody                 = "{" ClassMemberList "}" .
ClassMemberList           = { ";" } [ ClassMember { Semi ClassMember } [ Semi ] ] .
ClassMember               = Modifiers ( ClassDeclaration | FunctionDeclaration
                                      | PropertyDeclaration | SecondaryConstructor )
                          | AnonymousInitializer .
SecondaryConstructor      = "constructor" FunctionValueParameters
                            [ ":" ConstructorDelegationCall ] [ Block ] .
ConstructorDelegationCall = ( "this" | "super" ) ValueArguments .
AnonymousInitializer      = "init" Block .
EnumClassBody             = "{" [ EnumEntries ] [ ";" ClassMemberList ] "}" .
EnumEntries               = EnumEntry { "," EnumEntry } [ "," ] .
EnumEntry                 = { Annotation { ";" } } identifier [ ValueArguments ] [ ClassBody ] .
```

Rules:

1. `EnumClassBody` is used if and only if the modifiers include `enum`. Enum entries MUST be separated by commas. Because a semicolon is inserted after the last entry when it ends a line, members may follow the entries on the next line without an explicit `;`.
2. The `:` that begins the supertype list MUST be on the same line as the end of the part of the header before it: the primary constructor, or else the type parameter list, or else the class name.
3. A class declared inside a class body is a nested class. **[Open]** Inner classes (Kotlin's `inner`), object declarations and companion objects (`object`, `companion`), and delegation (`by`) are not yet part of the language.
4. In the parameters of a class, `vararg` may come before or after the other modifiers, as in Kotlin. In any parameter, `vararg` MUST NOT appear more than once.

```kotlin
data class Point(val x: Int, val y: Int)

sealed class ConfigError {
    data class NotFound(val path: String) : ConfigError()
    data class Invalid(val line: Int) : ConfigError()
}

enum class Dir(val dx: Int, val dy: Int) {
    UP(0, -1), DOWN(0, 1),
    LEFT(-1, 0), RIGHT(1, 0)
    fun opposite(): Dir = when this {
        UP -> DOWN
        DOWN -> UP
        LEFT -> RIGHT
        RIGHT -> LEFT
    }
}
```

### 2.4.5 Test declarations

```
TestDeclaration = "test" StringLiteral Block .
```

A test declaration may appear only at the top level. Its string literal MUST NOT contain templates. The meaning of tests is specified in [10.4](10-program-execution.md#104-tests).

```kotlin
test "lowerBound returns the first index not less than x" {
    assert(listOf(1, 3, 3, 5).lowerBound(3) == 1)
}
```

## 2.5 Types

```
Type                   = FunctionType | NonFunctionType .
NonFunctionType        = ( UserType | ParenthesizedType ) [ "?" ] .
ParenthesizedType      = "(" Type ")" .
UserType               = SimpleUserType { "." SimpleUserType } .
SimpleUserType         = identifier [ TypeArguments ] .
TypeArguments          = "<" TypeProjection { "," TypeProjection } [ "," ] ">" .
TypeProjection         = [ "in" | "out" ] Type | "*" .
FunctionType           = [ ReceiverType "." ] FunctionTypeParameters "->" Type .
FunctionTypeParameters = "(" [ FunctionTypeParameter { "," FunctionTypeParameter } [ "," ] ] ")" .
FunctionTypeParameter  = [ identifier ":" ] Type .
```

Rules:

1. `(A) -> B` is a function type. `(A)` not followed by `->` is a parenthesized type.
2. `->` in a function type is right-associative: `(A) -> (B) -> C` is `(A) -> ((B) -> C)`.
3. A nullable function type is written with parentheses: `(() -> Unit)?`. Without them, `() -> Unit?` is a function returning `Unit?`.
4. In `A.B.(C) -> D`, the receiver type is `A.B`.
5. **[Open]** Definitely non-nullable types (Kotlin's `T & Any`) and tuple types (for multiple return values, see `docs/PLAN.md`) are not yet part of the language. `&` is not a token ([1.7](01-lexical-structure.md#17-operators-and-punctuation)).

```kotlin
Int    String?    Map<String, List<Int>>    Array<Int32>    java.util.List<String?>?
(Int, Int) -> Int    StringBuilder.() -> Unit    (() -> Unit)?    Comparable<in T>    List<*>
```

## 2.6 Statements and expressions

### 2.6.1 Blocks and statements

```
Block         = "{" StatementList "}" .
StatementList = { ";" } [ Statement { Semi Statement } [ Semi ] ] .
Statement     = LocalDeclaration | Assignment | LoopStatement | Expression .
LocalDeclaration = Modifiers ( ClassDeclaration | FunctionDeclaration | LocalVariableDeclaration ) .
```

Rules:

1. A statement that begins with an annotation, `val`, `var`, `fun`, `class`, or `interface`, or with a modifier as determined by [2.7.6](#276-soft-keywords-as-modifiers), is a `LocalDeclaration`.
2. There is no block statement. A `{` at the beginning of a statement begins a lambda literal, as in Kotlin, and an expression statement consisting of a lambda literal is a compile-time error because its value is not used (chapter 6). To introduce a scope, use `run { ... }`.
3. Which expressions may be used as statements is specified in chapter 6. The grammar permits any expression.

### 2.6.2 Assignments

```
Assignment           = AssignableExpression AssignmentOperator Expression .
AssignmentOperator   = "=" | "+=" | "-=" | "*=" | "/=" | "%=" | "&+=" | "&-=" | "&*=" .
AssignableExpression = identifier
                     | PostfixExpression MemberSuffix
                     | PostfixExpression IndexSuffix
                     | "(" AssignableExpression ")" .
```

Assignments are statements, not expressions. `a = b = c` and `if x = f() { ... }` are compile-time errors. An assignment may appear wherever a `Statement` may, including as the body of a `when` entry and as the last statement of a lambda, but it has no value.

The operand of a prefix or postfix `++` or `--` MUST be an `AssignableExpression`.

As in Kotlin, the target may use `?.`: `a?.b = c`. Its meaning, which depends on the type of `a` as for any `?.`, is specified in chapter 6.

```kotlin
x = 1
count[w] += 1
p.next = q
h &*= 31
```

### 2.6.3 Loops

```
LoopStatement    = [ label ] ( ForStatement | WhileStatement | DoWhileStatement ) .
ForStatement     = "for" ForVariable "in" Condition Block .
ForVariable      = ( identifier | "_" ) [ ":" Type ] | DestructuringDeclaration .
WhileStatement   = "while" Condition Block .
DoWhileStatement = "do" Block "while" Condition .
```

Rules:

1. Loops are statements, not expressions.
2. The body of every loop is a `Block`. The braces cannot be omitted, even for a single statement.
3. `Condition` is an expression parsed in condition mode ([2.7.1](#271-condition-mode)).
4. The `while` of a `do`-`while` statement MUST be on the same line as the `}` of its body ([1.5.3](01-lexical-structure.md#153-consequences-informative)).
5. There is no C-style `for` loop with an initializer, condition, and update.

```kotlin
for i in 0 ..< n { }
for (i, a) in xs.withIndex() { }
outer@ for i in 0 ..< n {
    for j in 0 ..< m {
        if a[i][j] == 0 { continue@outer }
    }
}
while l < r { }
do {
    x = next(x)
} while x != 0
```

### 2.6.4 Expressions and precedence

```
Expression       = Disjunction [ ElseClause ] .
ElseClause       = "else" Block .
Disjunction      = Conjunction { "||" Conjunction } .
Conjunction      = Equality { "&&" Equality } .
Equality         = Comparison { ( "==" | "!=" | "===" | "!==" ) Comparison } .
Comparison       = NamedCheck [ ( "<" | ">" | "<=" | ">=" ) NamedCheck ] .
NamedCheck       = Elvis { ( "in" | "!in" ) Elvis | ( "is" | "!is" ) Type } .
Elvis            = InfixCall { "?:" InfixCall } .
InfixCall        = Range { identifier Range } .
Range            = Additive { ( ".." | "..<" ) Additive } .
Additive         = Multiplicative { ( "+" | "-" | "&+" | "&-" ) Multiplicative } .
Multiplicative   = AsExpression { ( "*" | "/" | "%" | "&*" ) AsExpression } .
AsExpression     = PrefixExpression { ( "as" | "as?" ) Type } .
PrefixExpression = { PrefixOperator } PostfixExpression .
PrefixOperator   = "-" | "+" | "!" | "++" | "--" .
```

The precedence follows Kotlin, with the wrapping operators placed beside their checked counterparts. From highest to lowest:

| Precedence | Kind | Operators | Associativity |
| --- | --- | --- | --- |
| 1 | Postfix | `++` `--` `!!` `?` `.` `?.` `::` call, index | left |
| 2 | Prefix | `-` `+` `!` `++` `--` | right |
| 3 | Type cast | `as` `as?` | left |
| 4 | Multiplicative | `*` `/` `%` `&*` | left |
| 5 | Additive | `+` `-` `&+` `&-` | left |
| 6 | Range | `..` `..<` | left |
| 7 | Infix function | `shl`, `and`, `to`, any identifier | left |
| 8 | Elvis | `?:` | left |
| 9 | Named checks | `in` `!in` `is` `!is` | left |
| 10 | Comparison | `<` `>` `<=` `>=` | none |
| 11 | Equality | `==` `!=` `===` `!==` | left |
| 12 | Conjunction | `&&` | left |
| 13 | Disjunction | `\|\|` | left |
| 14 | Error fallback | `else { ... }` | none |

Rules:

1. Comparison is non-associative: `a < b < c` is a compile-time error.
2. Because infix functions bind more tightly than comparison and equality, `x and 1 == 0` is `(x and 1) == 0`, and `a shl 1 + b` is `a shl (1 + b)`, as in Kotlin. A conforming implementation MAY warn about the second form.
3. Prefix `-` binds less tightly than postfix operators: `-x.abs()` is `-(x.abs())`, and `-2.pow(3)` is `-(2.pow(3))`.
4. There is no conditional operator `c ? a : b`. Use an `if` expression.
5. `!!` is always the postfix operator, never two prefix `!` operators: `!!x` is a compile-time error. Write `! !x` or `!(!x)`.
6. The right operand of `is` and `!is` is a type, so an operator that binds more tightly cannot follow it: `x is A to b` and `x is A ?: b` are compile-time errors. Write `(x is A) to b`.

```kotlin
a + b * c          // a + (b * c)
x ?: y + 1         // x ?: (y + 1)
i in 0 ..< n       // i in (0 ..< n)
-x as Int          // (-x) as Int
!xs.isEmpty() && done    // (!(xs.isEmpty())) && done
```

### 2.6.5 The `else` clause

`Expression ElseClause` evaluates the expression, which must have a `Result` type, and evaluates the block only if the result is a failure. Its meaning, including that of `it` in the block, is specified in [9.1.4](09-error-handling.md#914-the-else-clause).

Rules:

1. The `else` clause has the lowest precedence of all expression forms. `val x = a ?: b else { ... }` applies the `else` clause to `a ?: b`.
2. An expression has at most one `else` clause. `a else { } else { }` is a compile-time error.
3. An `else` that follows the block of an `if` expression always belongs to that `if` ([2.7.4](#274-else-after-an-if-block)).
4. In condition mode, an `else` clause is not permitted at the top nesting level ([2.7.1](#271-condition-mode)). It is permitted, for example, inside parentheses.

```kotlin
val text = readFile(path) else { return Err(ConfigError.NotFound(path)) }
```

### 2.6.6 Postfix expressions

```
PostfixExpression = PrimaryExpression { PostfixSuffix } .
PostfixSuffix     = "++" | "--" | "!!" | "?"
                  | CallSuffix | IndexSuffix | MemberSuffix | ReferenceSuffix .
CallSuffix        = [ TypeArguments ] ( ValueArguments [ TrailingLambda ] | TrailingLambda ) .
TrailingLambda    = [ label ] LambdaLiteral .
ValueArguments    = "(" [ ValueArgument { "," ValueArgument } [ "," ] ] ")" .
ValueArgument     = [ identifier "=" ] [ "*" ] Expression .
IndexSuffix       = "[" Expression { "," Expression } [ "," ] "]" .
MemberSuffix      = ( "." | "?." ) identifier .
ReferenceSuffix   = [ TypeArguments ] "::" ( identifier | "class" ) .
```

Rules:

1. Where line terminators cause semicolon insertion (outside `( )`, `[ ]`, and template `${ }`), a postfix suffix must begin on the same line as the expression it follows, except for `.` and `?.`, which are continuation tokens and may begin the next line. For example, in a block, `f` followed by `(x)` on the next line is two statements, but inside parentheses it is the call `f(x)`.
2. `?` is the postfix error propagation operator. `?.` is a single token ([1.7.2](01-lexical-structure.md#172-ambiguity-with-)), and its meaning (safe call or propagation followed by member access) depends on the type of its left operand (chapter 5). Syntactically both are postfix suffixes.
3. A call has at most one trailing lambda. A lambda literal that immediately follows `ValueArguments` always belongs to the same `CallSuffix`: `f() { x }` is one call of `f` with a trailing lambda, never a call of the result of `f()`. A `CallSuffix` that consists only of a trailing lambda MUST NOT directly follow another `CallSuffix`: `f { a } { b }` and `f() { a } { b }` are compile-time errors, as in Kotlin.
4. A `CallSuffix` or `ReferenceSuffix` with `TypeArguments` may follow only an identifier: a `PrimaryExpression` that is an identifier, or a `MemberSuffix`. `(f)<T>()` and `f()<T>()` are compile-time errors. The `TypeArguments` are subject to [2.7.2](#272-type-arguments-in-expressions).
5. In a `ValueArgument`, `identifier "="` makes a named argument, and `*` is the spread operator.

```kotlin
xs.map { it * 2 }.filter { it > 0 }
Array<Int>(n) { it * it }
catching<IOException> { Files.readString(p) }
parseHeader(text)?.host
m[key]++
String::length
xs.forEach lit@{ if it == 0 { return@lit } }
```

### 2.6.7 Primary expressions

```
PrimaryExpression       = ParenthesizedExpression | identifier | Literal | StringLiteral
                        | CallableReference | LambdaExpression | AnonymousFunction
                        | ThisExpression | SuperExpression
                        | IfExpression | WhenExpression | JumpExpression .
ParenthesizedExpression = "(" Expression ")" .
Literal                 = int_literal | bigint_literal | float_literal | char_literal
                        | "true" | "false" | "null" .
CallableReference       = "::" identifier .
ThisExpression          = "this" [ label_reference ] .
SuperExpression         = "super" [ "<" Type ">" ] | "super" label_reference .
```

`this@Outer` is the keyword `this` followed by the label reference token `@Outer` ([1.7.3](01-lexical-structure.md#173-labels-and-annotations)).

A `PostfixExpression` whose `PrimaryExpression` is an `IfExpression`, a `WhenExpression`, or a `JumpExpression` MUST NOT have any `PostfixSuffix`. To apply a suffix to the value of an `if` or `when` expression, enclose it in parentheses: `(if c { a } else { b }).size`. Therefore `if c { x } { y }` is not a call of the `if` expression's value with a trailing lambda, but a compile-time error (two expressions on one line).

### 2.6.8 `if` expressions

```
IfExpression = "if" [ LocalVariableDeclaration ";" ] Condition Block
               [ "else" ( Block | IfExpression ) ] .
Condition    = Expression .   /* parsed in condition mode, see 2.7.1 */
```

Rules:

1. The condition is not enclosed in parentheses, and both branches are `Block`s. `else` may be followed only by a block or by another `if`.
2. The optional initializer before `;` is a local variable declaration (`val` or `var`, including a destructuring declaration). Other statements, such as assignments and calls, are not permitted there. The variables it declares are in scope in the condition and in all branches (chapter 6). As in Go, the `;` may be an inserted semicolon, so an initializer on one line followed by the condition on the next line is valid. The formatter puts them on one line.
3. The initializer and the condition are both parsed in condition mode.
4. `else` MUST be on the same line as the `}` before it ([1.5.3](01-lexical-structure.md#153-consequences-informative)).
5. `if (c) { ... }` is valid, because `(c)` is a parenthesized expression. `if (c) f()` is a compile-time error, because the body is not a block.

```kotlin
if x > 0 { println("positive") }
if val v = users.get(id); v != null {
    println(v.name)
} else if n == 0 {
    println("empty")
} else {
    println("missing")
}
val sign = if x >= 0 { 1 } else { -1 }
```

### 2.6.9 `when` expressions

```
WhenExpression = "when" [ WhenSubject ] "{" WhenEntryList "}" .
WhenSubject    = [ "val" identifier [ ":" Type ] "=" ] Condition .
WhenEntryList  = { ";" } [ WhenEntry { Semi WhenEntry } [ Semi ] ] .
WhenEntry      = WhenCondition WhenGuard "->" ControlStructureBody
               | WhenCondition { "," WhenCondition } [ "," ] "->" ControlStructureBody
               | "else" "->" ControlStructureBody .
WhenCondition  = Expression
               | ( "in" | "!in" ) Expression
               | ( "is" | "!is" ) Type .
WhenGuard      = "if" Expression .
ControlStructureBody = Block | Statement .
```

Rules:

1. If `{` follows `when` directly, the `when` has no subject. Otherwise the subject is parsed in condition mode, and the first `{` after it begins the entries.
2. Entries are separated by semicolons, so each entry normally starts on a new line.
3. If the body of an entry begins with `{`, it is a `Block`, not a lambda literal (as in Kotlin).
4. A guard (`is Ok if r.value > 0 ->`) follows Kotlin 2.2. A guard is permitted only in a `when` with a subject, only on an entry with a single condition, and not on the `else` entry.
5. A `when` has at most one `else` entry, and it MUST be the last entry.
6. A line break inside the conditions of an entry, or before `->`, is permitted only after a token that does not cause semicolon insertion (such as `,` or `||`). A line break directly before `->` inserts a semicolon after the condition.

```kotlin
when x {
    0 -> println("zero")
    1, 2 -> println("small")
    in 3 ..< 10 -> println("medium")
    else -> {
        println("large")
    }
}

when val r = loadConfig("app.conf") {
    is Ok -> start(r.value)
    is Err -> report(r.error)
}

val sign = when {
    x < 0 -> -1
    else -> 1
}
```

### 2.6.10 Jump expressions

```
JumpExpression = "return" [ label_reference ] [ Expression ]
               | "break" [ label_reference ]
               | "continue" [ label_reference ] .
```

Rules:

1. Jump expressions are expressions (of type `Nothing`, chapter 3), so they can be used as operands: `val v = x ?: return`.
2. `return` takes an expression if and only if the next token can begin an expression. The expression is the longest `Expression` that can be parsed from that token: `return a + b` is `return (a + b)`, never `(return a) + b`. A line break after `return` inserts a semicolon, so the expression on the next line is a separate statement. In condition mode, `{` does not begin an expression ([2.7.1](#271-condition-mode)).
3. `break @outer`, with whitespace before `@`, is a compile-time error ([1.7.3](01-lexical-structure.md#173-labels-and-annotations)).

### 2.6.11 Lambdas and anonymous functions

```
LambdaExpression  = [ label ] LambdaLiteral .
LambdaLiteral     = "{" [ [ LambdaParameters ] "->" ] StatementList "}" .
LambdaParameters  = LambdaParameter { "," LambdaParameter } [ "," ] .
LambdaParameter   = ( identifier | "_" ) [ ":" Type ] | DestructuringDeclaration [ ":" Type ] .
AnonymousFunction = "fun" [ ReceiverType "." ] FunctionValueParameters [ ":" Type ] FunctionBody .
```

Rules:

1. A lambda literal has a parameter list if and only if a `->` follows a sequence of tokens that matches `LambdaParameters`. `{ -> 42 }` is a lambda with an explicitly empty parameter list.
2. The last parameter and `->` MUST be on the same line; otherwise a semicolon is inserted after the parameter. The parameter list may span lines if each line ends with `,`.
3. A statement that begins with `fun` is a function declaration, never an anonymous function.

```kotlin
{ a, b -> a + b }
{ (k, v) -> "$k=$v" }
{ _, v -> v }
fun(x: Int): Int { return x * 2 }
```

### 2.6.12 String literals

```
StringLiteral = /* an escaped string or raw string token, 1.8.7 */ .
```

String literal tokens are specified in [1.8.7](01-lexical-structure.md#187-string-literals) and [1.8.8](01-lexical-structure.md#188-string-templates). Syntactically:

- A template `$name` is the expression `name`, and `$this` is the expression `this`.
- A template `${ ... }` contains exactly one `Expression`, parsed in normal mode (not in condition mode) even when the string literal appears in a condition.

## 2.7 Disambiguation

### 2.7.1 Condition mode

The following expressions are parsed in *condition mode*:

- the condition of `if`, and the initializer of an `if`
- the condition of `while` and of `do`-`while`
- the expression after `in` in `for`
- the subject of `when`, including its initializer

In condition mode, the following restrictions apply at the *top nesting level* of the expression, that is, everywhere except inside `( )`, `[ ]`, a template `${ }`, and the blocks and entry lists of nested `if` and `when` expressions and anonymous functions:

1. A `CallSuffix` MUST NOT have a trailing lambda.
2. A primary expression MUST NOT be a lambda literal.
3. An `else` clause ([2.6.5](#265-the-else-clause)) MUST NOT appear.

Consequently, a `{` at the top nesting level of a condition ends the condition and begins the body (or, for `when`, the entries), unless it begins the block of a nested `if` or `when` expression or the body of an anonymous function that the condition contains. A program that intended a trailing lambda gets a compile-time error, not a different meaning. To use a lambda in a condition, enclose the call in parentheses, or pass the lambda inside the argument list.

```kotlin
if xs.any { it > 0 } { }      // error: "{ it > 0 }" is parsed as the body
if (xs.any { it > 0 }) { }    // OK
if xs.any({ it > 0 }) { }     // OK
for x in xs.filter { it > 0 } { }   // error
while dq.isNotEmpty() { }     // OK: no lambda
```

A conforming implementation SHOULD detect the error case (a body followed by another block) and suggest the parenthesized form.

The restriction also applies to `do`-`while`, whose condition is not followed by a body, so that the rule is the same for every loop.

### 2.7.2 Type arguments in expressions

In an expression, `<` after a primary expression that is an identifier, or after a `MemberSuffix` ([2.6.6](#266-postfix-expressions), rule 4), can begin either type arguments (`emptyList<Int>()`) or a comparison (`a < b`). The parser decides as follows:

1. If the tokens starting at `<` can be parsed as `TypeArguments`, and the token after the closing `>` is `(`, `::`, or (outside condition mode at the top nesting level) `{` or a label followed by `{`, then `<` begins type arguments.
2. Otherwise, `<` is the comparison operator.

This rule looks ahead an unbounded number of tokens. It means that `f(a < b, c > (d))` is a call of `f` with one argument, the generic call `a<b, c>(d)`, as in Kotlin and C#. To write two comparisons, use parentheses: `f((a < b), (c > d))`.

### 2.7.3 Closing `>` and `>=`

When the parser is parsing a `Type`, `TypeArguments`, or `TypeParameters` and expects the closing `>`, a `>=` token is treated as `>` followed by `=`. Therefore `val xs: List<Int>= emptyList()` is valid. A conforming implementation MAY warn about the missing space.

Nested type arguments need no such rule, because `>>` is always two `>` tokens ([1.7.1](01-lexical-structure.md#171-bitwise-operators)).

### 2.7.4 `else` after an `if` block

After the `Block` of an `if` expression, an `else` token always begins the `else` branch of that `if`. It is never parsed as an `else` clause ([2.6.5](#265-the-else-clause)) applied to the `if` expression. An `if` or `when` expression that is not enclosed in parentheses MUST NOT be followed by an `else` clause, for the same reason that it cannot be followed by a postfix suffix ([2.6.7](#267-primary-expressions)). Therefore `if c { a } else { b } else { d }` is a compile-time error. To apply an `else` clause to the value of an `if` or `when` expression, enclose it in parentheses.

Similarly, in a `when` entry list, `else` at the beginning of an entry begins the `else` entry.

### 2.7.5 Property accessors after a semicolon

In a `PropertyDeclaration` (at the top level or in a class body), if the property is followed by semicolons and then by `Modifiers` and the soft keyword `get` or `set`, the accessor belongs to the property. This is unambiguous because no other top-level declaration or class member begins with `get` or `set`.

Local variable declarations have no accessors, so in a block, `get()` on the line after a `val` is an ordinary call.

### 2.7.6 Soft keywords as modifiers

At the beginning of a top-level declaration, a class member, a property accessor, or a statement, an identifier that is a `Modifier` soft keyword begins a sequence of `Modifier` soft keywords and annotations, which continues as far as possible. Semicolons after an annotation belong to the sequence ([2.3](#23-annotations-and-modifiers)). The soft keywords in the sequence are modifiers if the next token after it is one of the following:

- `fun`, `val`, `var`, `class`, or `interface`
- in a class body, the soft keyword `constructor`
- after a property at the top level or in a class body, the soft keyword `get` or `set` ([2.7.5](#275-property-accessors-after-a-semicolon))

Otherwise the identifier is an ordinary identifier. As a statement, `data get key` and `open data x` are therefore infix calls, while `data infix fun f() { }` is a function declaration with two modifiers. A statement that begins with an annotation is always a declaration ([2.6.1](#261-blocks-and-statements)), so `@A data get key` is a compile-time error.

After the name and the type parameters of a class, a sequence of modifiers and annotations that is followed by `constructor` belongs to the primary constructor.

In a parameter list (`ClassParameter`, `FunctionValueParameter`, and the parameter of a setter), a modifier soft keyword or `vararg` is a modifier unless the next token is `:`. Therefore `private val x: Int` and `vararg xs: Int` have modifiers, while `data: Int` and `vararg: Int` are parameters named `data` and `vararg`. Only a `ClassParameter` can have modifiers other than `vararg`, so `fun f(private x: Int)` is a compile-time error.

```kotlin
data class P(val x: Int)   // "data" is a modifier
val data = load()          // "data" is a variable name
data.forEach { }           // "data" is an identifier
data get key               // "data" is an identifier: an infix call of "get"
open data x                // "open" is an identifier: an infix call of "data"
```

The other soft keywords are recognized only in the positions where they appear in the grammar: `file` (after `@` in a file annotation), `get` and `set` (property accessors), `init` and `constructor` (class members), `where` (type constraints), `out` and `reified` (type parameters and projections), `vararg` (parameters), and `test` (top-level test declarations). Everywhere else they are ordinary identifiers.

### 2.7.7 Nullable types and postfix `?`

In a `Type`, a `?` after the type always makes the type nullable. Therefore `x as Result<A, E>?` casts to a nullable type. To apply postfix `?` to the result of a cast, use parentheses: `(x as Result<A, E>)?`.

### 2.7.8 `?.` after a nullable receiver type

By longest match, `String?.` is the tokens `String` and `?.`. Where the grammar expects `ReceiverType "."`, a `?.` token that follows the receiver type is treated as `?` followed by `.`. This applies to the receivers of function declarations, property declarations, anonymous functions, and function types.

```kotlin
fun String?.orEmpty(): String = this ?: ""
val Int?.isPresent: Boolean get() = this != null
val f: String?.() -> Int = { this?.length ?: 0 }
```

In a function type, the split is made only when the token after `?.` is `(`, so that the `.` begins `FunctionTypeParameters`.

### 2.7.9 `->` after a parenthesized type

In a `Type`, a `->` after a `)` that can end `FunctionTypeParameters` always continues a function type, also where a `->` can follow the type: in the condition of a `when` entry, including the types after `is` and `as` in an expression ([2.6.9](#269-when-expressions)) and in a lambda parameter ([2.6.11](#2611-lambdas-and-anonymous-functions)). Therefore the entry `is (A) -> 1` and the lambda `{ x: (A) -> b }` are compile-time errors: what follows the `->` is read as the result type, and no `->` is left after it. Write `is A -> 1` and `{ x: A -> b }`. A function type in these positions is followed by a second `->`: `{ f: (A) -> B -> f(a) }`. Enclosing it in parentheses does not end it, because `((A) -> B) ->` begins a function type again.

A conforming implementation SHOULD suggest removing the parentheses.

## 2.8 Interaction with semicolon insertion (informative)

This section reviews the semicolon insertion rule of chapter 1 against this grammar, as announced by the [Provisional] note in [1.5.3](01-lexical-structure.md#153-consequences-informative).

**Why `>`, `*`, and `?` are in the insertion list.** Many constructs end with these tokens at the end of a line, and need a semicolon there:

| Token at line end | Constructs |
| --- | --- |
| `>` | `val m: Map<String, Int>`, `fun f(): List<Int>` without body, `class Box<T>` without body |
| `*` | `import java.util.*` |
| `?` | `var s: String?`, `val v = parse(x)?` |

The lexer cannot tell whether `>` closes type arguments or is a comparison, so the rule cannot be made context-sensitive. Removing `>` or `*` from the list would require an explicit `;` after every such line. The cost of keeping them is that a comparison or a multiplication cannot be split after the operator, which is rare and always reported as an error. The rule is therefore retained.

**Why the continuation tokens are not extended.** Other tokens that cannot begin a statement were considered as continuation tokens:

- `else`: not possible. In a `when`, an entry `0 -> f()` followed by an entry `else -> g()` on the next line needs the inserted semicolon after `f()`. If `else` were a continuation token, `f() else` would be parsed as an `else` clause.
- `->`, `as`, `as?`, `:`: possible, but they would only allow styles that Kotlin code does not use (`->` or `: Supertype` at the beginning of a line). They are not added, to keep the list short.

**Constructs that cannot be split across lines.** As a consequence of the rule, the following have to be on one line (or the line has to end with a token that is not in the insertion list, such as `,` or `<`):

- a type parameter or type argument list whose line ends with an identifier, `>`, or `?`. For example, `class Pair<` on one line and `A, B>` on the next is valid, but `class Pair<A,` followed by `B` on its own line and `>` on the next is not, because a semicolon is inserted after `B`. This is because `<` is not a bracket for the bracket stack.
- the last parameter and `->` of a lambda
- the conditions and `->` of a `when` entry
- the end of a class header and `:`, and the end of a declaration header and `where`
- the end of a function's parameter list and the `:` of its return type, and the end of a secondary constructor's parameter list and its `:`
- a property with an initializer and its accessors cannot be on one line (see [2.4.3](#243-properties-and-local-variables))
- a modifier and the declaration it modifies

## 2.9 Constructs not in the grammar (informative)

The following constructs are not part of the grammar. Some are under consideration (see `docs/PLAN.md`), and some are excluded by design.

| Construct | Status |
| --- | --- |
| Statements at the top level of a file (script form) | not part of the language ([2.2](#22-source-files)) |
| `x := 3` short variable declaration | [Open]. `:=` is not a token; it is `:` followed by `=` |
| `defer`, `go`, `select` | [Open] ([1.6.2](01-lexical-structure.md#162-soft-keywords)) |
| Tuple types and multiple return values | [Open] |
| `object` declarations and expressions, companion objects | [Open]. `object` is a hard keyword |
| `typealias`, inner classes, delegation (`by`), `lateinit`, backing `field` | [Open] |
| `final`, `noinline`, `crossinline`, `tailrec` | [Open] |
| `annotation class`, `value class`, `fun interface` | [Open] |
| `suspend` | Excluded (coroutines are a non-goal, see `docs/PLAN.md`) |
| Annotations on expressions, use-site targets other than `file` | [Open] |
| `T & Any` | [Open] |
| `try`, `catch`, `finally`, `throw` | Excluded (chapter 9) |
| Block statements `{ ... }` | Excluded ([2.6.1](#261-blocks-and-statements)) |
| `if`, `for`, `while` bodies without braces | Excluded |
| C-style `for (init; cond; update)` | Excluded |
| Conditional operator `c ? a : b` | Excluded |
| Assignment as an expression | Excluded |

## 2.10 Diagnostics for common mistakes (informative)

In addition to [1.9](01-lexical-structure.md#19-diagnostics-for-common-mistakes-informative), a conforming implementation SHOULD give targeted error messages for at least the following:

| Input | Message should explain |
| --- | --- |
| `if (c) f()`, `while (c) f()` | the body must be a block: `if c { f() }` |
| `for (x in xs) { }` | remove the parentheses: `for x in xs { }` |
| `if xs.any { it > 0 } { }` | a trailing lambda in a condition must be parenthesized |
| `{ ... }` as a statement | there is no block statement; use `run { ... }` if a scope is needed |
| `x ?: throw e` | use `panic(...)` or return an `Err` |
| `object : Runnable { ... }` | object expressions are not yet supported; use a lambda (SAM conversion) or a class |
| `a > > b`, `a < < b` (adjacent `>` or `<` in an expression) | use `shr`, `shl` |
| `fun f()` followed by `{` on the next line | `{` must be on the same line as the header |
| a modifier on its own line | put the modifier on the same line as the declaration |
| `a = b = c`, `if x = f() { }` | assignment is a statement, not an expression |
| `c ? a : b` | use `if c { a } else { b }` |
