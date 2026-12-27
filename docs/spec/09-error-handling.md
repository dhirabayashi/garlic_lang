# 9. Error handling

This chapter specifies how a program handles failures. A failure that a caller can be expected to handle is a value of a `Result` type ([3.7](03-types.md#37-result)). A mistake in the program, such as an index out of range, is a panic.

This chapter is being written. 9.1 is complete. The following parts are not written yet: the function `panic` and the effect of a panic, cleaning up with `use`, and the conversion of Java exceptions with `catching`.

The following related topics are specified elsewhere: the types `Result`, `Ok`, and `Err` ([3.7](03-types.md#37-result)), the syntax of the `else` clause and of postfix `?` ([2.6.5](02-syntax.md#265-the-else-clause), [2.6.6](02-syntax.md#266-postfix-expressions)), jump expressions ([5.13](05-expressions.md#513-jump-expressions)), and unused results ([6.3.2](06-statements.md#632-unused-results)).

## 9.1 Operators on `Result`

### 9.1.1 Success type and error type

Every `Result` type `S` has a supertype `Result<T, E>`, whose type arguments are the most specific ones. `T` is the *success type* of `S`, and `E` is its *error type*. If `S` is an intersection type ([3.10](03-types.md#310-intersection-types)) with several such supertypes, they are the intersections of the success types and of the error types.

| `S` | Success type | Error type |
| --- | --- | --- |
| `Result<Int, IOError>` | `Int` | `IOError` |
| `Ok<Int>` | `Int` | `Nothing` |
| `Err<IOError>` | `Nothing` | `IOError` |
| `Result<Int, *>` | `Int` | `Any?` |
| a type parameter `R` with the bound `Result<Int, IOError>` | `Int` | `IOError` |

### 9.1.2 Postfix `?`

`e?` gives the value of a success, and propagates an error to the caller of the function:

1. The static type of `e`, after smart casts, MUST be a `Result` type. It is a compile-time error for every other type, including the nullable form of a `Result` type.
2. `e` is evaluated once. If its value is an `Ok`, the value of the expression is the `value` of that `Ok`. If it is an `Err`, the expression completes abruptly in the same way as `return Err(x)`, where `x` is the `error` of that `Err`.
3. The type of `e?` is the success type of `e`.
4. The function that is left is the one that `return` without a label would leave ([5.13](05-expressions.md#513-jump-expressions)), and `e?` is permitted only where such a `return` is. In particular:
   - In a lambda that is passed to an `inline` function and called in place, such as the argument of `forEach`, `e?` leaves the enclosing function, and not the lambda.
   - In any other lambda, `e?` is a compile-time error, even if the lambda returns a `Result`. Use an anonymous function instead.
   - In a default value, an `init` block, the initializer of a property, and an argument for the constructor of a superclass or of `this(...)`, `e?` is a compile-time error.
   - This does not apply to an `e?` in the body of a function that is itself inside one of these, such as an anonymous function.
5. The return type `R` of that function MUST be a `Result` type, and `Err<E>`, where `E` is the error type of `e`, MUST be a subtype of `R`. The error type of `e` can therefore be a subtype of the error type of `R`. Errors are not converted in any other way: neither by widening, nor by a function of the program. To convert an error, use an `else` clause.
6. `e` has no expected type. If `e` is a call whose type arguments are inferred, there are two further constraints ([5.6](05-expressions.md#56-type-argument-inference)): its error type is a subtype of the error type of `R`, and, if `e?` has the expected type `U`, its success type is a subtype of `U`. The same applies to a call that is a branch of an `if` or `when` or an operand of `?:` that gives the value of `e`, and in parentheses. If no solution exists with both constraints, the second is omitted, and if there is still none, so is the first. As usual, the value of `e?` MUST be assignable to `U`, so it can be widened.
7. If the value of `e` is `null` in spite of its type ([8.4.9](08-java-interop.md#849-null-checks-of-arguments)), the expression panics.

An implementation SHOULD warn if the error type of `e` is `Nothing`, because `?` then has no effect except to give the value.

```kotlin
fun loadPort(path: String): Result<Int, ConfigError> {
    val text = read(path)?               // read returns a Result<String, NotFound>
    val port = parsePort(text)?          // parsePort returns a Result<Int, Invalid>
    return Ok(port)
}
// NotFound and Invalid are subclasses of ConfigError

fun total(paths: List<String>): Result<Int, ConfigError> {
    var n = 0
    paths.forEach { n += loadPort(it)? }     // an error leaves total
    return Ok(n)
}
```

### 9.1.3 `?.` and assignment

If `e` has a `Result` type, `e?.m` means `(e?).m` ([5.4.2](05-expressions.md#542-)), and `e?.x = v` means `(e?).x = v` ([6.4.3](06-statements.md#643-assignment-through-)). The rules of [9.1.2](#912-postfix-) apply to the `e?` in them.

### 9.1.4 The `else` clause

`e else { ... }` gives the value of a success, and evaluates a block if there is an error:

1. The static type of `e`, after smart casts, MUST be a `Result` type, as for postfix `?`.
2. `e` is evaluated once. If its value is an `Ok`, the value of the expression is the `value` of that `Ok`, and the block is not evaluated. If it is an `Err`, the block is evaluated, and the value of the expression is that of the block ([5.1.2](05-expressions.md#512-the-value-of-a-block)).
3. In the block, `it` denotes the `error` of the `Err`. Its type is the error type of `e`. It behaves like the implicit parameter of a lambda ([5.14.1](05-expressions.md#5141-parameters-of-lambda-literals)): it cannot be assigned, and hides an `it` of an enclosing lambda or `else` clause.
4. The block is not a lambda. Like the block of an `if`, it is part of the enclosing function: `return`, `break`, `continue`, and postfix `?` in it have the meaning that they have outside it.
5. If the expression has an expected type `U`, it is the type of the expression. The success type of `e` and the type of the block MUST then be assignable to `U`. Otherwise the type is the common supertype ([3.13](03-types.md#313-common-supertype)) of the success type of `e` and the type of the block. A block that always ends with a jump has the type `Nothing`, and does not affect the type.
6. `e` has no expected type. If the expression has the expected type `U`, the constraint that the success type of `e` is a subtype of `U` is used as in rule 6 of [9.1.2](#912-postfix-). There is no constraint for the error type.
7. If the expression is an expression statement, rule 5 does not apply, and the type of the block is not restricted. The last expression of the block is then an expression statement itself ([6.3](06-statements.md#63-expression-statements)). The type of the expression is the success type of `e`, so if that is a `Result` type, the statement is a compile-time error by [6.3.2](06-statements.md#632-unused-results). If the success type is `Nothing`, but the end of the block can be reached, the type is `Unit`.
8. If the value of `e` is `null` in spite of its type ([8.4.9](08-java-interop.md#849-null-checks-of-arguments)), the expression panics.

An implementation SHOULD warn if the error type of `e` is `Nothing`, because the block is then never evaluated.

```kotlin
val port = parsePort(text) else { 8080 }                  // Int
val text = read(path) else { return Err(Missing(it.path)) }     // converts the error
save(text) else { }                                       // ignores the error

for line in lines {
    val n = parsePort(line) else {
        println("skipped: $it")
        continue
    }
    use(n)
}
```

## 9.2 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| recoverable failures | exceptions, or `kotlin.Result`, whose error is always a `Throwable` | `Result<T, E>` with any error type |
| propagating an error | an exception propagates without a mark in the code | postfix `?`, or `?.` on a `Result` |
| handling an error | `try` and `catch`, or functions such as `getOrElse` with a lambda | an `else` clause, whose block is not a lambda, or `when` |
| `e?.m` for a `Result` | a safe call, which has no effect because the type is not nullable | propagates the error |
