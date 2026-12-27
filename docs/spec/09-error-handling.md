# 9. Error handling

This chapter specifies how a program handles failures. A failure that a caller can be expected to handle is a value of a `Result` type ([3.7](03-types.md#37-result)). A mistake in the program, such as an index out of range, is a panic.

This chapter is being written. The conversion of Java exceptions with `catching` is not written yet.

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

## 9.2 Panics

### 9.2.1 The effect of a panic

A *panic* is a failure from which the program does not recover. On the JVM, it is an exception that is thrown, an instance of `java.lang.Throwable`. Conversely, every exception that is thrown while a Garlic program is executed is a panic, whatever its class, including a checked exception that a Java method throws, a `StackOverflowError`, and an `OutOfMemoryError`.

1. The expression that panics completes abruptly ([5.1.1](05-expressions.md#511-order-of-evaluation)), and so does everything that contains it: the remaining parts of the expression, the statements after it, and the rest of the function are not executed. The panic then continues in the caller in the same way, at the call of the function.
2. The effects of what was executed before the panic remain. They are not undone.
3. When a panic leaves the block of `use`, the resource is closed ([9.3](#93-cleaning-up-with-use)). When it leaves the initializer of a file or a class, it is replaced as specified in the last row of the table in [9.2.3](#923-panics-of-the-language). Java code that calls Garlic code can catch it.
4. If a panic leaves the function that was called first in a thread, such as `main`, or if the initialization of the file that contains `main` panics, the thread ends as with any uncaught exception in Java ([JLS 11.3](https://docs.oracle.com/javase/specs/jls/se25/html/jls-11.html#jls-11.3)). Unless the program has set another handler, the exception and its stack trace are printed to `System.err`. Other threads are not affected. If the thread is the one that executes `main`, the exit status of the program is 1, unless it is ended by a call such as `System.exit`.
5. The JVM methods of Garlic declarations have no `throws` clause, even if they can panic with a checked exception, or override a Java method that has one. Java code can therefore catch a checked exception by its class only where it calls the method through a Java type that declares the exception, and a Java method that overrides a Garlic function cannot declare one.

Garlic code does not catch panics in order to handle errors. How `catching` treats them is not specified yet.

### 9.2.2 The function `panic`

The standard library has two functions with the name `panic`, and the class `PanicException`. They are imported by default ([7.2.4](07-declarations.md#724-default-imports)). **[Open]** The name of their package is not decided yet.

```kotlin
fun panic(message: String): Nothing
fun panic(exception: Throwable): Nothing

class PanicException(message: String) : RuntimeException(message)
```

1. `panic(message)` panics with a new `PanicException` that has the message.
2. `panic(exception)` panics with the object `exception` itself. It is not wrapped in another exception, even if it is a checked exception. This is meant for code that Java calls, and that has to throw an exception of a particular class.
3. Both are ordinary functions. Overload resolution ([5.5.4](05-expressions.md#554-the-most-specific-candidate)) selects one by the static type of the argument, and neither accepts a nullable argument. Because the type of a call is `Nothing`, the point after it cannot be reached ([6.1.2](06-statements.md#612-reachability)).

```kotlin
fun digit(c: Char): Int {
    if c < '0' || c > '9' { panic("not a digit: $c") }
    return c - '0'
}

class Source(val lines: Array<String>) : java.util.concurrent.Callable<String> {
    override fun call(): String {
        if lines.size == 0 { panic(java.io.EOFException()) }     // for Java code that calls it as a Callable
        return lines[0]
    }
}
```

### 9.2.3 Panics of the language

Where another section of this specification says that an operation panics, the exception is an instance of the following class, or of a subclass of it:

| Reason | Class in `java.lang` |
| --- | --- |
| integer overflow, a value that does not fit in the target type of a conversion, `Char` arithmetic out of range, and a `BigInt` operation or shift beyond its limits (chapter [4](04-conversions.md)) | `ArithmeticException` |
| integer division or remainder by zero ([4.5.2](04-conversions.md#452-integer-arithmetic)) | `ArithmeticException` |
| an index of an array, a `String`, or a `List` that is out of range ([4.8](04-conversions.md#48-indices-and-array-sizes)) | `IndexOutOfBoundsException` |
| a negative array size ([3.4.4](03-types.md#344-creation)) | `NegativeArraySizeException` |
| an array size greater than 2^31 - 1 ([3.4.4](03-types.md#344-creation)) | `IllegalArgumentException` |
| `null` for `e!!`, or for a cast to a non-null type ([5.4.3](05-expressions.md#543-), [5.9.2](05-expressions.md#592-as)) | `NullPointerException` |
| `null` in spite of a non-null type ([8.2.6](08-java-interop.md#826-null-checks), [8.4.9](08-java-interop.md#849-null-checks-of-arguments), [9.1](#91-operators-on-result)), and a function with the return type `Nothing` that returns | `NullPointerException` |
| any other failed cast ([5.9.2](05-expressions.md#592-as)), and an operation that fails because a value other than `null` does not belong to its static type, after an unchecked cast or because of Java code | `ClassCastException` |
| storing an element in an array whose JVM element type does not permit it, after an unchecked cast or because of Java code ([8.3.2](08-java-interop.md#832-overriding-java-methods)) | `ArrayStoreException` |
| an exhaustive `when` without a matching entry ([5.12.2](05-expressions.md#5122-exhaustiveness)) | `NullPointerException` if the subject is `null` in spite of its type, and otherwise `MatchException` |
| using a file ([7.6.2](07-declarations.md#762-top-level-properties)) or a class ([7.10](07-declarations.md#710-enum-classes)) whose initialization panics. A class is initialized when it is in Java ([JLS 12.4.1](https://docs.oracle.com/javase/specs/jls/se25/html/jls-12.html#jls-12.4.1)) | as in Java ([JLS 12.4.2](https://docs.oracle.com/javase/specs/jls/se25/html/jls-12.html#jls-12.4.2)): for the use that causes the initialization, an `ExceptionInInitializerError` whose cause is the exception, or the exception itself if it is an `Error`; for every later use, a `NoClassDefFoundError` |

The message of such an exception is unspecified, but SHOULD describe the reason, for example with the index and the length. Except as specified in the last row, exceptions of Java methods, and errors of the JVM such as `StackOverflowError`, are not changed into other exceptions. The panics of functions of the standard library are specified with these functions.

## 9.3 Cleaning up with `use`

The standard library has the following function, which closes a resource when a block is left. `AutoCloseable` is the interface of `java.lang`. The function is imported by default.

```kotlin
inline fun <T : AutoCloseable?, R> T.use(block: (T) -> R): R
```

`r.use { ... }` calls the block once, with the value of `r` as its argument. Whatever ends the block, `close()` of that value is then called once, before anything after the block is executed. If the value is `null`, the block is called in the same way, and nothing is closed. The result is as follows:

| The block | `close()` completes normally | `close()` panics |
| --- | --- | --- |
| completes normally, or is ended by `return@use` | the value of the block is the value of the call | the panic of `close()` continues |
| is left by any other jump ([5.13](05-expressions.md#513-jump-expressions)) or a propagated error ([9.1.2](#912-postfix-)) | the jump continues to its target. A value that it returns was computed before `close()` | the panic of `close()` continues, instead of the jump |
| panics | the same panic continues | the panic of the block continues. The exception of `close()` is added to it with `addSuppressed`, unless both are the same object |

1. Because `use` is `inline`, `return`, `break`, `continue`, and postfix `?` in the block act on the enclosing function or loop.
2. An `Err` that is the value of the block is an ordinary value. The call then has a `Result` type, so it cannot be used as a statement ([6.3.2](06-statements.md#632-unused-results)).
3. `close()` is not called if the block never ends, or if the JVM ends while the block is being executed, for example because of `System.exit`, or because only daemon threads are left, which include virtual threads.

```kotlin
fun firstLine(path: String): Result<String, ReadError> {
    open(path)?.use { file ->              // open returns a Result<File, ReadError>
        return Ok(file.readLine()?)        // closes the file, also if there is an error
    }
}

fun update(lock: java.util.concurrent.locks.Lock) {
    lock.lock()
    AutoCloseable { lock.unlock() }.use {
        ...                                // the lock is released however the block ends
    }
}
```

## 9.4 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| recoverable failures | exceptions, or `kotlin.Result`, whose error is always a `Throwable` | `Result<T, E>` with any error type |
| propagating an error | an exception propagates without a mark in the code | postfix `?`, or `?.` on a `Result` |
| handling an error | `try` and `catch`, or functions such as `getOrElse` with a lambda | an `else` clause, whose block is not a lambda, or `when` |
| `e?.m` for a `Result` | a safe call, which has no effect because the type is not nullable | propagates the error |
| failures that end the program | `throw`, or functions such as `error`, which throws an `IllegalStateException` | `panic`. With a message, it throws a `PanicException` |
| cleaning up | `try` and `finally`, or `use` | `use` |
| an exhaustive `when` without a matching entry | `NoWhenBranchMatchedException`; for `null` in spite of the type, that or a `NullPointerException` | `MatchException`; for `null`, always a `NullPointerException` |
| a function with the return type `Nothing` that returns, because it is written in Java | `KotlinNothingValueException` | `NullPointerException` |
