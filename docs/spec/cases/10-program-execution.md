# Cases: Program execution

These cases check chapter [10](../10-program-execution.md). The format is described in [README.md](README.md). For cases with several threads, the order of the output is fixed by `Thread.join`.

### main-without-a-parameter

Section: [10.1.1](../10-program-execution.md#1011-the-function-main). A main function can be `private`.

```kotlin
private fun main() {
    println("start")                       // prints: start
}
```

### main-with-a-parameter

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 2, and [10.1.2](../10-program-execution.md#1012-execution), step 2. The default value is not used.

```kotlin
fun main(args: Array<String> = arrayOf("a", "b")) {
    println(args.size)                     // prints: 0
}
```

### main-with-a-projection

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 2.

```kotlin
fun main(args: Array<out String>) {
    println(args.size)                     // prints: 0
}
```

### main-with-a-vararg-parameter

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 2.

```kotlin
fun main(vararg args: String) {
    println(args.size)                     // prints: 0
}
```

### main-with-an-expression-body

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 3. The return type is inferred.

```kotlin
fun main() = println("start")              // prints: start
```

### two-main-functions

Section: [10.1.1](../10-program-execution.md#1011-the-function-main). The one with the parameter is used.

```kotlin
fun main() {
    println("without")
}
fun main(args: Array<String>) {
    println("with")                        // prints: with
    main()                                 // prints: without
}
```

### other-functions-with-the-name-main

Section: [10.1.1](../10-program-execution.md#1011-the-function-main). They are ordinary functions, and do not prevent the program from being started.

```kotlin
class Tool {
    fun main() { println("member") }
}
fun main(n: Int): Int = n + 1
fun String.main() { println("extension of $this") }
fun <T> main(x: List<T>): Int = x.size

fun main() {
    println(main(4))                       // prints: 5
    "a".main()                             // prints: extension of a
    println(main(listOf(1, 2)))            // prints: 2
    Tool().main()                          // prints: member
}
```

### a-file-without-a-main-function

Section: [10.1.1](../10-program-execution.md#1011-the-function-main). There is a warning, but no error.

```kotlin
fun main(): Int = 3
```

### main-that-is-called

Section: [10.1.1](../10-program-execution.md#1011-the-function-main). A call has no other effects than that of an ordinary function.

```kotlin
fun main(args: Array<String>): Result<Unit, String> {
    if args.size > 0 { return Err("inner ${args[0]}") }
    System.setErr(System.out)              // to show that the error is not printed
    val r = main(arrayOf("a"))
    println(r == Err("inner a"))           // prints: true
    return Ok(Unit)
}
```

### initialization-before-main

Section: [10.1.2](../10-program-execution.md#1012-execution), step 1, and [7.6.2](../07-declarations.md#762-top-level-properties).

```kotlin
val n = read()                             // prints: read

fun read(): Int {
    println("read")
    return 1
}

fun main() {
    println("main")                        // prints: main
}
```

### an-error-from-main

Section: [10.1.2](../10-program-execution.md#1012-execution), step 3. To make the text visible in this case, `System.err` is replaced with `System.out`.

```kotlin
data class Missing(val path: String)

fun load(path: String): Result<Int, Missing> = Err(Missing(path))

fun main(): Result<Unit, Missing> {
    System.setErr(System.out)
    println("start")                       // prints: start
    val n = load("a")?                     // prints: error: Missing(path=a)
    println("not reached")
    return Ok(Unit)
}
```

### main-that-only-returns-an-error

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 3, and [10.1.2](../10-program-execution.md#1012-execution), step 3.

```kotlin
fun main(args: Array<String>): Result<Unit, String?> {
    System.setErr(System.out)
    return Err(null)                       // prints: error: null
}
```

### return-types-of-main

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 3. The success type is `Unit`, so another value is an error.

```kotlin
fun main(): Result<Unit, String> {
    if 1 > 2 { return Ok(5) }              // error: an Int is not a Unit
    return Ok(Unit)
}
```

### threads-after-main

Section: [10.1.2](../10-program-execution.md#1012-execution), step 4. The program ends after the last thread, whose line is printed last.

```kotlin
fun main() {
    val main = Thread.currentThread()!!
    Thread {
        main.join()
        println("after main")              // prints: after main
    }.start()
    println("main ends")                   // prints: main ends
}
```

### threads-after-an-error-from-main

Section: [10.1.2](../10-program-execution.md#1012-execution), steps 3 and 4. The line of the thread is printed last.

```kotlin
fun main(): Result<Unit, String> {
    System.setErr(System.out)
    val main = Thread.currentThread()!!
    Thread {
        main.join()
        println("after main")              // prints: after main
    }.start()
    return Err("failed")                   // prints: error: failed
}
```

### exit-in-main

Section: [10.1.2](../10-program-execution.md#1012-execution). `System.exit` also ends other threads.

```kotlin
fun main() {
    val main = Thread.currentThread()!!
    Thread {
        main.join()
        println("after main")
    }.start()
    println("main")                        // prints: main
    System.exit(3)
    println("not reached")
}
```

### the-entry-point

Section: [10.1.3](../10-program-execution.md#1013-the-jvm-method), rules 1 and 2.

```kotlin
private fun main(args: Array<String>): Result<Unit, String> {
    val entry = Class.forName("CaseGarlic")!!.getMethod("main", Array<String>::class)!!
    println(entry.returnType)              // prints: void
    println(java.lang.reflect.Modifier.isStatic(entry.modifiers))  // prints: true
    return Ok(Unit)
}
```

### a-conflict-with-the-entry-point

Section: [10.1.3](../10-program-execution.md#1013-the-jvm-method), rule 3.

```kotlin
fun main() { }
fun main(args: Array<String>): Int = 1     // error: it has the parameter of the entry point
```

### buffered-output

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 3. Output of Java code and of other threads goes through the same buffer.

```kotlin
@BufferedOutput
fun main() {
    println("a")                           // prints: a
    System.out!!.println("b")              // prints: b
    val t = Thread { println("c") }        // prints: c
    t.start()
    t.join()
    print("d")
    println("e")                           // prints: de
}
```

### buffered-output-before-a-panic

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 4.

```kotlin
@BufferedOutput
fun main() {
    println("a")                           // prints: a
    panic("stop")                          // panics
}
```

### buffered-output-before-exit

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 4.

```kotlin
@BufferedOutput
fun main() {
    println("a")                           // prints: a
    System.exit(0)
}
```

### buffered-output-before-an-error-from-main

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 4.

```kotlin
@BufferedOutput
fun main(args: Array<String>): Result<Unit, String> {
    println("a")                           // prints: a
    return Err("stop")
}
```

### output-after-a-buffered-main

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 2. The line of the thread is printed last.

```kotlin
@BufferedOutput
fun main() {
    val main = Thread.currentThread()!!
    Thread {
        main.join()
        println("after main")              // prints: after main
    }.start()
    println("main")                        // prints: main
}
```

### buffered-output-of-another-stream

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 6.

```kotlin
@BufferedOutput
fun main() {
    val out = System.out
    val bytes = java.io.ByteArrayOutputStream()
    System.setOut(java.io.PrintStream(bytes))
    print("inner")
    System.setOut(out)
    println("[$bytes]")                    // prints: [inner]
}
```

### where-buffered-output-is-permitted

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 1.

```kotlin
@BufferedOutput fun f() { }                // error: not a main function
@BufferedOutput class C                    // error
@BufferedOutput val x = 1                  // error
class Tool {
    @BufferedOutput fun main() { }         // error: a member
}
@BufferedOutput fun main(n: Int) { }       // error: not a main function
@BufferedOutput private fun main() { }     // OK
```

### arguments-of-buffered-output

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 1.

```kotlin
@BufferedOutput(1024)                      // error: it has no arguments
fun main() { }
```

### buffered-output-for-a-file

Section: [10.2](../10-program-execution.md#102-buffered-output), rule 1.

```kotlin
@file:BufferedOutput                       // error: it can only be applied to a function

fun main() { }
```

### buffered-main-with-type-parameters

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 1. The annotation shows that it is not a main function ([10.2](../10-program-execution.md#102-buffered-output), rule 1).

```kotlin
@BufferedOutput fun <T> main() { }         // error: not a main function
```

### buffered-main-with-a-receiver

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 1. The annotation shows that it is not a main function ([10.2](../10-program-execution.md#102-buffered-output), rule 1).

```kotlin
@BufferedOutput fun Array<String>.main() { } // error: not a main function
```

### buffered-main-with-nullable-arguments

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 2. The annotation shows that it is not a main function ([10.2](../10-program-execution.md#102-buffered-output), rule 1).

```kotlin
@BufferedOutput fun main(args: Array<String?>) { } // error: not a main function
```

### buffered-main-with-two-parameters

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 2. The annotation shows that it is not a main function ([10.2](../10-program-execution.md#102-buffered-output), rule 1).

```kotlin
@BufferedOutput fun main(args: Array<String>, n: Int = 0) { } // error: not a main function
```

### buffered-main-that-returns-a-number

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 3. The annotation shows that it is not a main function ([10.2](../10-program-execution.md#102-buffered-output), rule 1).

```kotlin
@BufferedOutput fun main(): Int = 1        // error: not a main function
```

### buffered-main-with-another-success-type

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 3. The annotation shows that it is not a main function ([10.2](../10-program-execution.md#102-buffered-output), rule 1).

```kotlin
@BufferedOutput fun main(): Result<Int, String> = Ok(1) // error: not a main function
```

### buffered-main-that-never-returns

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), condition 3. The annotation shows that it is not a main function ([10.2](../10-program-execution.md#102-buffered-output), rule 1).

```kotlin
@BufferedOutput fun main() = panic("todo") // error: the return type is Nothing
```

### buffered-main-that-is-not-used

Section: [10.1.1](../10-program-execution.md#1011-the-function-main), and [10.2](../10-program-execution.md#102-buffered-output), rule 1. Only the function with the parameter is the main function.

```kotlin
@BufferedOutput fun main() { }             // error: not the main function
fun main(args: Array<String>) { }
```

### two-main-functions-with-parameters

Section: [10.1.1](../10-program-execution.md#1011-the-function-main).

```kotlin
fun main(args: Array<String>) { }
fun main(args: Array<out String>) { }      // error: a second one with a parameter
```

### daemon-threads

Section: [10.1.2](../10-program-execution.md#1012-execution), step 4. The program does not wait for them.

```kotlin
fun main() {
    val t = Thread {
        while true { Thread.sleep(1000) }
    }
    t.isDaemon = true
    t.start()
    println("end")                         // prints: end
}
```

### exit-status

Section: [10.1.2](../10-program-execution.md#1012-execution). The program starts itself again to show the exit status, the output, and the errors.

```java
// file: p/Child.java
package p;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// starts the class CaseGarlic as a program of its own
public class Child {
    static ProcessBuilder builder(String mode, String... args) {
        List<String> c = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), "-Dmode=" + mode, "CaseGarlic"));
        c.addAll(List.of(args));
        return new ProcessBuilder(c);
    }
    // the exit status, and the first line of the output and of the errors
    public static String run(String mode, String... args) throws Exception {
        Process p = builder(mode, args).redirectInput(new java.io.File("/dev/null")).start();
        String out = p.inputReader().readLine();
        String err = p.errorReader().readLine();
        return p.waitFor() + ", " + out + ", " + err;
    }
    // holds the lock of an object for a long time
    public static void hold(Object lock, java.util.concurrent.CountDownLatch held) {
        synchronized (lock) {
            held.countDown();
            try { Thread.sleep(60000); } catch (InterruptedException e) { }
        }
    }
    // reads a question from the program before it sends the answer
    public static String ask(String mode, String answer) throws Exception {
        Process p = builder(mode).start();
        Thread.startVirtualThread(() -> {
            try { p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { }
            p.destroy();
        });
        var in = p.inputReader();
        String question = in.readLine();
        try (var out = p.outputWriter()) { out.write(answer + "\n"); }
        return question + ", " + in.readLine();
    }
}
```

```kotlin
import p.Child

val mode: String? = System.getProperty("mode")
val checked: Int = if mode == "init" { panic("init") } else { 0 }

fun main(args: Array<String>): Result<Unit, String> {
    when mode {
        null -> {
            println(Child.run("ok"))       // prints: 0, null, null
            println(Child.run("args", "a", "b c"))         // prints: 0, 2 a b c, null
            println(Child.run("error"))    // prints: 1, null, error: failed
            println(Child.run("exit"))     // prints: 3, null, null
            println(Child.run("panic")!!.substring(0, 1))   // prints: 1
            println(Child.run("init")!!.substring(0, 1))    // prints: 1
            println(Child.run("thread")!!.substring(0, 1))  // prints: 0
        }
        "args" -> println("${args.size} ${args[0]} ${args[1]}")
        "error" -> return Err("failed")
        "exit" -> System.exit(3)
        "panic" -> panic("stop")
        "thread" -> Thread { panic("in a thread") }.start()
        else -> { }
    }
    return Ok(Unit)
}
```

### when-buffered-output-is-written

Section: [10.2](../10-program-execution.md#102-buffered-output), rules 2 and 4. `Runtime.halt` ends the JVM without writing the buffer.

```java
// file: p/Child.java
package p;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// starts the class CaseGarlic as a program of its own
public class Child {
    static ProcessBuilder builder(String mode, String... args) {
        List<String> c = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), "-Dmode=" + mode, "CaseGarlic"));
        c.addAll(List.of(args));
        return new ProcessBuilder(c);
    }
    // the exit status, and the first line of the output and of the errors
    public static String run(String mode, String... args) throws Exception {
        Process p = builder(mode, args).redirectInput(new java.io.File("/dev/null")).start();
        String out = p.inputReader().readLine();
        String err = p.errorReader().readLine();
        return p.waitFor() + ", " + out + ", " + err;
    }
    // holds the lock of an object for a long time
    public static void hold(Object lock, java.util.concurrent.CountDownLatch held) {
        synchronized (lock) {
            held.countDown();
            try { Thread.sleep(60000); } catch (InterruptedException e) { }
        }
    }
    // reads a question from the program before it sends the answer
    public static String ask(String mode, String answer) throws Exception {
        Process p = builder(mode).start();
        Thread.startVirtualThread(() -> {
            try { p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { }
            p.destroy();
        });
        var in = p.inputReader();
        String question = in.readLine();
        try (var out = p.outputWriter()) { out.write(answer + "\n"); }
        return question + ", " + in.readLine();
    }
}
```

```kotlin
import p.Child

val mode: String? = System.getProperty("mode")

@BufferedOutput
fun main() {
    when mode {
        null -> {
            println(Child.run("flush"))    // prints: 4, a, null
            println(Child.ask("question", "5"))    // prints: number?, got 53
            println(Child.run("late"))     // prints: 4, late, null
            println(Child.run("lock"))     // prints: 3, null, null
        }
        "flush" -> {
            println("a")
            System.out!!.flush()
            Runtime.getRuntime()!!.halt(4)
        }
        "question" -> {
            println("number?")
            println("got ${System.`in`!!.read()}")
        }
        "late" -> {
            val main = Thread.currentThread()!!
            Thread {
                main.join()
                println("late")            // no longer buffered
                Runtime.getRuntime()!!.halt(4)
            }.start()
        }
        "lock" -> {
            val held = java.util.concurrent.CountDownLatch(1)
            val t = Thread { Child.hold(System.out, held) }
            t.isDaemon = true
            t.start()
            held.await()
            System.exit(3)                 // does not wait for the lock
        }
        else -> { }
    }
}
```

### assert-checks-its-condition

Section: [10.3](../10-program-execution.md#103-assert), rules 1 to 3. The program is started without `-ea`.

```java
// file: p/Asserts.java
package p;

public class Asserts {
    // calls f, and prints what it throws, and whether the message contains the given text
    public static void show(String text, Runnable f) {
        try {
            f.run();
            System.out.println("passed");
        } catch (Throwable e) {
            boolean found = e.getMessage() != null && e.getMessage().contains(text);
            System.out.println(e.getClass().getSimpleName() + " " + found);
        }
    }
}
```

```kotlin
import p.Asserts

fun message(): String {
    println("message")
    return "n is wrong"
}

fun main() {
    val n = 1
    Asserts.show("") { assert(n == 1) }    // prints: passed
    Asserts.show("") { assert(n == 1) { message() } }      // prints: passed
    Asserts.show("n is wrong") { assert(n == 2) { message() } }    // prints: message | AssertionError true
    Asserts.show("5") { assert(n == 2) { 5 } }     // prints: AssertionError true
    assert(n == 2)                         // panics
    println("not reached")
}
```

### assert-with-a-condition-that-panics

Section: [10.3](../10-program-execution.md#103-assert), rule 1. The panic of the condition continues, and `message` is not called.

```java
// file: p/Asserts.java
package p;

public class Asserts {
    // calls f, and prints what it throws, and whether the message contains the given text
    public static void show(String text, Runnable f) {
        try {
            f.run();
            System.out.println("passed");
        } catch (Throwable e) {
            boolean found = e.getMessage() != null && e.getMessage().contains(text);
            System.out.println(e.getClass().getSimpleName() + " " + found);
        }
    }
}
```

```kotlin
import p.Asserts

fun fails(): Boolean { panic("condition") }

fun main() {
    Asserts.show("condition") { assert(fails()) { println("message"); "text" } }   // prints: PanicException true
}
```

### smart-casts-after-assert

Section: [10.3](../10-program-execution.md#103-assert), rule 5, and [5.10.4](../05-expressions.md#5104-facts-from-other-constructs), rule 7.

```kotlin
fun f(s: String?, x: Any): Int {
    assert(s != null && x is String)
    return s.length + x.length
}
fun g(r: Result<Int, String>): Int {
    assert(r is Ok) { "not an Ok" }
    return r.value
}
fun h(s: String?): Int {
    assert(!(s == null || s.length == 0))
    return s.length
}

fun main() {
    println(f("ab", "c"))                  // prints: 3
    println(g(Ok(4)))                      // prints: 4
    println(h("abc"))                      // prints: 3
}
```

### a-message-of-assert-that-panics

Section: [10.3](../10-program-execution.md#103-assert), rule 3.

```java
// file: p/Asserts.java
package p;

public class Asserts {
    // calls f, and prints what it throws, and whether the message contains the given text
    public static void show(String text, Runnable f) {
        try {
            f.run();
            System.out.println("passed");
        } catch (Throwable e) {
            boolean found = e.getMessage() != null && e.getMessage().contains(text);
            System.out.println(e.getClass().getSimpleName() + " " + found);
        }
    }
}
```

```kotlin
import p.Asserts

class Bad {
    override fun toString(): String = panic("text")
}

fun main() {
    val n = 1
    Asserts.show("block") { assert(n == 2) { panic("block") } }    // prints: PanicException true
    Asserts.show("text") { assert(n == 2) { Bad() } }      // prints: PanicException true
}
```

### assignments-in-an-argument-of-assert

Section: [10.3](../10-program-execution.md#103-assert), rule 5. The second argument is evaluated after the condition, even if the condition is `true`.

```kotlin
fun f(c: Boolean, m: () -> Any): Int {
    var s: String? = "a"
    assert(s != null, if c { s = null; m } else { m })
    return s.length                        // error: s can be null
}
```

### assert-through-a-function-value

Section: [10.3](../10-program-execution.md#103-assert), rule 5.

```kotlin
fun f(s: String?): Int {
    val check: (Boolean) -> Unit = ::assert
    check(s != null)
    return s.length                        // error: s can be null
}
```

### no-smart-casts-in-the-message-of-assert

Section: [10.3](../10-program-execution.md#103-assert), rule 5.

```kotlin
fun f(s: String?) {
    assert(s != null) { "length ${s.length}" }     // error: s can be null
}
fun g(s: String?): Int {
    assert(s != null || 1 > 2)
    return s.length                        // error: s can be null
}
```

### another-function-with-the-name-assert

Section: [10.3](../10-program-execution.md#103-assert), rule 5. The rule is only about the function of the standard library.

```kotlin
fun assert(condition: Boolean) { }

fun f(s: String?): Int {
    assert(s != null)
    return s.length                        // error: this assert checks nothing
}
```

### arguments-of-assert

Section: [10.3](../10-program-execution.md#103-assert).

```kotlin
fun f(n: Int?) {
    assert(n)                              // error: not a Boolean
    assert(n != null, "message")           // error: the message is a function
    assert(n != null) { "message" }        // OK
    val s: String? = null
    assert(n != null) { s }                // error: the message cannot be null
}
```

### return-in-the-message-of-assert

Section: [10.3](../10-program-execution.md#103-assert). The function is `inline`, so `return` leaves the enclosing function.

```kotlin
fun f(n: Int): Int {
    assert(n > 0) { return -1 }
    return n
}

fun main() {
    println(f(5))                          // prints: 5
    println(f(0))                          // prints: -1
}
```

### tests-pass-and-fail

Section: [10.4.2](../10-program-execution.md#1042-executing-tests), rules 1 to 3. A test that fails does not end the run.

```kotlin
fun load(name: String): Result<Int, String> = if name == "" { Err("no name") } else { Ok(name.length) }

test "passes" {
    println("first")                       // prints: first
    assert(load("ab") == Ok(2))
}
test "a condition is false" {              // fails
    println("second")                      // prints: second
    assert(load("ab") == Ok(3))
    println("not reached")
}
test "a panic" {                           // fails
    panic("stop")
}
test "an error" {                          // fails
    println("fourth")                      // prints: fourth
    val n = load("")?
    println("not reached")
}
test "an exception that is caught" {
    assert(catching<PanicException> { panic("stop") } is Err)
}
test "an assertion that is caught" {
    assert(catching<AssertionError> { assert(1 > 2) } is Err)
}
test "the last one" {
    println(load("abc")?)                  // prints: 3
}
```

### return-in-a-test

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rule 4, and [10.4.2](../10-program-execution.md#1042-executing-tests), rule 2.

```kotlin
test "return" {
    listOf(1, 2, 3).forEach {
        if it == 2 { return }
        println(it)                        // prints: 1
    }
    assert(1 > 2)
}
```

### return-with-a-value-in-a-test

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rule 4.

```kotlin
test "return" {
    if 1 > 2 { return 5 }                  // error: a test has no value
    if 1 > 2 { return Err("a") }           // error
    if 1 > 2 { return Unit }               // error
    if 1 > 2 { return }                    // OK
    val f = fun(n: Int): Int { return n }  // OK: leaves only the anonymous function
    assert(f(1) == 1)
}
test "label" {
    return@label                           // error: the name of a test is not a label
}
```

### errors-of-any-type-in-a-test

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rule 5.

```kotlin
fun a(): Result<Int, String> = Ok(1)
fun b(): Result<Int, Int> = Ok(2)

test "two error types" {
    assert(a()? + b()? == 3)
}
```

### jumps-that-cannot-leave-a-test

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rules 4 and 5.

```kotlin
fun later(f: () -> Unit) { f() }
fun a(): Result<Int, String> = Ok(1)

test "lambdas" {
    later { return }                       // error: later is not an inline function
    later { println(a()?) }                // error
}
```

### statements-in-a-test

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rule 1. The usual rules for the body of a function apply.

```kotlin
fun a(): Result<Int, String> = Ok(1)

test "statements" {
    a()                                    // error: the Result is not used
    1 + 1                                  // error: it has no effect
    undefined()                            // error
}
```

### names-of-tests

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rules 2 and 3. The name is the value of the literal.

```kotlin
fun first(): Int = 1

test "first" { }                           // OK: not the name of a declaration
test "second" { }
test "sec\u006Fnd" { }                     // error: the same name
test "Second" { }                          // OK
```

### a-test-cannot-be-called

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rule 3.

```kotlin
test "first" { }

fun f() {
    first()                                // error: nothing with this name is declared
}
```

### tests-use-private-declarations

Section: [10.4.1](../10-program-execution.md#1041-test-declarations), rule 1.

```kotlin
private val limit = 3
private fun twice(n: Int): Int = n * 2

test "private declarations" {
    println(twice(limit))                  // prints: 6
}
```

### tests-share-the-top-level-properties

Section: [10.4.2](../10-program-execution.md#1042-executing-tests), rule 5. The properties are initialized once, when they are first used.

```kotlin
val log = start()

fun start(): Array<Int> {
    println("start")
    return arrayOf(0)
}

test "no use" {
    println("no use")                      // prints: no use
}
test "first use" {
    log[0] += 1                            // prints: start
    println(log[0])                        // prints: 1
}
test "second use" {
    log[0] += 1
    println(log[0])                        // prints: 2
}
```

### uses-that-do-not-initialize-a-file

Section: [10.4.2](../10-program-execution.md#1042-executing-tests), rule 5, and [7.6.2](../07-declarations.md#762-top-level-properties). The test uses the file for the first time when it calls `r`.

```kotlin
val n = start()

fun start(): Int {
    println("start")
    return 1
}
class C
inline fun direct(): Int = 5
inline val size: Int get() = 6
fun f(): Int = n

test "uses" {
    C()
    println(direct())                      // prints: 5
    println(size)                          // prints: 6
    val r = ::f
    println("reference")                   // prints: reference
    println(r())                           // prints: start | 1
}
```

### tests-of-a-file-whose-initialization-panics

Section: [10.4.2](../10-program-execution.md#1042-executing-tests), rule 5.

```kotlin
val n: Int = panic("no value")
fun f(): Int = 1

test "no use" {
    println("no use")                      // prints: no use
}
test "first use" {                         // fails
    println(f())
}
test "second use" {                        // fails
    println(f())
}
test "a use whose panic is caught" {
    assert(catching<Throwable> { f() } is Err)
}
```

### a-panic-in-another-thread-of-a-test

Section: [10.4.2](../10-program-execution.md#1042-executing-tests), rule 6.

```kotlin
test "a thread" {
    val t = Thread { panic("in the thread") }
    t.start()
    t.join()
    println("end")                         // prints: end
}
```

### tests-are-not-executed-by-the-program

Section: [10.4.1](../10-program-execution.md#1041-test-declarations). When the program is started, the tests are not executed.

```kotlin
fun main() {
    println("main")                        // prints: main
}

test "not executed" {
    println("test")
}
```

### tests-are-checked-in-a-normal-build

Section: [10.4.1](../10-program-execution.md#1041-test-declarations).

```kotlin
fun main() { }

test "an error" {
    undefined()                            // error: tests are checked even if they are not executed
}
```

### tests-are-not-in-the-class-files

Section: [10.4.1](../10-program-execution.md#1041-test-declarations). A file that has only classes and tests has no file class ([8.4.1](../08-java-interop.md#841-file-classes), rule 3).

```kotlin
class C {
    fun f(): Int = 1
}

test "f" {
    assert(C().f() == 1)
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        try {
            Class.forName("CaseGarlic");
            System.out.println("found");
        } catch (ClassNotFoundException e) {
            System.out.println("no file class");   // prints: no file class
        }
    }
}
```

## Rules covered

| Rule | Cases |
| --- | --- |
| 10.1.1 condition 1: type parameters and receiver | `buffered-main-with-type-parameters`, `buffered-main-with-a-receiver`, `other-functions-with-the-name-main` |
| 10.1.1 condition 2: the parameter | `main-without-a-parameter`, `main-with-a-parameter`, `main-with-a-projection`, `main-with-a-vararg-parameter`, `buffered-main-with-nullable-arguments`, `buffered-main-with-two-parameters` |
| 10.1.1 condition 3: the return type | `main-with-an-expression-body`, `main-that-only-returns-an-error`, `return-types-of-main`, `buffered-main-that-returns-a-number`, `buffered-main-with-another-success-type`, `buffered-main-that-never-returns` |
| 10.1.1: visibility and default values | `main-without-a-parameter`, `main-with-a-parameter` |
| 10.1.1: two main functions in a file | `two-main-functions`, `two-main-functions-with-parameters`, `buffered-main-that-is-not-used` |
| 10.1.1: other functions with the name | `other-functions-with-the-name-main`, `a-file-without-a-main-function` |
| 10.1.1: an implementation MUST warn, and what the warning SHOULD say | not checked: a warning |
| 10.1.1: main functions in several files | not checked: needs several files |
| 10.1.1: calling a main function | `two-main-functions`, `main-that-is-called` |
| 10.1.2 step 1: initialization | `initialization-before-main` |
| 10.1.2 step 2: arguments | `main-with-a-parameter`, `exit-status` |
| 10.1.2 step 3: an `Err` | `an-error-from-main`, `main-that-only-returns-an-error`, `exit-status` |
| 10.1.2 step 3: converting the error to a string panics | not checked: the output is that of any other panic |
| 10.1.2 step 4: other threads | `threads-after-main`, `daemon-threads`, `threads-after-an-error-from-main` |
| 10.1.2: the exit status | `exit-status` |
| 10.1.2: ending the program with `System.exit` | `exit-in-main` |
| 10.1.3 rules 1 and 2: the entry point | `the-entry-point` |
| 10.1.3 rule 3: conflicts | `a-conflict-with-the-entry-point` |
| 10.1.3 rule 4: calls from other code | not checked: unspecified |
| 10.2 rule 1: where the annotation is permitted | `where-buffered-output-is-permitted`, `arguments-of-buffered-output`, `buffered-output-for-a-file` |
| 10.2 rule 2: when output is buffered | `output-after-a-buffered-main`, `when-buffered-output-is-written` |
| 10.2 rule 3: one buffer for all output | `buffered-output` |
| 10.2 rule 4: output is not lost | `buffered-output`, `buffered-output-before-a-panic`, `buffered-output-before-exit`, `buffered-output-before-an-error-from-main` |
| 10.2 rule 3: what is not buffered | not checked: that output can appear earlier is permitted, not required |
| 10.2 rule 4: when the buffer is written out, and that this does not block the end | `when-buffered-output-is-written` |
| 10.2 rule 5: output that can be lost | not checked: nothing is required |
| 10.2 rule 6: another stream | `buffered-output-of-another-stream` |
| 10.3 rule 1: the condition | `assert-checks-its-condition`, `assert-with-a-condition-that-panics`, `arguments-of-assert` |
| 10.3 rule 2: always checked | `assert-checks-its-condition` |
| 10.3 rule 3: `message` | `assert-checks-its-condition`, `a-message-of-assert-that-panics`, `return-in-the-message-of-assert` |
| 10.3 rule 4: the source text and the values of the parts SHOULD be shown | not checked: it is not required |
| 10.3 rule 5, 5.10.4 rule 7: smart casts | `smart-casts-after-assert`, `no-smart-casts-in-the-message-of-assert`, `assignments-in-an-argument-of-assert`, `assert-through-a-function-value`, `another-function-with-the-name-assert` |
| 10.4.1 rule 1: the body | `statements-in-a-test`, `tests-use-private-declarations` |
| 10.4.1 rules 2 and 3: names | `names-of-tests`, `a-test-cannot-be-called` |
| 10.4.1 rule 4, 5.13 rule 1: `return` | `return-in-a-test`, `return-with-a-value-in-a-test`, `jumps-that-cannot-leave-a-test` |
| 10.4.1 rule 5: postfix `?` | `tests-pass-and-fail`, `errors-of-any-type-in-a-test`, `jumps-that-cannot-leave-a-test` |
| 10.4.1: tests are always checked | `tests-are-checked-in-a-normal-build` |
| 10.4.1: tests are not in the class files of the program | `tests-are-not-executed-by-the-program`, `tests-are-not-in-the-class-files`. That there is no other class for them is not checked: its name is unspecified |
| 10.4.2 rule 1: the order in a file | `tests-pass-and-fail`, `tests-share-the-top-level-properties` |
| 10.4.2 rule 1: several files | not checked: needs several files |
| 10.4.2 rule 1: main functions are not called | not checked: a block with a main function is not executed as a run of its tests |
| 10.4.2 rule 2: passing and failing | `tests-pass-and-fail`, `return-in-a-test` |
| 10.4.2 rule 3: the others are executed | `tests-pass-and-fail` |
| 10.4.2 rule 4: the report | not checked: its form depends on the implementation |
| 10.4.2 rule 5, 7.6.2: initialization | `uses-that-do-not-initialize-a-file`, `tests-share-the-top-level-properties`, `tests-of-a-file-whose-initialization-panics` |
| 10.4.2 rule 6: other threads | `a-panic-in-another-thread-of-a-test` |
| 10.4.2 rule 7: the exit status, and ending the JVM in a test | not checked: the command that executes the tests depends on the implementation |
