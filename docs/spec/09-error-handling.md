# 9. Error handling

This chapter specifies how a program handles failures. A failure that a caller can be expected to handle is a value of a `Result` type ([3.7](03-types.md#37-result)). A mistake in the program, such as an index out of range, is a panic.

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
5. The return type `R` of that function MUST be a `Result` type, and `Err<E>`, where `E` is the error type of `e`, MUST be a subtype of `R`. The error type of `e` can therefore be a subtype of the error type of `R`. Errors are not converted in any other way: neither by widening, nor by a function of the program. To convert an error, use an `else` clause. In a test, every error type is permitted, and an `Err` makes the test fail ([10.4.1](10-program-execution.md#1041-test-declarations)).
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

A *panic* is a failure from which a program normally does not recover. On the JVM, it is an exception that is thrown, an instance of `java.lang.Throwable`. Conversely, every exception that is thrown while a Garlic program is executed is a panic, whatever its class, including a checked exception that a Java method throws, a `StackOverflowError`, and an `OutOfMemoryError`.

1. The expression that panics completes abruptly ([5.1.1](05-expressions.md#511-order-of-evaluation)), and so does everything that contains it: the remaining parts of the expression, the statements after it, and the rest of the function are not executed. The panic then continues in the caller in the same way, at the call of the function.
2. The effects of what was executed before the panic remain. They are not undone.
3. When a panic leaves the block of `use`, the resource is closed ([9.3](#93-cleaning-up-with-use)). When it leaves the block of `catching` ([9.4.1](#941-the-function-catching)), it can be converted. When it leaves the initializer of a file or a class, it is replaced as specified in the last row of the table in [9.2.3](#923-panics-of-the-language). Java code that calls Garlic code can catch it.
4. If a panic leaves the function that was called first in a thread, such as `main`, or if the initialization of the file that contains `main` panics, the thread ends as with any uncaught exception in Java ([JLS 11.3](https://docs.oracle.com/javase/specs/jls/se25/html/jls-11.html#jls-11.3)). Unless the program has set another handler, the exception and its stack trace are printed to `System.err`. For a panic in the initialization of the file that contains `main`, they are printed even if there is a handler. Other threads are not affected. If the thread is the one that executes `main`, the exit status of the program is 1, unless it is ended by a call such as `System.exit` ([10.1.2](10-program-execution.md#1012-execution)).
5. The JVM methods of Garlic declarations have no `throws` clause, even if they can panic with a checked exception, or override a Java method that has one. Java code can therefore catch a checked exception by its class only where it calls the method through a Java type that declares the exception, and a Java method that overrides a Garlic function cannot declare one.

Garlic code can stop a panic only with `catching` ([9.4.1](#941-the-function-catching)), which converts exceptions of a given class into a `Result`.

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

## 9.4 Java exceptions

### 9.4.1 The function `catching`

The standard library has the following function, which converts exceptions into a `Result`. It is imported by default.

```kotlin
inline fun <reified E : Throwable, T> catching(block: () -> T): Result<T, E>
```

1. A call of this function MUST have exactly one type argument, which is `E`, as in `catching<IOException> { ... }`. `T` is not written. The call is treated by [5.5.3](05-expressions.md#553-applicable-candidates) and [5.6](05-expressions.md#56-type-argument-inference) like one without type arguments, with the further constraint that `E` is the type that is written. This is an exception to the rules for all other functions: a call without type arguments, or with two, is a compile-time error.
2. The block is called once. If it completes normally with the value `v`, or is ended by `return@catching v`, the value of the call is `Ok(v)`.
3. If the block panics with an exception that is an instance of `E`, the value of the call is `Err(x)`, where `x` is this exception itself. Any other panic continues, and the call has no value.
4. `E` can be any type that satisfies the bound and is permitted for a reified type parameter ([3.8.4](03-types.md#384-reified-type-parameters)), so it can be a reified type parameter itself, but not `Nothing`. `catching<RuntimeException>` and `catching<Throwable>` therefore also convert the panics of the language ([9.2.3](#923-panics-of-the-language)) and of the function `panic`.
5. Because `catching` is `inline`, `return` without a label, `break`, `continue`, and postfix `?` in the block act on the enclosing function or loop. These and all other jumps to a target outside the block are not panics, so they leave the call without giving it a value. An `Err` that is the value of the block is an ordinary value, and gives `Ok(Err(...))`.
6. Only what is executed during the call is converted. If the block gives a function value that panics when it is called later, that panic is not converted.

The conversion is meant for exceptions with which Java code reports an expected failure, such as `IOException` or `NumberFormatException`, and for places where a program has to survive a mistake in one of its parts, such as a server that handles requests. It is not meant for handling the errors of Garlic code, which are values of a `Result` type.

```kotlin
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

fun read(path: Path): Result<String, IOException> =
    catching<IOException> { Files.readString(path)!! }   // without annotations, the result is a String?

fun parse(s: String): Int? {
    return catching<NumberFormatException> { java.lang.Long.parseLong(s) } else { null }
}

fun firstLine(path: Path): Result<String, IOException> {
    val line = catching<IOException> {
        Files.newBufferedReader(path)!!.use { it.readLine() }    // also converts an exception of close()
    }?
    return Ok(line ?: "")
}

fun next(input: java.io.InputStream): Result<Int, IOException> =
    catching<IOException> { input.read() }               // the Int32 is widened to the expected Int
```

### 9.4.2 Checked exceptions

A *checked exception* is `java.lang.Throwable` or a subclass of it, except `RuntimeException`, `Error`, and their subclasses ([JLS 11.1.1](https://docs.oracle.com/javase/specs/jls/se25/html/jls-11.html#jls-11.1.1)).

An implementation MUST warn about each use of a Java method or constructor that declares a checked exception `X` in its `throws` clause, unless the exception is handled at that place. If `X` is a type parameter, the type that is substituted for it in the use takes its place. If that is a type parameter or a captured type, its upper bounds decide whether it is a checked exception. `Nothing` is not one. Nullability is ignored in this section: the non-null part of each type is used.

1. Every use counts, whatever its syntax. Besides calls, this includes an access to a property that calls a getter or a setter ([8.2.4](08-java-interop.md#824-getters-and-setters)), an operator, the implicit calls in a `for` loop and in destructuring, and a constructor of a class that calls a constructor of its superclass, with or without `super(...)`. `super.clone()` by rule 3 of [8.3.4](08-java-interop.md#834-methods-with-the-same-signature) is not a use of a Java method in this sense.
2. A callable reference to a Java method or constructor, or to a property that calls a getter, is treated like a lambda literal that calls it.
3. A call of `use` ([9.3](#93-cleaning-up-with-use)) also counts as a call of the method `close()` of the static type of the resource, unless that method is the one that is declared in `java.lang.AutoCloseable` itself. That method declares `Exception`, which says nothing about the resource. If a static type has several methods that a call could mean, none of which overrides the others, for example `close()` of two interfaces, an exception counts only if each of them declares it or a supertype of it, as in Java.
4. The exception is *handled* if one of the following is true:
   - The use is in the block of a call `catching<E> { ... }`, and `X` is a subtype of `E`.
   - The innermost function that contains the use overrides a Java method that declares a supertype of `X` in its `throws` clause, or is a lambda literal or an anonymous function that is converted to a Java interface ([5.14.4](05-expressions.md#5144-sam-conversion)) whose method declares it, such as `java.util.concurrent.Callable`. Type parameters in the clause are replaced by the type arguments of the supertype or interface. A function that overrides a Garlic function also overrides the Java methods that this function overrides. Of the Java methods that are overridden, those that are themselves overridden by another of them do not count, and if several remain, each MUST declare a supertype of `X`. A `close()` that overrides that of `java.io.Closeable` is therefore not permitted more than an `IOException` by `AutoCloseable`.
5. For rule 4, a lambda literal, an anonymous function, or a callable reference that is passed directly to an inlined parameter ([7.5.6](07-declarations.md#756-inline-functions)) belongs to the function that contains it. Everything else that can be executed later is a boundary: any other lambda or function, the default value of a parameter, and a class declaration, including its property initializers, its `init` blocks, and the arguments for its superclass. A `catching` or a function outside a boundary does not handle an exception inside it.
6. The rules apply to the program as it is written, before `inline` functions are expanded. If an `inline` function of the program calls its parameter in a `catching`, this does not handle the exceptions in a lambda that is passed to it.

The warning can be turned off with `@Suppress` ([7.11.1](07-declarations.md#7111-suppress)). It SHOULD name the exception, and suggest `catching`. An implementation MAY have a setting that treats it as an error. Exceptions that are not checked cause no warning, and neither does a call of a Garlic function, because it has no `throws` clause. This includes a function that handles an exception only because it overrides a Java method: if Garlic code calls it by its Garlic type, the exception can arrive without a warning.

A warning does not change the meaning of the program: if the exception is thrown, it is a panic ([9.2.1](#921-the-effect-of-a-panic)).

```kotlin
fun size(path: Path): Int = Files.size(path)             // warning: IOException
fun delete(paths: List<Path>): Result<Unit, IOException> =
    catching<IOException> { paths.forEach { Files.delete(it) } }     // no warning
fun later(path: Path): Result<Runnable, IOException> =
    catching<IOException> { Runnable { Files.delete(path) } }        // warning: executed later
val task = java.util.concurrent.Callable<Int> { Files.size(Path.of("a")) }     // no warning
```

## 9.5 Differences from Kotlin (informative)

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
| converting exceptions | `try` and `catch`, or `runCatching`, which catches every `Throwable` | `catching<E>`, which catches only instances of `E` |
| type arguments | all or none are written, or `_` stands for one that is inferred | all or none are written, except that a call of `catching` has only the error type |
| checked exceptions of Java methods | not reported | a warning, unless the exception is handled |
