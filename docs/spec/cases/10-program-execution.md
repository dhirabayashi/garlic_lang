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
