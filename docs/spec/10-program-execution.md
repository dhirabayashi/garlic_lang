# 10. Program execution

This chapter specifies how a program starts and ends, how its output can be buffered, and how tests are executed.

The following related topics are specified elsewhere: the initialization of top-level properties ([7.6.2](07-declarations.md#762-top-level-properties)), the class that contains the functions of a file ([8.4.1](08-java-interop.md#841-file-classes)), and the effect of a panic ([9.2.1](09-error-handling.md#921-the-effect-of-a-panic)). The functions for input and output, such as `println`, are part of the standard library.

## 10.1 Starting and ending a program

### 10.1.1 The function `main`

A program is started with a file that has a *main function*. This is a top-level function with the name `main` that satisfies all of the following conditions:

1. It has no type parameters and no receiver.
2. It has no parameters, or exactly one, whose type is `Array<String>` or `Array<out String>`, or which is declared as `vararg` with the type `String`.
3. Its return type, declared or inferred, is exactly `Unit`, or `Result<Unit, E>` for some type `E`. It is not `Nothing`, as in `fun main() = panic("todo")`, or `Err<E>`.

The visibility of the function has no effect on this, and neither do modifiers and a default value of the parameter. If a file has a function with a parameter and one without that satisfy the conditions, only the one with the parameter is the main function, and the other is an ordinary function. It is a compile-time error if two functions with a parameter satisfy them, such as one with an `Array<String>` and one with an `Array<out String>`.

A top-level function with the name `main` that does not satisfy the conditions is an ordinary function. If a file has such a function, but no main function, an implementation MUST warn, because the file has no entry point ([10.1.3](#1013-the-jvm-method)). Whether the `java` command can start the program with such a function is unspecified. The warning SHOULD say which condition is not satisfied.

Several files of a program can have a main function. With which of them the program is started is determined by the tool that starts it, such as the command line of the implementation.

```kotlin
// each in a file of its own
fun main() { ... }
fun main(args: Array<String>) { ... }
fun main(vararg args: String): Result<Unit, ConfigError> { ... }

fun main(): Int { ... }                    // a warning: an ordinary function, and no main function
```

A main function is also an ordinary function that Garlic code can call. A call has none of the effects of starting a program that are specified below.

### 10.1.2 Execution

A program is executed in the following steps:

1. The file that contains the main function is initialized ([7.6.2](07-declarations.md#762-top-level-properties)).
2. The main function is called. If it has a parameter, the argument is an array of the command-line arguments, without the name of the program. The default value of the parameter is never used. The array is empty if there are no arguments.
3. If the main function returns an `Err`, the text `error: `, the error in the form that it has in a string template ([5.3](05-expressions.md#53-string-templates)), and a line terminator are written to `System.err`. If converting the error to a string panics, this has the effect of a panic of the main function.
4. The program ends when the last thread that is not a daemon thread has ended, as in Java. The main function runs in such a thread, so the program continues after the main function has ended, as long as there are other threads of this kind.

The exit status is 1 if the main function returned an `Err` or panicked, or if the initialization in step 1 panicked. Otherwise it is 0. If the program is ended by a call such as `System.exit(n)`, it ends at once, and the status is the one given there. A panic in another thread does not affect the status.

```kotlin
fun main(args: Array<String>): Result<Unit, String> {
    if args.size == 0 { return Err("no file given") }      // prints "error: no file given", status 1
    val config = load(args[0])?            // load returns a Result<Config, String>
    start(config)
    return Ok(Unit)
}
```

### 10.1.3 The JVM method

The file class ([8.4.1](08-java-interop.md#841-file-classes)) of a file with a main function has the method `public static void main(String[] args)`, the *entry point*, with which the `java` command can start the program. It executes steps 2 and 3.

1. The entry point is generated in addition to the methods of [8.4.3](08-java-interop.md#843-functions-and-constructors), whatever the visibility, the return type, and the JVM name of the main function are.
2. A main function without parameters has the JVM method that every function has. The JVM name of a main function with a parameter is unspecified, unless it is given by `@JvmName` ([8.4.5](08-java-interop.md#845-jvmname-and-jvmoverloads)), because the method would otherwise conflict with the entry point.
3. For the rules on conflicts between JVM methods ([8.4.6](08-java-interop.md#846-conflicts-between-jvm-methods)), the entry point counts as a method of the file class, and no other method of it can have the name `main` and one parameter of the type `String[]`, whatever its return type is. A file with a main function therefore cannot have a function `fun main(args: Array<String>): Int` or `fun Array<String>.main()` as well: it is a compile-time error. So is `@JvmName("main")` on a main function with a parameter.
4. The entry point is meant for starting the program. What it does if other code calls it is unspecified.

## 10.2 Buffered output

By default, `print` and `println` write to `System.out` directly. The built-in annotation `@BufferedOutput` makes a program that writes much output faster: the output is collected in a buffer, and written in large parts.

```kotlin
@BufferedOutput
fun main() {
    val n = readInt()
    for i in 0 ..< n { println(i) }
}                                          // the rest of the output is written here
```

1. `@BufferedOutput` has no arguments. It can only be applied to a main function ([10.1.1](#1011-the-function-main)). Applying it to anything else, including a function with the name `main` that is not a main function, is a compile-time error.
2. It has an effect only if the program is started with this function. The output is buffered from the call of the main function until the main function ends. What is written before, while the file is initialized, and after, by other threads, is not buffered. The latter applies also if the other thread uses a reference to `System.out` that it obtained while the main function was executed.
3. Everything that is written to `System.out` goes through the same buffer, whether it is written by `print`, by `println`, or by Java code, and in whatever thread. The order of the output is therefore the same as without the annotation. The following is not buffered, and can appear earlier than output to `System.out` that was written before it, unless `System.out.flush()` is called in between:
   - output to `System.err`
   - output through a reference to `System.out` that was obtained before the main function was called, for example by the initializer of a top-level property
   - output to the same destination by other means, such as a child process, `System.console()`, or a file descriptor.
4. The content of the buffer is written out
   - when the buffer is full. Its size is unspecified
   - before a thread waits for input from `System.in`, directly or through the functions of the standard library. If a thread writes a question and then reads the answer, the question is therefore visible first. This does not apply to a reference to `System.in` that was obtained before the main function was called
   - when `System.out.flush()` is called
   - when the main function ends, normally or with a panic, before the error or the stack trace is written to `System.err`
   - when the JVM shuts down while the main function is executed, for example because of `System.exit`. This MUST NOT prevent the JVM from ending, even if a thread holds a lock on `System.out`, or is blocked while it writes. What is written afterwards, by code that is executed during the shutdown, is not buffered.
5. Output can be lost if the JVM ends without an orderly shutdown, for example because of `Runtime.halt`, or because the operating system stops it, or if the buffer cannot be written out during the shutdown because a thread is blocked.
6. If the program replaces `System.out` with `System.setOut` while the main function is executed, what is written to the new stream is not affected by the annotation, and the end of the main function does not undo the replacement. If it was replaced before, the buffered output is written to the stream that `System.out` denoted when the main function was called.

Apart from the time at which output appears, the order described in rule 3, and the cases in rule 5, the annotation does not change what the program does.

## 10.3 `assert`

The standard library has two functions with the name `assert`. They are imported by default. The name of their package is not decided yet, as for `panic` ([9.2.2](09-error-handling.md#922-the-function-panic)).

```kotlin
fun assert(condition: Boolean)
inline fun assert(condition: Boolean, message: () -> Any)
```

1. If `condition` is `true`, the call completes normally. If it is `false`, the call panics with a new `java.lang.AssertionError`, except as specified in rule 3.
2. The condition is always checked. In particular, the option `-ea` of the `java` command, and whether the code belongs to a test, have no effect.
3. `message` is called only if the condition is `false`. The message of the exception then contains its value, in the form that it has in a string template ([5.3](05-expressions.md#53-string-templates)). If the value is a `Throwable`, it is also the cause of the exception. If the call of `message` or the conversion of its value panics, or if a jump such as `return` leaves the block, this happens instead of the panic with an `AssertionError`.
4. The message of the exception SHOULD also contain the source text of the argument for `condition`, and SHOULD show the values of its parts. The form is unspecified. A panic while the parts are converted to strings MUST NOT replace the `AssertionError`. Showing the parts is not possible if the function is called through a function value.
5. After a call completes normally, the facts of the condition when it is `true` hold ([5.10.4](05-expressions.md#5104-facts-from-other-constructs)), as after `if !condition { panic("...") }`. The facts begin when the condition has been evaluated, so an assignment to a variable in the argument for `message` ends the facts about it. In the block of `message`, no facts of the condition hold. A call through a function value gives no facts.

```kotlin
fun average(xs: List<Int>, name: String?): String {
    assert(xs.size > 0 && name != null) { "size: ${xs.size}, name: $name" }
    return name + ": " + sum(xs) / xs.size         // name is a String here
}
```

An `assert` is meant for conditions that are `false` only if the program has a mistake. A failure that a caller can be expected to handle is a value of a `Result` type ([chapter 9](09-error-handling.md)).

## 10.4 Tests

### 10.4.1 Test declarations

A test declaration ([2.4.5](02-syntax.md#245-test-declarations)) consists of a name, which is the value of the string literal, and a body.

1. The body is checked like that of a top-level function of the same file without parameters. It can therefore use the `private` declarations of the file.
2. Two tests in one file MUST NOT have the same name.
3. A test does not declare anything: it cannot be called or referred to, and its name does not conflict with that of any declaration.
4. A `return` without an expression that leaves the body ends the test ([5.13](05-expressions.md#513-jump-expressions)). With an expression, it is a compile-time error, even if the expression has the type `Unit`. The name of a test is not a label for `return@L`.
5. Postfix `?` is permitted wherever such a `return` is. An `Err` ends the test, and makes it fail, instead of being returned as in rule 2 of [9.1.2](09-error-handling.md#912-postfix-). Rule 5 there does not apply: the error can have any type. For rule 6 there, there is no constraint for the error type.

A compiler checks the tests of a file whenever it compiles the file, and reports the errors in them. The class files of the program MUST NOT contain the tests, unless it is compiled in order to execute them. The names of the classes that are generated for tests are unspecified. They MUST NOT conflict with those of other classes.

```kotlin
private fun port(text: String): Result<Int, String> { ... }

test "a port is a number" {
    assert(port("80")? == 80)              // an Err makes the test fail
}

test "a port is not negative" {
    assert(port("-1") is Err)
}
```

### 10.4.2 Executing tests

An implementation MUST provide a way to execute the tests of a program. Which files are included, and whether single tests can be selected, is determined by the tool. A run of the tests is executed as follows:

1. The tests of a file are executed one after the other, in the order in which they are written. The order of the files, and whether the tests of different files are executed in different JVMs, is unspecified. In one JVM, two tests MUST NOT be executed at the same time. Main functions are not called.
2. A test *passes* if its body completes normally or is ended by `return`. It *fails* if its body panics, with any exception, or if postfix `?` ends it.
3. A test that fails does not prevent the others from being executed. This includes panics with a `StackOverflowError` or an `OutOfMemoryError`, unless the JVM cannot continue. Rule 7 then applies.
4. For each test that fails, the implementation MUST report its name and the reason: the exception, or the error in the form that it has in a string template. If converting the error or the exception to a string panics, the name MUST still be reported. The implementation SHOULD also report the position in the source. What the tests do with `System.out` and `System.err`, such as replacing or closing them, MUST NOT prevent the report. Otherwise, the output is unspecified.
5. Executing a test is not a use of the file in the sense of [7.6.2](07-declarations.md#762-top-level-properties). The top-level properties are initialized when a test first uses a function or property of the file as specified there. They are not initialized again for each test, so a test can observe what an earlier test in the same JVM has changed. The same applies to other state of the JVM, such as the system properties. If an initializer panics, so does every later use of the file, also in other tests.
6. A panic in another thread does not make a test fail. The run ends after the last test, without waiting for other threads.
7. The exit status of the command that executes the tests is 0 if all of them have been executed and have passed, and otherwise 1. In particular, it is 1 if the JVM ends before the last test has ended, for example because a test, or a thread that it has started, calls `System.exit(0)`. The remaining tests are then not executed, unless in another JVM. The code of the tests MUST NOT affect the exit status in any other way.

To satisfy these rules, an implementation will usually execute the tests in a JVM of their own, and check from outside whether the run was complete. A test cannot be compiled to a method of the file class, because calling it would initialize the file.

## 10.5 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| return type of `main` | `Unit` | `Unit`, or `Result<Unit, E>`: an `Err` is printed, and gives the exit status 1 |
| `main` with type parameters, with the receiver type `Array<String>`, or with a parameter of the type `Array<String?>` or `Array<String>?` | can start the program, because the JVM method has a suitable signature | an ordinary function |
| `main` with a parameter that is `private`, or has another JVM name by `@JvmName` | cannot start the program | can start the program |
| buffering the output | the program wraps `System.out`, and flushes it | `@BufferedOutput` |
| scripts | files with the extension `.kts` can contain statements at the top level | every program has a main function |
| `assert` | by default, the condition is evaluated, but a failure is ignored, unless assertions are enabled with `-ea` | always checked, as with `check` in Kotlin |
| smart casts after `assert` | no, but after `check` and `require` | yes |
| exception of `check` and `assert` | `IllegalStateException` and `AssertionError` | `assert` throws an `AssertionError` |
| tests | functions with an annotation of a library | test declarations |
