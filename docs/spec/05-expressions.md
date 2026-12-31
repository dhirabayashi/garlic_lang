# 5. Expressions

This chapter specifies the types and the evaluation of expressions. The syntax of expressions is specified in [2.6](02-syntax.md#26-statements-and-expressions).

The following related topics are specified elsewhere: literals and operators of the numeric types, `Char`, and `Boolean` (chapter [4](04-conversions.md)), statements, loops, and assignment (chapter 6), declarations, visibility, imports, and the scope of names (chapter 7), the types of Java members (chapter 8), and postfix `?`, the `else` clause, and panics (chapter 9).

## 5.1 Evaluation

### 5.1.1 Order of evaluation

Evaluating an expression either *completes normally* with a value, or *completes abruptly* because of a jump (`return`, `break`, `continue`), a propagated error ([9.1.2](09-error-handling.md#912-postfix-)), or a panic. If a part of an expression completes abruptly, the remaining parts are not evaluated.

The parts of an expression are evaluated from left to right, in the order in which they are written, and each is evaluated once, unless this specification says otherwise:

1. The operands of a binary operator are evaluated before the operation is performed, except for `&&`, `||`, and `?:`. This includes `in`: in `a in b`, `a` is evaluated first.
2. In a call, the receiver is evaluated first, then the arguments in the order in which they are written, even if they are named, and then the default values of omitted parameters in the order of the parameters.
3. In `a[i, j]`, `a` is evaluated first, then `i`, and then `j`. Only then is the index checked.

An implementation MAY evaluate in a different order, or omit an evaluation, only if the program's observable behavior does not change.

### 5.1.2 The value of a block

The value of a block that is a branch of an `if`, an entry of a `when`, the block of an `else` clause ([9.1.4](09-error-handling.md#914-the-else-clause)), or the body of a lambda literal is determined by its last statement:

- If the last statement is an expression, the block has the value and the type of that expression.
- Otherwise, including if the block is empty or ends with a declaration, an assignment, or a loop, the value is `Unit`, and so is the type.

If the end of the block cannot be reached ([6.1.2](06-statements.md#612-reachability)), for example because a statement in it has the type `Nothing`, the type of the block is `Nothing`.

### 5.1.3 Expected types

The *expected type* of an expression is determined by its context:

| Context | Expected type |
| --- | --- |
| initializer of a variable or property with a declared type | the declared type |
| right side of `=` | the type of the target |
| argument of a call | the type of the parameter, after type arguments have been substituted ([5.6](#56-type-argument-inference)). For a `vararg` parameter, see [5.5.1](#551-arguments-and-parameters) |
| expression of `return`, or expression body of a function with a declared return type | the return type |
| default value of a parameter | the type of the parameter |
| condition of `if`, `while`, `do`-`while`, or an entry of a `when` without a subject, guard, operand of `&&` and `\|\|` | `Boolean` |
| index of an array or a `String` | `Int` |
| index of a map of the standard library ([5.4.5](#545-index-expressions)) | the key type |
| expression in parentheses | that of the whole expression |
| last expression of a block whose value is used | that of the construct to which the block belongs |
| left operand of `?:` | `T?`, if that of the whole expression is `T`, subject to [5.4.4](#544-) |
| right operand of `?:` | that of the whole expression |

In all other contexts, including the operands of other operators, such as `!`, and the receiver of a call, there is no expected type. For the operand of postfix `?` and of an `else` clause, there are only constraints for the inference of type arguments ([9.1.2](09-error-handling.md#912-postfix-), [9.1.4](09-error-handling.md#914-the-else-clause)).

If there is an expected type `T`, the type of the expression MUST be a subtype of `T`, or the expression MUST be convertible to `T` by widening ([4.3](04-conversions.md#43-implicit-conversions)) or by SAM conversion ([5.14.4](#5144-sam-conversion)). Otherwise it is a compile-time error. An expression for which this holds is *assignable* to `T`.

The expected type `Unit` of the last expression of a lambda body is an exception: the value of that expression is discarded, and it need not be assignable to `Unit` ([5.14.2](#5142-the-body)).

## 5.2 Names and receivers

### 5.2.1 Simple names

An identifier used as an expression denotes a variable, a parameter, or a property. The declaration is found by searching the following, in this order. The first level that contains a declaration with that name is used:

1. the enclosing scopes, from the innermost outward. For a block, function, or lambda, these are its local variables and parameters. For a scope that introduces a receiver (a class body, an extension, or a lambda or anonymous function with a receiver), these are the members of the receiver, and then the extension properties applicable to it. For a class body, the members that are accessed through the name of the class ([5.4.1](#541-)), such as enum entries, are also included
2. explicit imports
3. the declarations of the same package
4. imports with `*`
5. the declarations that are available without an import

If the name cannot be found, or if the level that is used contains several declarations that could be meant, it is a compile-time error. A local variable can be used only after its declaration.

In the arguments of the superclass, the property initializers, and the `init` blocks of a class, the parameters of the primary constructor ([7.7.2](07-declarations.md#772-constructors)) form a scope inside that of the members of the class, as in Kotlin. A parameter without `val` or `var` therefore hides a member with the same name: in `class A(x: Int) { val x: Int = x * 2 }`, the `x` in the initializer is the parameter. A parameter declared with `val` or `var` denotes the property that it declares, except in the arguments of the superclass, where it denotes the parameter, because the property is not yet initialized there ([7.7.3](07-declarations.md#773-initialization)).

### 5.2.2 `this` and `super`

`this` denotes the innermost receiver. `this@L` denotes the receiver introduced by the class `L`, the extension function `L`, or the lambda with the label `L`. As for `return@L` ([5.13](#513-jump-expressions)), a lambda that is an argument of a call of `f`, and has no label of its own, has the label `f`, as in Kotlin. The type of `this` in a class `C` with type parameters is `C<T1, …, Tn>`.

`super` can be used only as the receiver of a member access. `super.m` denotes the implementation of `m` in the direct supertypes of the enclosing class. If more than one direct supertype has an implementation of `m`, `super<S>.m` MUST be used, where `S` is a direct supertype. Accessing an abstract member through `super` is a compile-time error. `super@L` refers to the supertypes of the enclosing class `L`.

## 5.3 String templates

The value of a string literal with templates is the concatenation of its parts. The template expressions are evaluated from left to right. The value `v` of each is converted to a string immediately, before the next template expression is evaluated, as follows:

- `null` is converted to `"null"`.
- Any other value is converted by `v.toString()`. For a primitive type, the result is the same as for its boxed type.

Therefore, if evaluating a later template expression changes the object that an earlier one denotes, the result does not show the change. `"${a}${f()}"` has the same value as `"" + a + f()` ([5.7.2](#572-string-concatenation)).

The type of a template expression can be any type, including a nullable one. An implementation SHOULD warn if it is an array type, because the result does not show the elements.

## 5.4 Member access

### 5.4.1 `.`

In `e.m`, `e` is an expression, a type name, or a package name. How a name before `.` that could be more than one of these is interpreted is specified in chapter 7; a variable takes precedence over a type, and a type over a package.

If `e` is an expression, `m` is a member of its static type, or an extension that is applicable to it. A member takes precedence over an extension ([5.5.2](#552-candidates)). If the type of `e` is nullable, only extensions with a nullable receiver type can be accessed. Any other access is a compile-time error.

If `e` is the name of a type `C`, `m` is one of the declarations that belong to `C` itself and not to its instances: an entry of an enum class, a static field or method of a Java class, a class nested in `C`, or a name that the compiler provides for a built-in type, such as `Int.MAX_VALUE`. `Dir.UP` has the type `Dir`. If `e` is the name of a package, `m` is a top-level declaration of that package. An instance member cannot be accessed through a type name, nor a static member through an expression.

### 5.4.2 `?.`

The term `Result` type is defined in [3.7](03-types.md#37-result). It includes `Ok<T>` and `Err<E>`, so a smart cast from `Result<T, E>` to one of them does not change which of the following rules applies.

The meaning of `e?.m` and `e?.m(...)` depends on the static type `S` of `e`, after smart casts:

1. If `S` is a nullable type whose non-null part is not a `Result` type, it is a *safe call*. `e` is evaluated once. If it is `null`, the value of the whole expression is `null`, and the arguments are not evaluated. Otherwise the result is that of `.m` applied to the non-null value. If the type of the member access is `R`, the type of the safe call is `R?`.
2. If `S` is a `Result` type, it is the same as `(e?).m` or `(e?).m(...)`: an error is propagated from the function, and the member is accessed on the success value ([9.1.2](09-error-handling.md#912-postfix-)). The type is that of the member access, and `null` is not involved.
3. If `S` is a nullable type whose non-null part is a `Result` type, or a type parameter with such a type as a bound, it is a compile-time error.
4. If `S` is any other type parameter that is not a non-null type, rule 1 applies.
5. If `S` is any other non-null type, `?.` means the same as `.`, and the type is `R`. An implementation SHOULD warn.

In a chain, each `?.` is evaluated separately, as in Kotlin. If `a?.b` is `null`, then in `a?.b.c` the access to `.c` is not skipped. It is therefore a compile-time error unless `c` accepts a nullable receiver. Write `a?.b?.c`.

```kotlin
val name = user?.name ?: "anonymous"      // user: User?
val host = parseHeader(text)?.host        // parseHeader returns a Result: propagates an Err
val r: Result<User?, DbError> = find(id)
val n = r?.name                           // error: the success value is a User?
val m = (r?)?.name                        // OK: String?
```

### 5.4.3 `!!`

The operand of `e!!` can have any type `S`. If its value is `null`, the expression panics. Otherwise the result is the value, and its type is the non-null part of `S` ([3.3](03-types.md#33-nullable-types)): `String` for `String?`, and `T & Any` for a type parameter `T` that is not non-null.

An implementation SHOULD warn about each use of `!!`, because `?:`, `?.`, or a smart cast is usually preferable. It SHOULD also warn if the type of the operand is already non-null, in which case `!!` has no effect, except for a value that is `null` in spite of its type ([8.4.9](08-java-interop.md#849-null-checks-of-arguments)).

### 5.4.4 `?:`

In `a ?: b`, `a` is evaluated first. If its value is not `null`, it is the value of the expression, and `b` is not evaluated. Otherwise the value is that of `b`.

If there is an expected type `T`, it is the type of the expression. The non-null part of the type of `a`, and the type of `b`, MUST then be assignable to `T`. The type of `a` as a whole need not be assignable to `T?`: an `Int32` value of `a` is widened after the test for `null`. Otherwise the type is the common supertype ([3.13](03-types.md#313-common-supertype)) of the non-null part of the type of `a` and the type of `b`.

```kotlin
val x: Int32? = ...
val m = x ?: 0           // Int
val n: Int = x ?: 0      // OK: the value of x is widened if it is not null
```

If the type of `a` is non-null, `b` is evaluated only if the value is `null` in spite of its type ([8.4.9](08-java-interop.md#849-null-checks-of-arguments)), and an implementation SHOULD warn. If it is a `Result` type, the warning SHOULD suggest the `else` clause ([9.1.4](09-error-handling.md#914-the-else-clause)).

### 5.4.5 Index expressions

The meaning of `a[i1, …, in]` as a value is:

- if `a` is an array: the element with the index `i1`
- if `a` is a `String`: the code unit with the index `i1`, as a `Char`
- if the type of `a` is a map type of the standard library: the value for the key `i1`, or the zero value of the value type if the key is missing. It is a compile-time error if the value type has no zero value. This is not the same as a call of the function `get` of the map, which returns `null` for a missing key, and which does not exist if the value type is a primitive type
- otherwise: `a.get(i1, …, in)`, where `get` MUST be declared with `operator`

In the first three cases, there MUST be exactly one index. `xs[0, 1]` is a compile-time error if `xs` is an array.

The rules for indices of arrays and strings are specified in [4.8](04-conversions.md#48-indices-and-array-sizes), and the details for maps in the standard library specification. Index expressions as the target of an assignment are specified in chapter 6.

## 5.5 Calls

### 5.5.1 Arguments and parameters

Each argument of a call is assigned to a parameter of the called function:

1. A positional argument is assigned to the parameter at the same position. If that is a `vararg` parameter, it and all the positional arguments after it are assigned to that parameter, up to the first named argument.
2. A named argument `x = e` is assigned to the parameter `x`. A positional argument can follow a named argument only if every argument before it is at the position of its parameter.
3. A trailing lambda is assigned to the last parameter.
4. Exactly one argument MUST be assigned to each parameter, with two exceptions: a parameter with a default value can be omitted, and any number of arguments, including none, can be assigned to a `vararg` parameter. A parameter MUST NOT be assigned both by position and by name.

The value of a parameter `vararg xs: T` is a new array of type `Array<T>` that contains the arguments in order. It is empty if there are none. The expected type of an ordinary argument is `T`. An argument `*a` contributes all the elements of `a`, and the expected type of `a` is `Array<out T>`, or `Array<T>` if `T` is a primitive type. `*` on an argument for any other parameter is a compile-time error. To pass an array to a `vararg` parameter by name, write `xs = *a`.

A default value is evaluated for each call in which the parameter is omitted. It can refer to the parameters before it.

Arguments of Java methods cannot be named, because the names of their parameters are not part of their interface.

```kotlin
fun draw(x: Int, y: Int = x, vararg tags: String, f: () -> Unit) { ... }
draw(1) { }                       // y is 1, tags is empty
draw(1, 2, "a", "b") { }
draw(y = next(), x = next()) { }  // y is evaluated first
draw(1, 2, *names, "z") { }
```

### 5.5.2 Candidates

A call has one of the forms `f(...)`, `e.f(...)`, and `e?.f(...)`. Which function is called is determined at compile time. The candidates are considered in levels.

For a call `e.f(...)` with a receiver expression `e` of type `S`, the levels are:

1. the member functions `f` of `S`
2. the extension functions `f` in the enclosing scopes, from the innermost outward: local extension functions, and extension functions that are members of an implicit receiver
3. explicitly imported extension functions
4. the extension functions of the same package
5. extension functions imported with `*`
6. extension functions that are available without an import

For a call `f(...)` without a receiver, the levels are:

1. for each enclosing scope, from the innermost outward: the local functions `f` and the constructors of the local classes `f` of that scope; or, if the scope introduces a receiver, all the levels above with that receiver in place of `e`, and, for a class body, then the constructors of the classes `f` that are nested in the class or in its supertypes
2. the functions `f`, and the constructors of the class `f`, that are explicitly imported, then those of the same package, then those imported with `*`, and then those available without an import, each as a separate level

In addition, at each level, if there is a variable or property `f` whose type is a function type or has an `operator fun invoke`, calling that value is a candidate. At the same level, functions take precedence over such values. For a call `e.f(...)`, such a value is a candidate in the following cases. At level 1, a member property `f` of `S`, and at the levels of extensions, an extension property `f` that is applicable to `e`: its value is called with the arguments, and `e` is not passed to it, as in Kotlin. At the levels of extensions, also a variable or property `f` of the enclosing scopes, if its type is a function type with a receiver `A.(P1, …, Pn) -> R` and the type of `e` is a subtype of `A`: then `e` is passed as the receiver. As in Kotlin, a value of a function type with a receiver can also be called with the receiver as the first argument: `f(e, ...)` ([3.6](03-types.md#36-function-types)).

The first level that contains at least one applicable candidate ([5.5.3](#553-applicable-candidates)) is used, and the later levels are ignored. Therefore an extension can never replace an applicable member. If no level contains an applicable candidate, it is a compile-time error.

For a call `C.f(...)`, where `C` is the name of a type, the candidates are the functions `f` that are accessed through the type name ([5.4.1](#541-)), such as static methods of a Java class, and the constructors of the class `f` nested in `C`, as in `ConfigError.NotFound(path)`. For a call `p.f(...)`, where `p` is the name of a package, they are the functions `f` and the constructors of the class `f` in that package, as in `java.util.ArrayList<String>()`.

Wherever the constructors of a class `f` are candidates, and `f` is instead an interface that permits SAM conversion, the candidate is a function that takes one parameter of the corresponding function type and returns an `f` ([5.14.4](#5144-sam-conversion)), as in `Runnable { ... }`.

### 5.5.3 Applicable candidates

A candidate is *applicable* if:

1. the arguments can be assigned to its parameters by the rules in [5.5.1](#551-arguments-and-parameters);
2. if type arguments are written, their number is equal to that of the type parameters, except for the function `catching` ([9.4.1](09-error-handling.md#941-the-function-catching)), and they satisfy the bounds;
3. if it is an extension, the type of the receiver is a subtype of its receiver type;
4. each argument is assignable to the type of its parameter, where [8.2.3](08-java-interop.md#823-methods-and-constructors) gives an additional rule for the type arguments in the parameter types of Java methods; and
5. the candidate is visible at the call (chapter 7).

If the candidate is generic and no type arguments are written, or only that of `catching`, conditions 3 and 4 and the bounds are satisfied if the constraints that the receiver and the arguments give by [5.6](#56-type-argument-inference) do not contradict each other. It is not necessary that they determine every type argument. After the candidate has been selected, inference is completed with the expected type and the bodies of lambdas, and it is a compile-time error if that fails. No other candidate is then tried.

The receiver of a call is never converted, as in Kotlin. In particular, an extension of `Int` is not applicable to an `Int32`. Write `x.toInt().f()`. An integer literal as a receiver has the type `Int`.

At this stage, the following arguments are checked only partially:

- An integer literal expression is assignable to `T` and `T?` for every integer type `T` in which its value fits. For any other parameter type, it has the type `Int`.
- A lambda literal is assignable to a function type, or to a type that permits SAM conversion, or to the nullable form of one of these, if the number of parameters agrees, and the parameter types, where they are written, satisfy rule 1 of [5.14.1](#5141-parameters-of-lambda-literals). A lambda literal without a parameter list agrees with zero parameters or one parameter. Its body is not taken into account.
- A callable reference is assignable if at least one function that it can denote has a suitable type.

The expected type of the call and its return type are not taken into account. The restrictions on arrays of primitive types ([3.4.3](03-types.md#343-arrays-and-type-parameters)) are not taken into account either; a call that violates them is an error after the candidate has been selected.

### 5.5.4 The most specific candidate

If the level contains several applicable candidates, and at least one of them does not need SAM conversion, those that need it are discarded. Then the *most specific* candidate is called. A candidate `F` is *at least as specific* as `G` if, for each argument of the call, the parameter type `P` of `F` is at least as specific as the parameter type `Q` of `G` for that argument:

1. if `P` is a subtype of `Q`; or
2. if `P` is `Int32`, and `Q` is `Int` or `Int?`; or
3. if the argument is an integer literal expression, `P` and `Q` without their nullability are different integer types, and that of `P` comes before that of `Q` in the order `Int`, `Int32`, `Short`, `Byte`, `BigInt`. In this case rule 2 does not apply.

For an extension, the receiver is treated as the first argument. If `G` is generic, `P` is compared with `Q` after inferring type arguments for `G` from the parameter types of `F`, whose own type parameters are treated as unknown types.

If exactly one candidate is at least as specific as all the others, it is selected. If there are several, the following criteria are applied in order until one candidate remains:

1. a candidate that is not generic is preferred over a generic one
2. a candidate for which no default value is needed is preferred over one that needs some
3. a candidate without a `vararg` parameter is preferred over one with it

If no single candidate is selected, the call is ambiguous, which is a compile-time error.

```kotlin
fun f(x: Int32) { ... }
fun f(x: Int) { ... }
fun f(x: Any) { ... }

f(1)               // f(Int)
f(list.size())     // f(Int32)
f("a")             // f(Any)

fun g(x: Int) { ... }
fun g(x: Any) { ... }
g(list.size())     // g(Int): the argument is widened

fun h(f: () -> Unit) { ... }
fun h(r: Runnable) { ... }
h { }              // the first h: it does not need SAM conversion
```

### 5.5.5 Infix calls

`a f b` means `a.f(b)`. The function `f` MUST be a member or an extension that is declared with `infix`, and have exactly one parameter, which is not a `vararg` parameter and has no default value.

### 5.5.6 Type of a call

The type of a call is the return type of the selected function, with the type arguments substituted. If the receiver has a projected type, the rules in [3.8.3](03-types.md#383-projections) apply. A call of a constructor of a class `C` has the type `C<A1, …, An>`.

After a call of type `Nothing`, the code that follows it cannot be reached. An implementation SHOULD warn about such code.

## 5.6 Type argument inference

If a generic function or constructor is called without type arguments, they are inferred. Either all the type arguments are written, or none. The only exception is the function `catching` ([9.4.1](09-error-handling.md#941-the-function-catching)).

1. **Constraints.** For an extension, the type of the receiver MUST be a subtype of the receiver type of the function. For each argument with the type `A` and the parameter type `P`, in which the type parameters `T1, …, Tn` of the function occur, `A` MUST be assignable to `P`. This gives constraints of the forms `S <: Ti`, `Ti <: S`, and `Ti = S`. The upper bounds of the type parameters give further constraints.
2. **Expected type.** If the call has an expected type `R`, the constraint that the return type is a subtype of `R` is added. If no solution exists with this constraint, it is omitted, and the type of the call is checked against `R` after inference, which permits widening of the result.
3. **Lambdas.** A lambda literal whose parameter types are not all known does not give constraints at first. When the type parameters that occur in its parameter types have been determined from the other arguments, its body is checked, and the type of its value gives a constraint for the return type in `P`. Lambdas are processed from left to right. Callable references that could denote several functions, or a generic function, are treated in the same way.

   If the return type in `P` is a type parameter `Ti` that has a constraint `Ti = S` or `Ti <: S`, other than those that come from its bounds, and `S` contains no type parameter that is not yet determined, the body is checked as if `S` were the expected return type ([5.14.2](#5142-the-body)). The values MUST therefore be assignable to `S`, and can be widened, and they are discarded if `S` is `Unit`. The type of the value after this conversion, or `Unit`, gives the constraint. For an `if` without an `else` branch ([5.11](#511-if-expressions)), the return type still counts as one that is to be inferred from the body, unless `S` is `Unit`.
4. **Solution.** Each `Ti` is determined as follows:
   - If there is a constraint `Ti = S`, it is `S`.
   - Otherwise, if there are constraints `S1 <: Ti, …, Sk <: Ti`, it is the common supertype of `S1, …, Sk` ([3.13](03-types.md#313-common-supertype)).
   - Otherwise, if there are constraints `Ti <: S` other than those that come from the bounds of `Ti`, it is `S`, or the intersection of these types if there are several.
   - Otherwise it cannot be inferred, which is a compile-time error.
5. The solution MUST satisfy all the constraints.

**Numeric arguments.** If the parameter type is the type parameter `Ti` itself or a `vararg` of it, the arguments for `Ti` are treated in the same way as the branches of an `if`:

- An integer literal expression has the type `S` if there is a constraint `Ti = S`, `Ti = S?`, `Ti <: S`, or `Ti <: S?` with an integer type `S`. Otherwise it has the type `Int`.
- If there is such a constraint with `S` = `Int`, every argument of type `Int32` is widened, and gives the constraint for `Int`.
- Otherwise, step 2 of [3.13](03-types.md#313-common-supertype) applies to the types of these arguments. If `Ti` is determined to be `Int`, arguments of type `Int32` are widened.

```kotlin
listOf(1, 2)                          // List<Int>
val xs: List<Int32> = listOf(1, 2)    // T = Int32
listOf(list.size(), 0)                // List<Int>: the Int32 is widened
val ys: List<Int> = listOf(list.size())   // T = Int: the Int32 is widened
val e = emptyList()                   // error: T cannot be inferred
val s: List<String> = emptyList()     // T = String
val n: Int = run { list.size() }      // the body has the expected type Int, so its value is widened
xs.map { "$it" }                      // T = Int32, from the receiver; R = String, from the body of the lambda
```

## 5.7 Operators

### 5.7.1 Operator functions

Operators on the numeric types, `Char`, and `Boolean` are specified in chapter 4. If the types of the operands are not covered there, an operator means a call of a function, as shown in the following table. The function MUST be a member or an extension that is declared with `operator`, and it is selected as specified in [5.5](#55-calls).

| Expression | Meaning |
| --- | --- |
| `+a`, `-a`, `!a` | `a.unaryPlus()`, `a.unaryMinus()`, `a.not()` |
| `a + b`, `a - b`, `a * b`, `a / b`, `a % b` | `a.plus(b)`, `a.minus(b)`, `a.times(b)`, `a.div(b)`, `a.rem(b)` |
| `a .. b`, `a ..< b` | `a.rangeTo(b)`, `a.rangeUntil(b)` |
| `a in b`, `a !in b` | `b.contains(a)`, `!b.contains(a)`. `a` is evaluated before `b` |
| `a < b`, `a <= b`, `a > b`, `a >= b` | `a.compareTo(b) < 0`, and so on |
| `a[i, …]` | `a.get(i, …)`, subject to [5.4.5](#545-index-expressions) |
| `a(x, …)` | `a.invoke(x, …)`, if `a` is a value ([5.5.2](#552-candidates)) |
| `a++`, `a--` | `a.inc()`, `a.dec()`, subject to [5.7.3](#573-increment-and-decrement) |

Rules:

1. `contains` MUST return `Boolean`, and `compareTo` MUST return `Int32`. Every type that is a subtype of `Comparable` has the operator `compareTo`.
2. `&&`, `||`, `?:`, `===`, `!!`, `?`, `is`, and `as` cannot be defined by a program. `==` can be defined only by overriding `equals`.
3. `&+`, `&-`, and `&*` cannot be defined by a program.
4. The operators for assignment, such as `+=`, and those used by `for` and by destructuring, are specified in chapter 6.

### 5.7.2 String concatenation

If `a` has type `String`, `a + b` is the concatenation of `a` and the value of `b`, converted as in a template ([5.3](#53-string-templates)). `b` can have any type, including a nullable one. The result is a `String`.

If `a` is not a `String`, this rule does not apply. `1 + "a"` is a compile-time error.

### 5.7.3 Increment and decrement

The operand of `++` and `--` MUST be something that can be both read and assigned: a `var` variable or property, or an index expression. Which targets can be assigned is specified in chapter 6.

For the numeric types and `Char`, the new value is computed as specified in [4.5.5](04-conversions.md#455-increment-decrement-and-compound-assignment). For other types, it is the result of `inc()` or `dec()`, which MUST be assignable to the operand.

The value of `++a` and `--a` is the new value. The value of `a++` and `a--` is the value before the change. The type of the expression is the type of `a`.

The parts of `a`, such as the array and the index in `xs[f()]++`, are evaluated only once. The old value is read, the new value is computed, and then it is stored. If computing the new value panics, nothing is stored.

Applying `++` or `--` to a target `a?.b`, where `?.` is a safe call ([5.4.2](#542-)), is a compile-time error. A safe call elsewhere in the target, as in `xs[a?.i ?: 0]++`, is not affected.

### 5.7.4 Ranges

If both operands of `..` or `..<` are of fixed-width integer types, they are converted to `Int`, and the result is a range of `Int`. The type of a range does not depend on whether its bounds were `Int32`:

```kotlin
0 ..< list.size()      // a range of Int, although size() returns an Int32
```

`a .. b` includes `b`, and `a ..< b` does not. If `a` is greater than `b`, the range is empty. Two `Char` operands give a range of `Char`. The range types, and ranges of other types, are specified in the standard library specification.

### 5.7.5 Logical operators

The operands of `&&` and `||` MUST be of type `Boolean`. The operand of `!` MUST be of type `Boolean`, or of a type for which `not()` is defined ([5.7.1](#571-operator-functions)). `a && b` evaluates `b` only if `a` is `true`, and `a || b` evaluates `b` only if `a` is `false`.

## 5.8 Equality

### 5.8.1 `==` and `!=`

If both operands are numeric, `Char`, or `Boolean`, possibly nullable, [4.6.2](04-conversions.md#462-equality) applies. The static types after smart casts are used for this decision.

Otherwise `a == b` is evaluated as follows. Both operands are evaluated. If `a` is `null`, the result is whether `b` is `null`. If `a` is not `null`, the result is `a.equals(b)`. `a != b` is `!(a == b)`.

Two types are *disjoint* if no value other than `null` can belong to both. This is decided from the classes alone, without nullability and type arguments:

- Two class types are disjoint if neither class is a subclass of the other.
- A class type and an interface type are disjoint if the class is final and does not implement the interface.
- A type parameter or an intersection type is disjoint from another type if one of its upper bounds or parts is.

It is a compile-time error if the static types of the operands are disjoint, because the comparison would be pointless. An operand of type `Nothing?`, such as the literal `null`, is an exception: it can be compared with a value of any type.

An implementation SHOULD warn about the comparison of a non-null type with `null`, and about `==` on two arrays, because `equals` on arrays compares identity.

```kotlin
val s: String? = find()
s == "a"               // OK: String? and String
s == null              // OK
"a" == 1               // error: a String is never an Int
val x: Any = 1
x == 1                 // true, by equals
x == list.size()       // false, even if the size is 1: an Int is not equal to an Int32
```

### 5.8.2 `===` and `!==`

`a === b` is `true` if both operands are references to the same object, or both are `null`. `a !== b` is `!(a === b)`.

It is a compile-time error if the static type of an operand is a primitive type, or `P?` for a primitive type `P`. An exception is a comparison with the literal `null`, which is permitted for nullable types. If the values are boxed values held as another type, such as `Any`, the result is unspecified.

Whether two evaluations of equal literals, or of the same lambda literal, give the same object is unspecified, except that each evaluation of the same `BigInt` literal, or of the same integer literal expression of type `BigInt`, gives the same object ([4.2.3](04-conversions.md#423-other-numeric-literals)).

## 5.9 Type tests and casts

### 5.9.1 `is` and `!is`

`e is T` is `true` if the value of `e` belongs to `T`. Which types can be tested is specified in [3.11.1](03-types.md#3111-type-tests), and when type arguments can be omitted in [3.8.5](03-types.md#385-omitted-type-arguments). For `null`, the result is `true` only if `T` is nullable. `e !is T` is `!(e is T)`.

If the static type of `e` and `T` are disjoint ([5.8.1](#581--and-)), it is a compile-time error, unless both are nullable. If every value of the static type of `e` belongs to `T`, or only `null` does, an implementation SHOULD warn.

### 5.9.2 `as`

`e as T` has the type `T`. If the value of `e` does not belong to `T`, the expression panics. In particular, it panics if the value is `null` and `T` is a non-null type.

If `T` is not testable, and the part that is not testable does not follow from the static type of `e`, the cast is *unchecked*. It is permitted, because it is sometimes the only way to write a correct program, but an implementation MUST warn about it. Only the erased type ([3.11](03-types.md#311-erasure-and-runtime-types)) is checked, and that the value is not `null` if `T` is a non-null type. A cast to a type parameter that is not reified checks only its erased upper bound. If the value does not in fact belong to `T`, a later operation can panic, or give a value that does not belong to its static type.

If the static type of `e` and `T` are disjoint ([5.8.1](#581--and-)), the cast can succeed only for `null`. It is a compile-time error, unless both types are nullable, as in `null as String?`. This includes casts between numeric types, for which the message SHOULD suggest the conversion function:

```kotlin
val x: Any = load()
val s = x as String              // panics if x is not a String
val xs = x as List<String>       // warning: only List is checked
val ys = x as List<*>            // OK
val n = 1
val m = n as Int32               // error: use n.toInt32()
```

### 5.9.3 `as?`

`e as? T` has the type `T?`. Its value is the value of `e` if that belongs to `T`, and `null` otherwise.

The rule for disjoint types in [5.9.2](#592-as) also applies to `as?`.

`T` MUST be a type that could be tested with `is` for the same operand. An unchecked `as?` is a compile-time error, because its result would claim a test that does not take place.

## 5.10 Smart casts

### 5.10.1 Principle

If the compiler can determine that the value of a variable belongs to a type `T` at some point in the program, the static type of the variable at that point is `S & T`, where `S` is its declared type. If `T` is a subtype of `S`, this is `T`. This is called a *smart cast*. The declared type of the variable does not change.

```kotlin
fun size(x: Any?): Int {
    if x == null { return 0 }
    // x is Any here
    if x is String && x.length > 0 { return x.length }
    return 1
}
```

### 5.10.2 Stable values

Smart casts apply only to *stable* expressions, whose value cannot change between the test and the use:

1. a parameter, a local `val`, and `this`
2. a local `var`, if it is not assigned between the test and the use, and is not captured by a lambda, local function, or local class that assigns to it
3. `a.p`, where `a` is itself stable, if `p` is a `val` property that has no getter, is not open, and is declared in the same module. This includes `p` alone, if it means `this.p`
4. a top-level `val` property that has no getter and is declared in the same module

In a lambda or local function that captures a local `var`, facts that were established outside it do not apply, unless the variable is never assigned after the lambda or function. Properties declared with `var`, and the results of calls, are never stable. Copy the value to a local `val`, for example with the initializer of an `if`.

### 5.10.3 Facts from conditions

The following conditions give facts about a stable value `x`. "When true" means the facts that hold where the condition is known to be true:

| Condition | When true | When false |
| --- | --- | --- |
| `x is T` | `x` belongs to `T` | `x` does not belong to `T` |
| `x !is T` | `x` does not belong to `T` | `x` belongs to `T` |
| `x == null`, `x === null` | `x` is `null` | `x` is not `null` |
| `x != null`, `x !== null` | `x` is not `null` | `x` is `null` |
| `!c` | the facts of `c` when false | the facts of `c` when true |
| `c && d` | the facts of both when true | only the facts that hold when `c` is false, and also when `d` is false |
| `c \|\| d` | only the facts that hold when `c` is true, and also when `d` is true | the facts of both when false |

In the rows for `&&` and `||`, if `x` belongs to `T1` in one of the two cases and to `T2` in the other, the fact that holds in both is that `x` belongs to the common supertype of `T1` and `T2`, as after an `if` ([5.10.5](#5105-flow-of-control)). As in Kotlin 2, if `x is A || x is B` is true, `x` belongs to the common supertype of `A` and `B`.

If `e` is a safe call by rule 1 of [5.4.2](#542-) on a stable `x`, and a condition shows that the value of `e` is not `null`, then `x` is not `null` either. This also applies to a chain of safe calls: if `a?.b?.c` is not `null`, then `a` is not `null`, and so is `a.b`, if it is stable.

The right operand of `&&` is evaluated with the facts of the left operand when true, and that of `||` with the facts when false.

Facts that `x` does not belong to a type have the following effect. If the static type of `x` is a sealed class or interface, and `x` is known not to belong to some of its direct subtypes so that only one, `U`, remains, `x` belongs to `U`. If the static type is the nullable form of a sealed type, `null` also remains: `x` belongs to `U?`, and to `U` only if it is also known not to be `null`. This makes the following possible:

```kotlin
val r = loadConfig("app.conf")       // Result<Config, ConfigError>
if r is Err {
    report(r.error)
    return
}
start(r.value)                       // r is an Ok<Config>

fun process(q: Result<Config, ConfigError>?) {
    if q is Err { return }
    start(q.value)                   // error: q is an Ok<Config>?
}
```

### 5.10.4 Facts from other constructs

1. After `x!!` and `x as T` complete normally, `x` is not `null` or belongs to `T`, respectively. After `x?` completes normally, including in `x?.m`, where `x` has a `Result` type, `x` belongs to `Ok<T>`, where `T` is its success type.
2. An assignment to a local variable ends all earlier facts about it. After an initialization or assignment of a local variable with an expression of a non-null type, the variable is not `null`: after `var s: String? = "a"`, `s` is a `String`. This gives no other fact. After `val x: Any = 1`, the static type of `x` is still `Any`, because that is the type that was written. To use the more specific type, omit the declared type.
3. In the branches of an `if`, in the body of a `while`, and in the entries of a `when`, the facts of the conditions hold. In a `when`, the facts that the earlier entries without a guard did not match also hold.
4. After a `while` loop without a `break` that ends it, the facts of its condition when false hold.
5. In `x ?: e`, `x` is not `null` on the path on which its value is the result, and is `null` on the path on which `e` is evaluated, as in Kotlin. By [5.10.5](#5105-flow-of-control), after `x ?: return`, `x` is not `null`.
6. In `x else { ... }`, `x` belongs to `Err<E>` in the block, where `E` is its error type, and to `Ok<T>`, where `T` is its success type, on the path on which the block is not evaluated. After `x else { return }`, `x` is therefore an `Ok<T>`.
7. After a call of the function `assert` of the standard library ([10.3](10-program-execution.md#103-assert)) completes normally, the facts of its condition when true hold, except those about a variable that is assigned in its other argument.

### 5.10.5 Flow of control

A fact holds at a point in the program if it holds on every path that leads there. A path that ends with an expression of type `Nothing` does not count. Therefore, after `if x == null { return }`, `x` is not `null`.

At the beginning of a loop, the facts about a `var` that is assigned anywhere in the loop do not hold.

After an `if` or `when`, if `x` belongs to `T1` on one path and to `T2` on another, it belongs to the common supertype of `T1` and `T2`, if that is more specific than the declared type. Step 2 of [3.13](03-types.md#313-common-supertype) does not apply here, because no value is converted: if `x` is an `Int32` on one path and an `Int` on the other, it is not known to be an `Int`.

Facts are not carried by `Boolean` variables. After `val ok = x != null`, the condition `ok` gives no fact about `x`. Kotlin 2 does support this.

## 5.11 `if` expressions

The condition MUST be of type `Boolean`. It is evaluated first. If it is `true`, the first block is evaluated, and otherwise the `else` branch, if there is one. If there is an initializer, it is evaluated before the condition, and its variables can be used in the condition and in all the branches, including those of a following `else if`.

An `if` is *used as an expression* if its value is used: as an operand, argument, initializer, or returned value, or as the last expression of a block whose value is used. Otherwise it is *used as a statement*.

1. If it is used as an expression, it MUST have an `else` branch, and so MUST each `if` in an `else if` chain. If there is an expected type, the value of each branch MUST be assignable to it, and it is the type of the `if`. Otherwise the type is the common supertype of the types of the branches ([3.13](03-types.md#313-common-supertype)).
2. If it is used as a statement, the types of the branches do not matter.

If the `if` is the last expression of the body of a lambda, the following exceptions to rule 1 apply:

- If the return type that is expected of the lambda is `Unit`, the `if` is used as a statement.
- If no return type is expected, because it is to be inferred from the body, and the `if`, or an `if` in its `else if` chain, has no `else` branch, it is also used as a statement, and the value of the block that it ends is `Unit`.

If the last expression of the body is an `if` or `when` with several branches, or has an `else` clause ([9.1.4](09-error-handling.md#914-the-else-clause)), the same rules apply to an `if` that is the last expression of one of these branches or of the block of the clause, and so on for further nesting.

```kotlin
run { if c { f() } }                  // OK: R = Unit
val x = run { if c { 1 } else { 2 } } // Int
val y: Int = run { if c { 1 } }       // error: the value of the body is Unit
```

## 5.12 `when` expressions

### 5.12.1 Evaluation

The subject, if there is one, is evaluated once. If it is declared with `val`, the variable can be used in all the entries. The entries are then tried in order. The first entry that matches is evaluated, and no others are.

An entry matches if one of its conditions, which are tried from left to right, is satisfied, and its guard, if there is one, is `true`. With the subject value `s`, the conditions have the following meaning:

| Condition | Satisfied if |
| --- | --- |
| `e` | `s == e` ([5.8.1](#581--and-)) |
| `in e`, `!in e` | `s in e`, `s !in e` |
| `is T`, `!is T` | `s is T`, `s !is T` |

Each condition follows the rules of the corresponding expression. For example, a condition that can never be equal to the subject is a compile-time error.

In a `when` without a subject, each condition MUST be an expression of type `Boolean`, and it is satisfied if its value is `true`. `in` and `is` without a left operand are compile-time errors there.

Whether a `when` is used as an expression is determined as for `if` ([5.11](#511-if-expressions)), and so is its type. For the rules about the body of a lambda, a `when` that is not exhaustive corresponds to an `if` without `else`.

### 5.12.2 Exhaustiveness

A `when` MUST be *exhaustive* if it is used as an expression, or if it has a subject whose static type is `Boolean`, an enum class, or a sealed class or interface, or the nullable form of one of these. This is the same as in Kotlin. For any other `when` that is used as a statement, nothing is evaluated if no entry matches.

A `when` is exhaustive if it has an `else` entry, or, if it has a subject, if the conditions of the entries without a guard cover every value of the static type `S` of the subject:

1. `Boolean` is covered by `true` and `false`.
2. An enum class is covered by all its entries.
3. A type `T` is covered by `is U`, if `T` is a subtype of `U`.
4. A sealed class or interface is covered if each of its direct subtypes is covered, by any of these rules.
5. `T?` is covered if `T` is covered, and `null` is covered by the condition `null` or by `is U` with a nullable `U`.

Conditions of other forms, such as `!is T` and `in e`, do not cover any value. Use `else` instead.

Values that the subject is known not to have before the `when`, because of smart casts ([5.10](#510-smart-casts)), need not be covered.

If an exhaustive `when` without `else` is used as an expression, and no entry matches at run time, it panics ([9.2.3](09-error-handling.md#923-panics-of-the-language)). This is possible only if a class was changed after the `when` was compiled, or if the subject is `null` in spite of its type ([8.4.9](08-java-interop.md#849-null-checks-of-arguments)). The same applies to a `when` that is used as a statement and MUST be exhaustive.

An implementation SHOULD warn about an entry that can never match, and about an `else` entry that is not needed because the other entries are exhaustive.

```kotlin
val text = when val r = loadConfig("app.conf") {
    is Ok if r.value.debug -> "debug"       // has a guard: does not cover Ok
    is Ok -> "ok"
    is Err -> "failed: ${r.error}"
}
```

## 5.13 Jump expressions

The type of `return`, `break`, and `continue` is `Nothing`.

`return e` ends the function and gives the value of `e` as its result. `return` without an expression is permitted only if the return type is `Unit`. `e` MUST be assignable to the return type.

Which function is left is determined as follows:

1. `return` without a label leaves the innermost enclosing function whose body contains it. A function is here one that is declared with `fun`, including an anonymous function, a getter, a setter, or a secondary constructor, and the body of a test declaration ([10.4.1](10-program-execution.md#1041-test-declarations)). The return type of a setter, a secondary constructor, and a test is `Unit`, but in a test, `return` MUST NOT have an expression. If there is no such function, for example in an `init` block or in the initializer of a top-level property, it is a compile-time error.
2. `return@L` leaves the lambda with the label `L`, or the enclosing function with the name `L`. A lambda that is an argument of a call of `f`, and has no label of its own, has the label `f`. If several enclosing functions have the label, the innermost one is left.
3. A `return` can leave a lambda that is not its target only if that lambda is passed directly to a parameter of an `inline` function that is called in place. If it would leave several nested lambdas, this applies to each of them. Otherwise it is a compile-time error.
4. A `return` MUST NOT leave a function declared with `fun`, or a class body, that is not its target. For example, a local function cannot return from the function that contains it, and neither can the initializer of a property or an argument for the superclass of a local class.
5. The default value of a parameter, and the arguments of `this(...)` and `super(...)` of a secondary constructor, do not belong to the body of any function. A `return` MUST NOT leave them.
6. If the return type of a function is inferred from its expression body, a `return` or postfix `?` that leaves this function is a compile-time error.

`break` and `continue` refer to the innermost enclosing loop, or to the loop with the given label. Their effect is specified in chapter 6. If the jump would leave a lambda, a function, a class body, or a default value, rules 3, 4, and 5 apply accordingly.

```kotlin
fun firstNegative(xs: List<Int>): Int {
    xs.forEach {
        if it == 0 { return@forEach }    // continues with the next element
        if it < 0 { return it }          // leaves firstNegative
    }
    return 0
}
```

## 5.14 Function values

### 5.14.1 Parameters of lambda literals

The type of a lambda literal is a function type. If its expected type is a function type `(P1, …, Pn) -> R`, or a type that permits SAM conversion, or the nullable form of one of these, the following rules apply. The nullability has no effect, so a lambda can be passed to a Java parameter of type `Runnable?`.

1. If the lambda has a parameter list, it MUST have `n` parameters. A parameter without a type has the type `Pi`. A parameter with a type `Q` requires that `Pi` is a subtype of `Q`, except as specified in [8.2.7](08-java-interop.md#827-sam-conversion) for Java interfaces.
2. If it has no parameter list and `n` is 1, it has an implicit parameter `it` of type `P1`. If `n` is greater than 1, it is a compile-time error.
3. If the expected type has a receiver, `this` in the lambda denotes it. The receiver is not one of the `n` parameters.
4. A parameter `_` is not bound to a name. A destructuring parameter is destructured as specified in chapter 6.

If there is no such expected type, every parameter MUST have a type, and a lambda without a parameter list has no parameters.

`it` refers to the innermost lambda with an implicit parameter, or to the error of an `else` clause ([9.1.4](09-error-handling.md#914-the-else-clause)) if that is further inside. An implementation SHOULD warn if an `it` that is used hides another one.

### 5.14.2 The body

The value of a lambda is the value of its body ([5.1.2](#512-the-value-of-a-block)), or of a `return@L` that leaves it. Its return type is:

- the return type `R` of the expected type, if that is known. All the values MUST be assignable to `R`. If `R` is `Unit`, the value of the last expression is discarded
- otherwise, the common supertype of the types of all the values

An expression whose value is discarded in this way is an expression statement, and MUST be permitted as one ([6.3](06-statements.md#63-expression-statements)). In particular, its type MUST NOT be a `Result` type.

Postfix `?` in a lambda has the same target as `return` without a label ([9.1.2](09-error-handling.md#912-postfix-)).

### 5.14.3 Captured variables

A lambda, local function, or local class can use the variables of the enclosing scopes. A captured `var` is shared: an assignment in the lambda is visible outside it, and the reverse.

Each evaluation of a lambda literal gives a function value that refers to the variables that exist at that time. A variable declared in the body of a loop is a new variable in each iteration.

### 5.14.4 SAM conversion

Where a Java interface that permits SAM conversion ([8.2.7](08-java-interop.md#827-sam-conversion)), which has exactly one abstract method, or its nullable form, is expected, a lambda literal, an anonymous function, a callable reference, or another expression of a function type can be used, if the function type agrees with that method. An object that implements the interface by calling the function is created. If `I` is such an interface, `I { ... }` creates such an object explicitly.

The function type that corresponds to a method, including the nullability of its parameter types, is specified in [8.2.7](08-java-interop.md#827-sam-conversion). The expression itself MUST be of a non-null type. Interfaces declared in Garlic do not permit SAM conversion ([2.9](02-syntax.md#29-constructs-not-in-the-grammar-informative)).

```kotlin
executor.execute { println("run") }
val r = Runnable { println("run") }
```

### 5.14.5 Anonymous functions

An anonymous function is like a function declaration without a name, and its value is a function value. Every parameter MUST have a type. If the return type is omitted, it is determined as for a function declaration ([3.14](03-types.md#314-omitted-types-in-declarations)). `return` in an anonymous function leaves the anonymous function itself.

### 5.14.6 Callable references

A callable reference is a function value that calls an existing function or constructor, or reads a property:

| Form | Function type |
| --- | --- |
| `::f`, for a function `f` without a receiver | `(P1, …, Pn) -> R` |
| `::C`, for a constructor of `C` | `(P1, …, Pn) -> C` |
| `C::m`, for a member or extension of `C` | `(C, P1, …, Pn) -> R` |
| `C::m`, for a static method of a Java class `C` | `(P1, …, Pn) -> R` |
| `e::m`, for an expression `e` | `(P1, …, Pn) -> R`. `e` is evaluated once, when the reference is evaluated |

For a property, the function reads the value, and has no parameters except for the receiver. In `x::m`, if `x` denotes both a variable and a type, it denotes the variable.

If the name denotes several functions, the one whose type is a subtype of the expected type is selected. If that does not determine exactly one, it is a compile-time error. The nullability of the expected type has no effect.

If the function is generic, or `C` is a generic class that is written without type arguments, the type arguments are inferred from the expected type, by the rules of [5.6](#56-type-argument-inference). If they cannot be determined, as in `val f = ::identity` for a `fun <T> identity(x: T): T`, it is a compile-time error.

The type of a reference has all the parameters of the function. Default values, `vararg`, and widening are not taken into account, unlike in Kotlin. Write a lambda in these cases. There are no reflective types for references such as Kotlin's `KFunction` and `KProperty`.

### 5.14.7 Class literals

`T::class` has the type `java.lang.Class<T>`, and denotes the class of the erased type of `T` ([3.11](03-types.md#311-erasure-and-runtime-types)). `T` MUST be the name of a class or interface without type arguments, `Array<…>` with a runtime-available element type, or a reified type parameter. For a primitive type, it denotes the class of the boxed type: `Int::class` is `java.lang.Long`. If `T` is nullable, it is a compile-time error.

For a generic class, only the name is written: `List::class` has the type `java.lang.Class<List<*>>`, and `List<String>::class` is a compile-time error. `Array` alone is not permitted, because the class of an array depends on its element type.

For an expression `e` of a non-null type `S`, `e::class` denotes the class of its value at run time, and has the type `java.lang.Class<out S>`.

There is no equivalent of Kotlin's `KClass`.

## 5.15 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| `?.` on a `Result` | safe call | propagates the error, then accesses the member |
| `map[key]` for a missing key | `null` | the zero value, or a compile-time error if there is none |
| smart cast after excluding all but one subtype of a sealed type | no | yes |
| smart cast through a `Boolean` variable | yes | no |
| smart cast to the type of the assigned value, after `x = "a"` for a `var x: Any` | yes | no. Only that a value is not `null` is known |
| `as?` to a type that cannot be checked | warning | compile-time error |
| cast that can never succeed | warning | compile-time error |
| `===` on numbers | deprecated, or a warning | compile-time error |
| callable references adapted to the expected type | yes | no |
| when the values in a string template are converted to strings | after all of them have been evaluated, with the default settings on the JVM | each before the next is evaluated |
| `T::class` | `KClass<T>` | `java.lang.Class<T>` |
| `return` inside a lambda in the expression body of a function without a declared return type, as in `fun f() = run { return 1 }` | permitted if the type can be inferred from other values | compile-time error |
| suffix after an unparenthesized `if` or `when` | permitted | compile-time error ([2.6.7](02-syntax.md#267-primary-expressions)) |
