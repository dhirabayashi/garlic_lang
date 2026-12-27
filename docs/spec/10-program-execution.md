# 10. Program execution

This chapter specifies how a program starts and ends, and how its output can be buffered.

This chapter is being written. The execution of tests ([2.4.5](02-syntax.md#245-test-declarations)) and the function `assert` are not written yet.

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

## 10.3 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| return type of `main` | `Unit` | `Unit`, or `Result<Unit, E>`: an `Err` is printed, and gives the exit status 1 |
| `main` with type parameters, with the receiver type `Array<String>`, or with a parameter of the type `Array<String?>` or `Array<String>?` | can start the program, because the JVM method has a suitable signature | an ordinary function |
| `main` with a parameter that is `private`, or has another JVM name by `@JvmName` | cannot start the program | can start the program |
| buffering the output | the program wraps `System.out`, and flushes it | `@BufferedOutput` |
| scripts | files with the extension `.kts` can contain statements at the top level | every program has a main function |
