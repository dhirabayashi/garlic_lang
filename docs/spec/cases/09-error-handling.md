# Cases: Error handling

These cases check chapter [9](../09-error-handling.md). The format is described in [README.md](README.md).

The cases use `listOf`, `List.forEach`, `List.map`, `run`, and `arrayOf` of the standard library. `forEach`, `map`, and `run` are `inline` functions.

Many cases about panics contain a Java class `Panics` or `Kind`, whose method `show` calls a function and prints the exception that it throws, because the comment `// panics` does not tell the class of the exception. The class `Kind` prints the class named in the table of [9.2.3](../09-error-handling.md#923-panics-of-the-language), of which the exception can be an instance of a subclass.

### propagate-an-error

Section: [9.1.2](../09-error-handling.md#912-postfix-), rules 2 and 3. After an error, nothing else in the function is executed.

```kotlin
fun parse(s: String): Result<Int, String> {
    if s.length == 1 { return Ok(s[0] - '0') }
    return Err("bad $s")
}

fun sum(a: String, b: String): Result<Int, String> {
    val x = parse(a)?
    println("x = $x")
    return Ok(x + parse(b)?)
}

fun main() {
    println(sum("1", "2") == Ok(3))        // prints: x = 1 | true
    println(sum("1", "22") == Err("bad 22"))       // prints: x = 1 | true
    println(sum("11", "2") == Err("bad 11"))       // prints: true
}
```

### propagation-skips-the-rest-of-an-expression

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 2. The operand is evaluated once, and the parts after it are not evaluated.

```kotlin
fun next(n: Int): Result<Int, String> {
    println("next $n")
    return if n < 3 { Ok(n) } else { Err("end") }
}
fun add(a: Int, b: Int, c: Int): Int = a + b + c

fun f(n: Int): Result<Int, String> = Ok(add(next(n)?, next(n + 1)?, next(n + 2)?))

fun main() {
    println(f(0) is Ok)                    // prints: next 0 | next 1 | next 2 | true
    println(f(2) is Ok)                    // prints: next 2 | next 3 | false
}
```

### propagation-as-a-statement

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 3, and [6.3.1](../06-statements.md#631-permitted-expressions).

```kotlin
fun save(ok: Boolean): Result<Unit, String> = if ok { Ok(Unit) } else { Err("full") }

fun twice(ok: Boolean): Result<Int, String> {
    save(true)?
    save(ok)?
    println("saved")
    return Ok(2)
}

fun main() {
    println(twice(true) == Ok(2))          // prints: saved | true
    println(twice(false) == Err("full"))   // prints: true
}
```

### operands-that-are-not-results

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 1.

```kotlin
fun f(a: Int?, b: String, c: Result<Int, String>?): Result<Int, String> {
    val x = a?                             // error: an Int? is not a Result
    val y = b?                             // error: nor is a String
    val z = c?                             // error: the type is nullable
    return Ok(1)
}
fun <T> g(x: T): Result<T, String> = Ok(x?)        // error: T need not be a Result
```

### operands-with-other-result-types

Section: [9.1.1](../09-error-handling.md#911-success-type-and-error-type), and 9.1.2, rules 1 and 3. The operand can be a type parameter, or have a projection.

```kotlin
fun <R : Result<Int, String>> bounded(r: R): Result<Int, String> = Ok(r? + 1)
fun star(r: Result<Int, *>): Result<Int, Any?> = Ok(r? + 1)
fun always(r: Ok<Int>): Result<Int, String> = Ok(r? + 1)
fun nested(r: Result<Result<Int, String>, String>): Result<Int, String> = Ok(r?? + 1)
fun absent(r: Result<String?, String>): Result<Int, String> = Ok(r??.length ?: 0)

fun main() {
    println(bounded(Ok(1)) == Ok(2))       // prints: true
    println(bounded(Err("b")) == Err("b")) // prints: true
    println(star(Err(5)) == Err(5))        // prints: true
    println(always(Ok(1)) == Ok(2))        // prints: true
    println(nested(Ok(Ok(1))) == Ok(2))    // prints: true
    println(nested(Ok(Err("in"))) == Err("in"))    // prints: true
    println(nested(Err("out")) == Err("out"))      // prints: true
    println(absent(Ok(null)) == Ok(0))     // prints: true
}
```

### propagation-of-an-err

Section: [9.1.1](../09-error-handling.md#911-success-type-and-error-type), and 9.1.2, rule 3. The success type of an `Err` is `Nothing`, so the end of the function cannot be reached.

```kotlin
fun fail(n: Int): Result<Int, String> {
    Err("n = $n")?
}

fun main() {
    println(fail(3) == Err("n = 3"))       // prints: true
}
```

### propagation-from-an-inline-lambda

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 4. The enclosing function is left, not the lambda.

```kotlin
fun parse(s: String): Result<Int, String> {
    if s.length == 1 { return Ok(s[0] - '0') }
    return Err("bad $s")
}

fun sum(xs: List<String>): Result<Int, String> {
    var total = 0
    xs.forEach { total += parse(it)? }
    println("done")
    return Ok(total)
}
fun nested(xs: List<String>): Result<Int, String> {
    var n = 0
    xs.forEach { s -> n += run { parse(s)? } }
    println("after")
    return Ok(n)
}

fun main() {
    println(sum(listOf("1", "2")) == Ok(3))        // prints: done | true
    println(sum(listOf("1", "22", "3")) == Err("bad 22"))  // prints: true
    println(nested(listOf("1", "2")) == Ok(3))     // prints: after | true
    println(nested(listOf("1", "22")) == Err("bad 22"))    // prints: true
}
```

### propagation-in-other-lambdas

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 4. The type of the lambda makes no difference.

```kotlin
fun later(f: () -> Result<Int, String>): Result<Int, String> = f()

fun f(r: Result<Int, String>): Result<Int, String> {
    val g: () -> Result<Int, String> = { Ok(r? + 1) }      // error: return is not permitted here
    return later { Ok(r? + 1) }            // error: later is not an inline function
}
```

### propagation-from-other-functions

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 4, and [5.13](../05-expressions.md#513-jump-expressions), rule 1. The innermost function is left.

```kotlin
fun later(f: () -> Result<Int, String>): Result<Int, String> = f()
inline fun half(r: Result<Int, String>): Result<Int, String> = Ok(r? / 2)

class Box(val r: Result<Int, String>) {
    val next: Result<Int, String>
        get() { return Ok(r? + 1) }
}

fun f(r: Result<Int, String>): Int {
    fun local(): Result<Int, String> = Ok(r? + 1)
    println(local() == Err("x"))           // prints: true
    println(later(fun(): Result<Int, String> { return Ok(r? + 1) }) == Err("x"))      // prints: true
    println(half(r) == Err("x"))           // prints: true
    println(Box(r).next == Err("x"))       // prints: true
    return 7
}

fun main() {
    println(f(Err("x")))                   // prints: 7
}
```

### propagation-without-a-function-to-leave

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 4, and [5.13](../05-expressions.md#513-jump-expressions), rules 1, 4, and 5.

```kotlin
val r: Result<Int, String> = Ok(1)
val top: Int = r?                          // error: there is no function
fun f(n: Int = r?): Result<Int, String> = Ok(n)    // error: a default value

open class Base(val n: Int)
class A(n: Int = r?) {                     // error: a default value
    val x: Int = r?                        // error: the initializer of a property
    init {
        println(r?)                        // error: an init block
    }
    constructor(s: String) : this(r?)      // error: an argument of this(...)
}
class C : Base(r?)                         // error: an argument for the superclass
class D : Base {
    constructor(s: String) : super(r?)     // error: an argument of super(...)
}

fun g(): Result<Int, String> {
    class B : Base(r?)                     // error: does not belong to the body of g
    class E {
        val y: Int = r?                    // error: the initializer of a property
        init {
            println(r?)                    // error: an init block
        }
    }
    fun h(n: Int = r?): Result<Int, String> = Ok(n)        // error: a default value
    return h()
}
```

### return-in-other-functions

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 4: [5.13](../05-expressions.md#513-jump-expressions), rule 1. A `return` can leave getters, setters, and secondary constructors.

```kotlin
class A(var n: Int) {
    val size: Int
        get() {
            if n < 0 { return 0 }
            return n
        }
    var limit: Int
        get() = n
        set(value) {
            if value < 0 { return }
            n = value
        }
    constructor(s: String) : this(s.length) {
        if n == 0 { return }
        println("not empty")
    }
}

fun main() {
    val a = A(-1)
    a.limit = -5
    println("${a.size} ${a.n}")            // prints: 0 -1
    a.limit = 4
    println(a.size)                        // prints: 4
    println(A("").size)                    // prints: 0
    println(A("ab").size)                  // prints: not empty | 2
}
```

### return-where-no-function-is-left

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 4: [5.13](../05-expressions.md#513-jump-expressions), rules 1, 4, 5, and 6.

```kotlin
fun f(n: Int = return 1): Int = n          // error: a default value
val top: Int = return 1                    // error: no function
fun g() = return 1                         // error: the return type is inferred
class A {
    init { return }                        // error: an init block
}
open class B(val n: Int)
fun h(): Int {
    class C : B(return 1)                  // error: does not belong to the body of h
    return 2
}
```

### return-type-of-the-function-that-is-left

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 5.

```kotlin
fun a(r: Result<Int, String>) { println(r?) }      // error: returns Unit
fun b(r: Result<Int, String>): Int = r?            // error: returns an Int
fun c(r: Result<Int, String>): Any = r?            // error: Any is not a Result type
fun d(r: Result<Int, String>): Result<Int, String>? = Ok(r?)       // error: the return type is nullable
fun e(r: Result<Int, String>): Ok<Int> = Ok(r?)    // error: an Err is not an Ok
fun g(r: Result<Int, String>) = Ok(r?)     // error: the return type is inferred
class C(val r: Result<Int, String>) {
    val x get() = Ok(r?)                   // error: the type is inferred
    var y: Int
        get() = 1
        set(value) {
            println(r?)                    // error: a setter returns Unit
        }
    constructor(n: Int, q: Result<Int, String>) : this(q) {
        println(q?)                        // error: a constructor returns Unit
    }
}
fun main() {
    val r: Result<Int, String> = Ok(1)
    println(r?)                            // error: main returns Unit
    val h = fun() = Ok(r?)                 // error: the return type is inferred
}
```

### subtypes-of-the-error-type

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 5.

```kotlin
sealed class ConfigError
class Missing(val path: String) : ConfigError()
class Invalid(val line: Int) : ConfigError()

fun read(path: String): Result<String, Missing> = if path == "" { Err(Missing("none")) } else { Ok(path) }
fun check(text: String): Result<Int, Invalid> = if text == "x" { Err(Invalid(3)) } else { Ok(1) }
fun load(path: String): Result<Int, ConfigError> = Ok(check(read(path)?)?)

fun show(r: Result<Int, ConfigError>): String = when r {
    is Ok -> "ok"
    is Err -> when val e = r.error {
        is Missing -> "missing ${e.path}"
        is Invalid -> "invalid ${e.line}"
    }
}

fun main() {
    println(show(load("a")))               // prints: ok
    println(show(load("")))                // prints: missing none
    println(show(load("x")))               // prints: invalid 3
}
```

### other-error-types

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 5. Errors are not converted.

```kotlin
sealed class ConfigError
class Missing : ConfigError()

fun a(r: Result<Int, ConfigError>): Result<Int, Missing> = Ok(r?)  // error: a ConfigError need not be a Missing
fun b(r: Result<Int, Int>): Result<Int, String> = Ok(r?)   // error: an Int is not a String
fun c(r: Result<Int, Int32>): Result<Int, Int> = Ok(r?)    // error: errors are not widened
fun d(r: Result<Int, String?>): Result<Int, String> = Ok(r?)       // error: the error can be null
```

### type-arguments-from-the-result-of-propagation

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 6.

```kotlin
fun <T, E> pick(ok: Boolean, x: Any, e: Any): Result<T, E> = if ok { Ok(x as T) } else { Err(e as E) }
fun small(): Result<Int32, String> = Ok(5)

fun <E> fail(e: Any): Result<Int, E> = Err(e as E)
fun g(): Result<Int, String> {
    val n = fail("x")?                     // E = String, from the return type of g
    return Ok(n)
}

fun f(ok: Boolean): Result<String, String> {
    val s: String = pick(ok, "a", "b")?    // T = String, E = String
    val n: Int = small()?                  // the Int32 is widened
    return Ok("$s$n")
}

fun main() {
    println(g() == Err("x"))               // prints: true
    println(f(true) == Ok("a5"))           // prints: true
    println(f(false) == Err("b"))          // prints: true
}
```

### type-arguments-that-propagation-does-not-determine

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 6.

```kotlin
fun <T> pick(): Result<T, String> = Err("none")

fun f(): Result<String, String> {
    val s = pick()?                        // error: T cannot be inferred
    val t = pick<String>()?                // OK
    return Ok(t)
}
```

### smart-cast-after-propagation

Section: [9.1.2](../09-error-handling.md#912-postfix-): [5.10.4](../05-expressions.md#5104-facts-from-other-constructs), rule 1.

```kotlin
fun f(r: Result<Int, String>): Result<Int, String> {
    r?
    return Ok(r.value + 1)                 // r is an Ok<Int>
}
fun g(r: Result<String, String>): Result<Int, String> {
    val n = r?.length
    return Ok(r.value.length + n)
}

fun main() {
    println(f(Ok(1)) == Ok(2))             // prints: true
    println(f(Err("x")) == Err("x"))       // prints: true
    println(g(Ok("ab")) == Ok(4))          // prints: true
}
```

### member-access-on-a-result

Section: [9.1.3](../09-error-handling.md#913--and-assignment).

```kotlin
class User(var name: String, var age: Int)
val ann = User("ann", 1)
fun find(ok: Boolean): Result<User, String> {
    println("find")
    return if ok { Ok(ann) } else { Err("no user") }
}
fun step(): Int {
    println("step")
    return 2
}
fun value(): String {
    println("value")
    return "bo"
}

fun length(ok: Boolean): Result<Int, String> = Ok(find(ok)?.name.length)
fun rename(ok: Boolean): Result<Unit, String> {
    find(ok)?.name = value()
    return Ok(Unit)
}

fun older(ok: Boolean): Result<Unit, String> {
    find(ok)?.age += step()
    return Ok(Unit)
}
fun birthday(ok: Boolean): Result<Unit, String> {
    find(ok)?.age++
    return Ok(Unit)
}

fun main() {
    println(length(true) == Ok(3))         // prints: find | true
    println(length(false) == Err("no user"))       // prints: find | true
    println(rename(true) is Ok)            // prints: find | value | true
    println(ann.name)                      // prints: bo
    println(rename(false) is Ok)           // prints: find | false
    println(older(true) is Ok)             // prints: find | step | true
    println(older(false) is Ok)            // prints: find | false
    println(birthday(true) is Ok)          // prints: find | true
    println(birthday(false) is Ok)         // prints: find | false
    println(ann.age)                       // prints: 4
}
```

### member-access-on-a-result-is-a-propagation

Section: [9.1.3](../09-error-handling.md#913--and-assignment): the rules for `e?` apply.

```kotlin
class User(var name: String)

fun a(r: Result<User, String>): Int = r?.name.length       // error: returns an Int
fun b(r: Result<User, String>) {
    r?.name = "x"                          // error: returns Unit
}
fun c(r: Result<User?, String>): Result<String, String> = Ok(r?.name)      // error: the success value can be null
fun d(r: Result<User, String>?): Result<String, String> = Ok(r?.name)      // error: the type is nullable
```

### else-clause

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rules 2 and 3. The block is evaluated only for an error.

```kotlin
fun parse(s: String): Result<Int, String> {
    if s.length == 1 { return Ok(s[0] - '0') }
    return Err("bad $s")
}

fun main() {
    val a = parse("5") else { -1 }
    println(a)                             // prints: 5
    val b = parse("55") else {
        println(it)                        // prints: bad 55
        it.length
    }
    println(b)                             // prints: 6
    println(1 + (parse("x1") else { 10 })) // prints: 11
}
```

### else-clause-evaluates-its-operand-once

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 2.

```kotlin
fun load(n: Int): Result<Int, String> {
    println("load $n")
    return if n < 3 { Ok(n) } else { Err("end") }
}
fun other(): Int {
    println("other")
    return 9
}

fun main() {
    val a = load(1) else { other() }       // prints: load 1
    println(a)                             // prints: 1
    val b = load(5) else { other() }       // prints: load 5 | other
    println(b)                             // prints: 9
}
```

### else-clause-with-other-result-types

Section: [9.1.1](../09-error-handling.md#911-success-type-and-error-type), and 9.1.4, rules 1, 5, and 7.

```kotlin
fun <R : Result<Int, String>> bounded(r: R): Int = r else { it.length }
fun star(r: Result<Int, *>): Any? = r else { it }
fun always(r: Ok<Int>): Int = r else { 0 }
fun never(r: Err<String>): Int = r else { it.length }
fun report(r: Err<String>): Int {
    r else { println(it) }
    return 1
}

fun main() {
    println(bounded(Err("abc")))           // prints: 3
    println(star(Err("e")))                // prints: e
    println(always(Ok(1)))                 // prints: 1
    println(never(Err("ab")))              // prints: 2
    println(report(Err("x")))              // prints: x | 1
}
```

### else-clause-statement-on-an-err

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 7. The success type is `Nothing`, but the end of the block can be reached.

```kotlin
fun f(): Int {
    Err("x") else { println(it) }
}                                          // error: the end can be reached
fun g(r: Result<Int, String>): Int {
    if r is Err {
        r else { println(it) }
    }
    return r.value                         // error: r can still be an Err
}
```

### operands-with-smart-casts

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 1, and [9.1.4](../09-error-handling.md#914-the-else-clause), rule 1. The type after smart casts counts.

```kotlin
fun f(r: Result<Int, String>?): Result<Int, String> {
    if r == null { return Ok(0) }
    return Ok(r? + 1)
}
fun g(r: Any): Int {
    if r !is Err { return 0 }
    return r else { 7 }
}

fun main() {
    println(f(null) == Ok(0))              // prints: true
    println(f(Ok(1)) == Ok(2))             // prints: true
    println(g(Err("x")))                   // prints: 7
}
```

### operands-that-are-null-in-spite-of-their-type

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 7, and [9.1.4](../09-error-handling.md#914-the-else-clause), rule 8.

```kotlin
interface Source<T> { fun next(): T }

fun propagate(s: Source<Result<Int, String>>): Boolean {
    val f = fun(): Result<Int, String> = Ok(s.next()?)
    return f() is Ok
}
fun replace(s: Source<Result<Int, String>>): Int = s.next() else { 0 }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        check("?", () -> CaseGarlic.propagate(() -> null));    // prints: ? panicked
        check("else", () -> CaseGarlic.replace(() -> null));   // prints: else panicked
    }
    static void check(String name, Runnable r) {
        try {
            r.run();
            System.out.println(name + " returned");
        } catch (Throwable e) {
            System.out.println(name + " panicked");
        }
    }
}
```

### else-clause-operands

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 1.

```kotlin
fun f(a: Int?, b: String, c: Result<Int, String>?) {
    val x = a else { 0 }                   // error: an Int? is not a Result. Use ?:
    val y = b else { "" }                  // error: nor is a String
    val z = c else { 0 }                   // error: the type is nullable
}
```

### jumps-in-an-else-clause

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 4.

```kotlin
fun parse(s: String): Result<Int, String> {
    if s.length == 1 { return Ok(s[0] - '0') }
    return Err("bad $s")
}

fun convert(s: String): Result<Int, Int> {
    val n = parse(s) else { return Err(it.length) }
    return Ok(n)
}
fun retry(a: String, b: String): Result<Int, String> = Ok(parse(a) else { parse(b)? })
fun first(xs: List<String>): Int {
    var sum = 0
    for x in xs {
        val n = parse(x) else {
            if it == "bad stop" { break }
            continue
        }
        sum += n
    }
    return sum
}

fun main() {
    println(convert("7") == Ok(7))         // prints: true
    println(convert("77") == Err(6))       // prints: true
    println(retry("11", "2") == Ok(2))     // prints: true
    println(retry("11", "22") == Err("bad 22"))    // prints: true
    println(first(listOf("1", "xx", "2", "stop", "4")))    // prints: 3
}
```

### jumps-in-an-else-clause-in-a-lambda

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 4. The block belongs to the lambda, and jumps in it are those of the lambda.

```kotlin
fun later(f: () -> Int): Int = f()
fun f(r: Result<Int, String>): Int = later {
    r else { return 0 }                    // error: later is not an inline function
}
fun g(r: Result<Int, String>): Int = later {
    r else { return@later 0 }              // OK
}
```

### type-of-an-else-clause

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 5.

```kotlin
fun small(ok: Boolean): Result<Int32, String> = if ok { Ok(5) } else { Err("e") }
fun name(): Result<String?, String> = Ok(null)

fun f(): Int {
    val a = small(true) else { return 0 }  // Int32
    val b: Int32 = a
    val c: Int = small(false) else { 3_000_000_000 }       // the success value would be widened
    val d: String? = name() else { "none" }
    val e: Any = small(false) else { it }
    println("$b $c $d $e")                 // prints: 5 3000000000 null e
    val g: Int = small(true) else { 3_000_000_000 }        // the Int32 is widened
    val h = small(true) else { 3_000_000_000 }     // the common supertype is Int
    val i: Int = h
    val j = small(true) else { null }      // Int32?
    println("$g $i ${j ?: 0}")             // prints: 5 5 5
    return 1
}

fun main() {
    println(f())                           // prints: 1
}
```

### type-of-an-else-clause-does-not-fit

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 5.

```kotlin
fun f(r: Result<Int, String>, n: Result<String?, String>) {
    val a: Int = r else { "none" }         // error: the block gives a String
    val b: Int = r else { println(it) }    // error: the block gives Unit
    val c: String = n else { "none" }      // error: the success value can be null
    val d: String = r else { "none" }      // error: the success value is an Int
    val e: Int = r else { }                // error: the block gives Unit
}
```

### type-arguments-in-an-else-clause

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 6.

```kotlin
fun <T> pick(x: Any): Result<T, String> = if x is String { Ok(x as T) } else { Err("none") }

fun main() {
    val s: String = pick("a") else { "b" }
    val t: String = pick(1) else { "b" }
    println(s + t)                         // prints: ab
}
```

### type-arguments-that-an-else-clause-does-not-determine

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 6.

```kotlin
fun <T> pick(): Result<T, String> = Err("none")
fun <E> fail(): Result<Int, E> = Err("x" as E)

fun f() {
    val s = pick() else { "b" }            // error: T cannot be inferred
    val n: Int = fail() else { 0 }         // error: E cannot be inferred
}
```

### operand-of-an-else-clause-has-no-expected-type

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 6. The type of `it` does not depend on the expected type of the whole expression.

```kotlin
fun f(r: Result<Int, String>?): Int {
    val n: Int = r ?: Err("none") else { it.length }
    return n
}
fun g(c: Boolean, f: () -> Unit) {
    run { Err("x") else { if c { f() } } }
}

fun main() {
    println(f(null))                       // prints: 4
    println(f(Ok(1)))                      // prints: 1
    g(true, { println("called") })         // prints: called
}
```

### return-before-a-property-is-assigned

Section: [9.1.2](../09-error-handling.md#912-postfix-), rule 4: [7.7.3](../07-declarations.md#773-initialization). A secondary constructor can be left with `return`, but only after the properties have been assigned.

```kotlin
class A {
    val x: Int
    constructor(c: Boolean) {
        if c { return }                    // error: x has not been assigned
        x = 1
    }
}
class B {
    val x: Int
    constructor(c: Boolean) {
        x = 1
        if c { return }                    // OK
        println(x)
    }
}
```

### else-clause-as-a-statement

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 7.

```kotlin
fun save(ok: Boolean): Result<Int, String> = if ok { Ok(1) } else { Err("full") }

fun main() {
    save(false) else { }
    save(true) else { println(it) }
    save(false) else { println(it) }       // prints: full
    listOf(1).forEach { save(false) else { println("$it!") } }     // prints: full!
}
```

### else-clause-statement-errors

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 7.

```kotlin
fun save(): Result<Int, String> = Ok(1)
fun nested(): Result<Result<Int, String>, String> = Ok(Ok(1))

fun f() {
    save() else { 0 }                      // error: the 0 is not used
    save() else { save() }                 // error: the second result is not used
    nested() else { }                      // error: the success value is a Result that is not used
}
```

### it-in-an-else-clause

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 3. The innermost `it` counts.

```kotlin
fun parse(s: String): Result<Int, String> {
    if s.length == 1 { return Ok(s[0] - '0') }
    return Err("bad $s")
}

fun main() {
    listOf("1", "22").forEach {
        val n = parse(it) else { it.length }
        println("$it $n")                  // prints: 1 1 | 22 6
    }
    listOf("33").forEach { s ->
        parse(s) else { println("$s $it") }        // prints: 33 bad 33
    }
    val m = parse("44") else {
        val k = parse("5" + it) else { it.length }
        k + it.length
    }
    println(m)                             // prints: 17
    parse("66") else { run { println(it) } }       // prints: bad 66
    parse("66") else { listOf(1).forEach { println(it) } }         // prints: 1
}
```

### it-cannot-be-assigned

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 3.

```kotlin
fun f(r: Result<Int, String>): Int {
    val n = r else {
        it = "x"                           // error: it is like a val
        0
    }
    println(it)                            // error: there is no it outside the block
    return n
}
```

### smart-cast-in-an-else-clause

Section: [9.1.4](../09-error-handling.md#914-the-else-clause): [5.10.4](../05-expressions.md#5104-facts-from-other-constructs), rule 6.

```kotlin
fun f(r: Result<Int, String>): Int {
    r else {
        println(r.error)                   // r is an Err<String>
        return 0
    }
    return r.value                         // r is an Ok<Int>
}

fun main() {
    println(f(Ok(2)))                      // prints: 2
    println(f(Err("x")))                   // prints: x | 0
}
```

### no-smart-cast-after-an-else-clause-that-ends

Section: [9.1.4](../09-error-handling.md#914-the-else-clause): [5.10.4](../05-expressions.md#5104-facts-from-other-constructs), rule 6.

```kotlin
fun f(r: Result<Int, String>): Int {
    r else { println(it) }
    return r.value                         // error: r can still be an Err
}
```

### assignment-in-an-else-clause

Section: [9.1.4](../09-error-handling.md#914-the-else-clause), rule 4, and [6.2.3](../06-statements.md#623-definite-assignment).

```kotlin
fun f(r: Result<Int, String>): String {
    val message: String
    val n = r else {
        message = it
        println(message)                   // OK: assigned in the block
        0
    }
    return message                         // error: not assigned if r is an Ok
}
```

### a-panic-leaves-every-caller

Section: [9.2.1](../09-error-handling.md#921-the-effect-of-a-panic), rules 1 and 4. The panic is not caught, so it ends the program.

```kotlin
fun inner(n: Int): Int {
    if n == 2 { panic("two") }
    println("inner $n")
    println("inner ends")
    return n
}
fun outer(n: Int): Int {
    val x = inner(n)
    println("outer ends")
    return x
}

fun main() {
    println(outer(1))                      // prints: inner 1 | inner ends | outer ends | 1
    println("next")                        // prints: next
    outer(2)                               // panics
    println("end")
}
```

### a-panic-skips-the-rest-of-an-expression

Section: [9.2.1](../09-error-handling.md#921-the-effect-of-a-panic), rules 1 and 2. What was evaluated before the panic keeps its effect.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import p.Panics

var log = ""
fun step(s: String): Int {
    log += s
    if s == "x" { panic("step") }
    return 1
}
fun add(a: Int, b: Int, c: Int): Int = a + b + c

fun main() {
    Panics.show { add(step("a"), step("x"), step("b")) }   // prints: PanicException: step
    println(log)                           // prints: ax
    var n = 5
    Panics.show { n = step("x"); n }       // prints: PanicException: step
    println(n)                             // prints: 5
}
```

### a-panic-in-another-thread

Section: [9.2.1](../09-error-handling.md#921-the-effect-of-a-panic), rule 4. A panic ends only its own thread.

```kotlin
fun main() {
    val t = Thread {
        println("thread")                  // prints: thread
        panic("in the thread")
        println("not reached")
    }
    t.start()
    t.join()
    println("main continues")              // prints: main continues
}
```

### java-exceptions-are-panics

Section: [9.2.1](../09-error-handling.md#921-the-effect-of-a-panic), and [9.2.3](../09-error-handling.md#923-panics-of-the-language). An exception of a Java method keeps its class, and closes what `use` has to close.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```java
// file: p/Files.java
package p;

import java.io.IOException;

public class Files {
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new IOException("no name");
        return name.length();
    }
}
```

```kotlin
import p.Files
import p.Panics

class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun load(name: String): Int {
    Res("a").use {
        println(Files.size(name))
        return 1
    }
}

fun main() {
    Panics.show { load("x") }              // prints: 1 | close a | 1
    Panics.show { load("") }               // prints: close a | IOException: no name
}
```

### garlic-methods-have-no-throws-clause

Section: [9.2.1](../09-error-handling.md#921-the-effect-of-a-panic), rule 5. `javac` rejects a `catch` of a checked exception that no method in the `try` block declares.

```kotlin
fun load(): Int {
    panic(java.io.IOException("gone"))
}
```

```java
// file: Test.java
public class Test {
    static void f() {
        try {
            CaseGarlic.load();
        } catch (java.io.IOException e) { }    // error: load does not declare it
    }
}
```

### java-catches-a-checked-exception-from-garlic

Section: [9.2.1](../09-error-handling.md#921-the-effect-of-a-panic), rules 3 and 5.

```kotlin
fun load(): Int {
    panic(java.io.IOException("gone"))
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        try {
            CaseGarlic.load();
        } catch (Exception e) {
            System.out.println(e instanceof java.io.IOException);  // prints: true
            System.out.println(e.getMessage());    // prints: gone
        }
        System.out.println("end");         // prints: end
    }
}
```

### panic-with-a-message

Section: [9.2.2](../09-error-handling.md#922-the-function-panic), rules 1 and 3.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import p.Panics

fun digit(c: Char): Int {
    if c >= '0' && c <= '9' { return c - '0' }
    panic("not a digit: $c")               // the end of the function cannot be reached
}
fun first(s: String?): Char {
    val x = s ?: panic("no string")
    return x[0]
}

fun main() {
    Panics.show { digit('7') }             // prints: 7
    Panics.show { digit('x') }             // prints: PanicException: not a digit: x
    Panics.show { first("abc") }           // prints: a
    Panics.show { first(null) }            // prints: PanicException: no string
    println(Panics.caught { panic("a") } is RuntimeException)      // prints: true
}
```

### panic-with-an-exception

Section: [9.2.2](../09-error-handling.md#922-the-function-panic), rules 2 and 3. The object is thrown as it is.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import java.io.IOException
import p.Panics

fun main() {
    val checked = IOException("disk")
    println(Panics.caught { panic(checked) } === checked)          // prints: true
    val general: Throwable = checked
    println(Panics.caught { panic(general) } === checked)          // prints: true
    val own = PanicException("own")
    println(Panics.caught { panic(own) } === own)  // prints: true
    Panics.show { panic(own) }             // prints: PanicException: own
}
```

### panic-arguments

Section: [9.2.2](../09-error-handling.md#922-the-function-panic), rule 3.

```kotlin
fun f(e: Throwable?, x: Any, n: Int) {
    if n == 1 { panic() }                  // error: an argument is needed
    if n == 2 { panic(n) }                 // error: neither a String nor a Throwable
    if n == 3 { panic(null) }              // error: neither parameter is nullable
    if n == 4 { panic(e) }                 // error: e can be null
    if n == 5 { panic(x) }                 // error: the static type is Any
    if n == 6 { panic("$n") }              // OK
    if e != null { panic(e) }              // OK: a smart cast
}
class MyPanic(message: String) : PanicException(message)           // error: PanicException is final
```

### an-exception-for-java

Section: [9.2.2](../09-error-handling.md#922-the-function-panic), rule 2. Java code can catch the exception that a Garlic class throws from an overriding function.

```java
// file: p/Source.java
package p;

import java.io.IOException;

public interface Source {
    String read() throws IOException;
}
```

```java
// file: p/Client.java
package p;

import java.io.IOException;

public class Client {
    public static void printAll(Source s) {
        try {
            while (true) System.out.println(s.read());
        } catch (IOException e) {
            System.out.println("stopped: " + e.getMessage());
        }
    }
}
```

```kotlin
import java.io.IOException
import p.Source
import p.Client

class Lines(val lines: Array<String>) : Source {
    var next = 0
    override fun read(): String {
        if next == lines.size { panic(IOException("end")) }
        return lines[next++]
    }
}

fun main() {
    Client.printAll(Lines(arrayOf("a", "b")))      // prints: a | b | stopped: end
}
```

### exceptions-of-arithmetic

Section: [9.2.3](../09-error-handling.md#923-panics-of-the-language). The checks of [4.5.2](../04-conversions.md#452-integer-arithmetic) also apply to compound assignments and conversions.

```java
// file: p/Kind.java
package p;

import java.util.Set;
import java.util.function.Supplier;

public class Kind {
    static final Set<String> NAMES = Set.of("ArithmeticException", "IndexOutOfBoundsException",
            "NegativeArraySizeException", "IllegalArgumentException", "NullPointerException",
            "ClassCastException", "ArrayStoreException", "Throwable");
    // calls f, and prints the class of the table that the exception belongs to
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            Class<?> c = e.getClass();
            while (!NAMES.contains(c.getSimpleName())) c = c.getSuperclass();
            System.out.println(c.getSimpleName());
        }
    }
}
```

```kotlin
import p.Kind

fun main() {
    val big = Int.MAX_VALUE
    val low = Int.MIN_VALUE
    val zero = 0
    val small: Int32 = 2_000_000_000
    val c = 'a'
    val huge = 1n shl 100
    Kind.show { big + 1 }                  // prints: ArithmeticException
    Kind.show { small * small }            // prints: ArithmeticException
    Kind.show { -low }                     // prints: ArithmeticException
    Kind.show { var n = big; n++; n }      // prints: ArithmeticException
    Kind.show { var n = big; n += 1; n }   // prints: ArithmeticException
    Kind.show { 1 / zero }                 // prints: ArithmeticException
    Kind.show { 1 % zero }                 // prints: ArithmeticException
    Kind.show { 1n / (huge - huge) }       // prints: ArithmeticException
    Kind.show { big.toInt32() }            // prints: ArithmeticException
    Kind.show { huge.toInt() }             // prints: ArithmeticException
    Kind.show { (0.0 / 0.0).toInt() }      // prints: ArithmeticException
    Kind.show { big.toChar() }             // prints: ArithmeticException
    Kind.show { c - 98 }                   // prints: ArithmeticException
    Kind.show { 1n shl big }               // prints: ArithmeticException
}
```

### exceptions-of-indexes-and-sizes

Section: [9.2.3](../09-error-handling.md#923-panics-of-the-language). An index or a size that does not fit in 32 bits is treated in the same way.

```java
// file: p/Kind.java
package p;

import java.util.Set;
import java.util.function.Supplier;

public class Kind {
    static final Set<String> NAMES = Set.of("ArithmeticException", "IndexOutOfBoundsException",
            "NegativeArraySizeException", "IllegalArgumentException", "NullPointerException",
            "ClassCastException", "ArrayStoreException", "Throwable");
    // calls f, and prints the class of the table that the exception belongs to
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            Class<?> c = e.getClass();
            while (!NAMES.contains(c.getSimpleName())) c = c.getSuperclass();
            System.out.println(c.getSimpleName());
        }
    }
}
```

```kotlin
import p.Kind

fun main() {
    val xs = arrayOf(1, 2)
    val list = listOf(1, 2)
    val s = "ab"
    val far = 4_294_967_296
    val size = -1
    Kind.show { xs[2] }                    // prints: IndexOutOfBoundsException
    Kind.show { xs[far] }                  // prints: IndexOutOfBoundsException
    Kind.show { xs[size] += 1; 0 }         // prints: IndexOutOfBoundsException
    Kind.show { list[2] }                  // prints: IndexOutOfBoundsException
    Kind.show { s[-1] }                    // prints: IndexOutOfBoundsException
    Kind.show { s[far] }                   // prints: IndexOutOfBoundsException
    Kind.show { Array<Int>(size) }         // prints: NegativeArraySizeException
    Kind.show { Array<Int>(-far) }         // prints: NegativeArraySizeException
    Kind.show { Array<Int>(far) }          // prints: IllegalArgumentException
    Kind.show { Array<Int>(far) { it } }   // prints: IllegalArgumentException
}
```

### exceptions-of-null-and-casts

Section: [9.2.3](../09-error-handling.md#923-panics-of-the-language). A cast of `null` is a `NullPointerException`, as in Kotlin.

```java
// file: p/Kind.java
package p;

import java.util.Set;
import java.util.function.Supplier;

public class Kind {
    static final Set<String> NAMES = Set.of("ArithmeticException", "IndexOutOfBoundsException",
            "NegativeArraySizeException", "IllegalArgumentException", "NullPointerException",
            "ClassCastException", "ArrayStoreException", "Throwable");
    // calls f, and prints the class of the table that the exception belongs to
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            Class<?> c = e.getClass();
            while (!NAMES.contains(c.getSimpleName())) c = c.getSuperclass();
            System.out.println(c.getSimpleName());
        }
    }
}
```

```kotlin
import p.Kind

fun <T> unchecked(x: Any?): T = x as T

fun main() {
    val none: String? = null
    val nothing: Any? = null
    val text: Any? = "text"
    Kind.show { none!! }                   // prints: NullPointerException
    Kind.show { nothing as String }        // prints: NullPointerException
    Kind.show { nothing as Int }           // prints: NullPointerException
    Kind.show { nothing as String? }       // prints: null
    Kind.show { text as Int }              // prints: ClassCastException
    Kind.show { text as Int? }             // prints: ClassCastException
    Kind.show { unchecked<Int>(text) + 1 } // prints: ClassCastException
    Kind.show { unchecked<Int>(nothing) + 1 }      // prints: NullPointerException
    println(unchecked<Int?>(nothing))      // prints: null
    val words: Any = arrayOf("a")
    val array = words as Array<Any?>
    Kind.show { array[0] = 1; 0 }          // prints: ArrayStoreException
}
```

### exceptions-of-null-from-java

Section: [9.2.3](../09-error-handling.md#923-panics-of-the-language), for [8.2.6](../08-java-interop.md#826-null-checks) and [8.4.9](../08-java-interop.md#849-null-checks-of-arguments).

```java
// file: p/Kind.java
package p;

import java.util.Set;
import java.util.function.Supplier;

public class Kind {
    static final Set<String> NAMES = Set.of("ArithmeticException", "IndexOutOfBoundsException",
            "NegativeArraySizeException", "IllegalArgumentException", "NullPointerException",
            "ClassCastException", "ArrayStoreException", "Throwable");
    // calls f, and prints the class of the table that the exception belongs to
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            Class<?> c = e.getClass();
            while (!NAMES.contains(c.getSimpleName())) c = c.getSuperclass();
            System.out.println(c.getSimpleName());
        }
    }
}
```

```java
// file: p/Liar.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Liar {
    public static String name() { return null; }
}
```

```kotlin
import p.Kind
import p.Liar

interface Stop {
    fun stop(): Nothing
}
fun length(s: String): Int = s.length
fun call(s: Stop): Int { s.stop() }
fun number(f: () -> Int): Int = f()
fun unwrap(f: () -> Result<Int, String>): Result<Int, String> = Ok(f()?)

enum class Side { LEFT, RIGHT }
sealed interface Shape {
    class Dot : Shape
    class Line : Shape
}
fun side(f: () -> Side): Int = when f() {
    Side.LEFT -> 1
    Side.RIGHT -> 2
}
fun shape(f: () -> Shape): Int = when f() {
    is Shape.Dot -> 1
    is Shape.Line -> 2
}
fun name(): Any? = Liar.name()
```

```java
// file: Test.java
import p.Kind;

public class Test {
    static class Returns implements Stop {
        public Void stop() { return null; }
    }
    public static void main(String[] args) {
        Kind.show(() -> CaseGarlic.name());        // prints: NullPointerException
        Kind.show(() -> CaseGarlic.length(null));  // prints: NullPointerException
        Kind.show(() -> CaseGarlic.call(new Returns()));   // prints: NullPointerException
        Kind.show(() -> CaseGarlic.number(() -> null));    // prints: NullPointerException
        Kind.show(() -> CaseGarlic.unwrap(() -> null));    // prints: NullPointerException
        Kind.show(() -> CaseGarlic.side(() -> null));      // prints: NullPointerException
        Kind.show(() -> CaseGarlic.shape(() -> null));     // prints: NullPointerException
    }
}
```

### exceptions-of-an-initializer

Section: [9.2.3](../09-error-handling.md#923-panics-of-the-language), and [7.6.2](../07-declarations.md#762-top-level-properties). The initialization is not repeated.

```kotlin
val port: Int = read()

fun read(): Int {
    println("read")
    panic("no port")
}
fun name(): String = "name"
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        for (int i = 0; i < 2; i++) {
            try {
                CaseGarlic.name();         // prints: read
            } catch (ExceptionInInitializerError e) {
                System.out.println("first: " + e.getCause().getMessage());     // prints: first: no port
            } catch (NoClassDefFoundError e) {
                System.out.println("later");       // prints: later
            }
        }
    }
}
```

### exceptions-of-wrong-values-from-java

Section: [9.2.3](../09-error-handling.md#923-panics-of-the-language). A raw type in Java can put a value of another type into a list.

```java
// file: p/Kind.java
package p;

import java.util.Set;
import java.util.function.Supplier;

public class Kind {
    static final Set<String> NAMES = Set.of("ArithmeticException", "IndexOutOfBoundsException",
            "NegativeArraySizeException", "IllegalArgumentException", "NullPointerException",
            "ClassCastException", "ArrayStoreException", "Throwable");
    // calls f, and prints the class of the table that the exception belongs to
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            Class<?> c = e.getClass();
            while (!NAMES.contains(c.getSimpleName())) c = c.getSuperclass();
            System.out.println(c.getSimpleName());
        }
    }
}
```

```java
// file: p/Raw.java
package p;

import java.util.List;

public class Raw {
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List<String> strings() { return (List) List.of(1); }
}
```

```kotlin
import p.Kind
import p.Raw

fun main() {
    val list = Raw.strings()!!
    Kind.show { list.get(0)!!.length }     // prints: ClassCastException
}
```

### exceptions-of-an-enum-class

Section: [9.2.3](../09-error-handling.md#923-panics-of-the-language), and [7.10](../07-declarations.md#710-enum-classes). An `Error` is not wrapped when it leaves an initializer.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import p.Panics

enum class Port(val number: Int) { HTTP(read()) }
fun read(): Int {
    println("read")
    panic("no port")
}
enum class Broken(val number: Int) { ONE(fail()) }
fun fail(): Int {
    panic(AssertionError("broken"))
}

fun main() {
    val first = Panics.caught { Port.HTTP }        // prints: read
    println(first is ExceptionInInitializerError)  // prints: true
    println(first?.cause is PanicException)        // prints: true
    println(Panics.caught { Port.HTTP } is NoClassDefFoundError)   // prints: true
    Panics.show { Broken.ONE }             // prints: AssertionError: broken
    println(Panics.caught { Broken.ONE } is NoClassDefFoundError)  // prints: true
}
```

### use-closes-after-the-block

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use). The value of the block is the value of the call.

```kotlin
class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun main() {
    val n = Res("a").use { r ->
        println("in ${r.name}")            // prints: in a
        5
    }                                      // prints: close a
    println(n)                             // prints: 5
    Res("b").use { println(it.name) }      // prints: b | close b
}
```

### use-of-null

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use). If the resource is `null`, the block is called, and nothing is closed.

```kotlin
class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun find(name: String?): Res? = if name != null { Res(name) } else { null }

fun main() {
    println(find("a").use { it?.name })    // prints: close a | a
    println(find(null).use { it?.name })   // prints: null
}
```

### use-of-null-makes-the-parameter-nullable

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use).

```kotlin
fun f(r: java.io.StringReader?) {
    r.use { it.read() }                    // error: it can be null
    r?.use { it.read() }                   // OK
}
```

### jumps-out-of-use

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use), rule 1. The resource is closed before the jump reaches its target, and after the value of `return` is computed.

```kotlin
class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun value(n: Int): Int {
    println("value $n")
    return n
}
fun f(n: Int): Int {
    Res("f").use {
        if n == 0 { return value(0) }
        println("not left")
    }
    return value(1)
}
fun g(): Int {
    Res("g").use { return value(2) }       // the end of the function cannot be reached
}

fun main() {
    println(f(0))                          // prints: value 0 | close f | 0
    println(f(1))                          // prints: not left | close f | value 1 | 1
    println(g())                           // prints: value 2 | close g | 2
    for i in 1 ..< 5 {
        Res("loop $i").use {
            if i == 1 { continue }
            if i == 3 { break }
            println("body $i")
        }
    }                                      // prints: close loop 1 | body 2 | close loop 2 | close loop 3
}
```

### propagation-out-of-use

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use), rules 1 and 2. A propagated error leaves the function, and an `Err` as the value of the block does not.

```kotlin
class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun open(name: String): Result<Res, String> = if name == "" { Err("no name") } else { Ok(Res(name)) }
fun parse(s: String): Result<Int, String> = if s.length == 1 { Ok(s[0] - '0') } else { Err("bad $s") }

fun f(name: String, s: String): Result<Int, String> {
    val n = open(name)?.use { parse(s)? }
    println("n = $n")
    return Ok(n)
}
fun g(s: String): Int = Res("g").use { parse(s) } else { -1 }

fun main() {
    println(f("a", "7") == Ok(7))          // prints: close a | n = 7 | true
    println(f("a", "77") == Err("bad 77")) // prints: close a | true
    println(f("", "7") == Err("no name"))  // prints: true
    println(g("77"))                       // prints: close g | -1
}
```

### use-with-an-unused-result

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use), rule 2.

```kotlin
fun save(r: java.io.StringReader): Result<Unit, String> = Ok(Unit)

fun f(r: java.io.StringReader): Result<Unit, String> {
    r.use { save(it) }                     // error: the call has a Result type
    r.use { save(it)? }                    // OK
    r.use { save(it) }?                    // OK
    return Ok(Unit)
}
```

### panics-in-use

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use). The panic of the block takes precedence over that of `close()`.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import p.Panics

class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun late(): Int {
    Res("a", fails = true).use { return 1 }
}
fun propagate(r: Result<Int, String>): Result<Int, String> {
    Res("a", fails = true).use { return Ok(r?) }
}

fun main() {
    Panics.show { Res("a").use { panic("block") } }        // prints: close a | PanicException: block
    Panics.show { Res("a", fails = true).use { panic("block") } }  // prints: close a | PanicException: block + PanicException: close failed
    Panics.show { Res("a", fails = true).use { 1 } }       // prints: close a | PanicException: close failed
    Panics.show { late() }                 // prints: close a | PanicException: close failed
    Panics.show { propagate(Err("e")) }    // prints: close a | PanicException: close failed
    Panics.show {
        while true { Res("a", fails = true).use { break } }
        0
    }                                      // prints: close a | PanicException: close failed
    for i in 1 ..< 3 {
        Panics.show {
            Res("b").use { Res("c", fails = i == 2).use { panic("inner") } }
        }                                  // prints: close c | close b | PanicException: inner | close c | close b | PanicException: inner + PanicException: close failed
    }
}
```

### use-closes-for-errors-of-the-jvm

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use). Every `Throwable` is a panic ([9.2.1](../09-error-handling.md#921-the-effect-of-a-panic)), not only an `Exception`.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import p.Panics

class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun endless(n: Int): Int = endless(n) + 1

fun main() {
    Panics.show { Res("a").use { panic(AssertionError("x")) } }    // prints: close a | AssertionError: x
    Panics.show { Res("a", fails = true).use { panic(AssertionError("x")) } }      // prints: close a | AssertionError: x + PanicException: close failed
    println(Panics.caught { Res("a").use { endless(1) } } is StackOverflowError)   // prints: close a | true
}
```

### return-from-the-block-of-use

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use). `return@use` gives the block its value.

```kotlin
class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun f(n: Int): Int {
    val x = Res("a").use {
        if n == 0 { return@use 10 }
        20
    }
    return x + 1
}

fun main() {
    println(f(0))                          // prints: close a | 11
    println(f(1))                          // prints: close a | 21
}
```

### exit-in-the-block-of-use

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use), rule 3. Nothing is closed when the program is ended.

```kotlin
class Res(val name: String, val fails: Boolean = false) : AutoCloseable {
    override fun close() {
        println("close $name")
        if fails { panic("close failed") }
    }
}

fun main() {
    Res("a").use {
        println("in")                      // prints: in
        System.exit(0)
    }
    println("end")
}
```

### the-same-panic-from-the-block-and-from-close

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use). An exception is not added to itself.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import p.Panics

fun main() {
    val e = PanicException("same")
    Panics.show { AutoCloseable { panic(e) }.use { panic(e) } }    // prints: PanicException: same
}
```

### use-with-a-lambda-as-the-resource

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use). `AutoCloseable` permits SAM conversion ([8.2.7](../08-java-interop.md#827-sam-conversion)).

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```kotlin
import p.Panics

fun main() {
    val lock = java.util.concurrent.locks.ReentrantLock()
    lock.lock()
    AutoCloseable { lock.unlock() }.use {
        println(lock.isLocked)             // prints: true
    }
    println(lock.isLocked)                 // prints: false
    lock.lock()
    Panics.show { AutoCloseable { lock.unlock() }.use { panic("in use") } }        // prints: PanicException: in use
    println(lock.isLocked)                 // prints: false
}
```

### use-errors

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use).

```kotlin
class Door {
    fun close() { }
}

fun f(d: Door, r: java.io.StringReader): Int {
    d.use { }                              // error: Door is not an AutoCloseable
    r.use { a, b -> }                      // error: the block has one parameter
    val x: Int
    r.use { x = 1 }                        // error: a val cannot be assigned in a lambda
    return 1
}
```

### use-that-does-not-always-return

Section: [9.3](../09-error-handling.md#93-cleaning-up-with-use), and [6.1.2](../06-statements.md#612-reachability).

```kotlin
fun f(r: java.io.StringReader, n: Int): Int {
    r.use { if n == 0 { return 1 } }
}                                          // error: the end can be reached
```

### catching-converts-an-exception

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rules 2 and 3. A subclass is converted too, and the exception itself is the error.

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files

fun size(name: String): Result<Int, IOException> = catching<IOException> {
    println("size [$name]")
    val n = Files.size(name)
    println("done")
    n
}

fun main() {
    println(size("ab") == Ok(2))           // prints: size [ab] | done | true
    val r = size("long")                   // prints: size [long]
    println(r is Err && r.error.message == "too long")     // prints: true
    val s = size("")                       // prints: size []
    println(s is Err && s.error is java.io.FileNotFoundException)  // prints: true
    val e = IOException("same")
    println(catching<IOException> { panic(e) } == Err(e))  // prints: true
}
```

### other-exceptions-are-not-converted

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 3.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.FileNotFoundException
import java.io.IOException
import p.Files
import p.Panics

fun main() {
    Panics.show { catching<FileNotFoundException> { Files.size("long") } }         // prints: IOException: too long
    Panics.show { catching<IOException> { panic("other") } }       // prints: PanicException: other
    Panics.show {
        val r = catching<IOException> {
            val s = catching<FileNotFoundException> { Files.size("long") }
            println("not reached")
            0
        }
        r is Err
    }                                      // prints: true
}
```

### catching-panics

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 4. Every class of exceptions is permitted.

```kotlin
fun endless(n: Int): Int = endless(n) + 1

fun main() {
    val zero = 0
    println(catching<ArithmeticException> { 1 / zero } is Err)     // prints: true
    println(catching<RuntimeException> { 1 / zero } is Err)        // prints: true
    println(catching<PanicException> { panic("a") } is Err)        // prints: true
    println(catching<Throwable> { panic("a") } is Err)     // prints: true
    println(catching<StackOverflowError> { endless(1) } is Err)    // prints: true
    val n = catching<NumberFormatException> { java.lang.Long.parseLong("x") } else { -1 }
    println(n)                             // prints: -1
}
```

### type-arguments-of-catching

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 1. Exactly the error type is written.

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files

fun <X : Throwable> f(name: String): Result<Int, IOException> {
    val a = catching { Files.size(name) }  // error: the error type is needed
    val b: Result<Int, IOException> = catching { Files.size(name) }        // error: even if it is expected
    val c = catching<IOException, Int> { Files.size(name) }        // error: the success type is not written
    val h: Any = catching<Nothing> { Files.size(name) }    // error: Nothing cannot be a reified argument
    val d = catching<String> { Files.size(name) }  // error: String is not a Throwable
    val e = catching<IOException?> { Files.size(name) }    // error: nor is a nullable type
    val g = catching<X> { Files.size(name) }       // error: X is not reified
    return catching<IOException> { Files.size(name) }      // OK
}
```

### the-success-type-of-catching

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 1. It is inferred from the block and the expected type.

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files

inline fun <reified E : Throwable> sizeOr(name: String, other: Int): Int =
    catching<E> { Files.size(name) } else { other }
fun three(): Int = 3

fun main() {
    val a: Result<Any?, Exception> = catching<IOException> { Files.size("ab") }
    println(a == Ok(2))                    // prints: true
    val c: Result<Unit, IOException> = catching<IOException> { println("unit") }   // prints: unit
    val d = catching<IOException> {
        if c is Err { return }
        val n: Int? = null
        n
    }
    val e: Result<Int?, IOException> = d
    println(e == Ok(null))                 // prints: true
    val f = { 1 }
    println(catching<RuntimeException>(f) == Ok(1))        // prints: true
    println(catching<RuntimeException>(fun(): Int { return 2 }) == Ok(2))  // prints: true
    println(catching<RuntimeException>(::three) == Ok(3))  // prints: true
    val g: Result<Int, IOException> = catching<IOException> { java.io.StringReader("a").read() }    // an Int32 is widened
    println(g == Ok(97))                   // prints: true
    val h: Result<Unit, IOException> = catching<IOException> { Files.size("ab") }   // the Int is discarded
    println(h == Ok(Unit))                 // prints: true
    println(sizeOr<IOException>("ab", 0))  // prints: 2
    println(sizeOr<IOException>("long", 0))        // prints: 0
}
```

### type-arguments-of-other-functions

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 1, and [5.6](../05-expressions.md#56-type-argument-inference). A function of the program with the name `catching` is an ordinary function.

```kotlin
inline fun <reified E : Throwable, T> attempt(block: () -> T): Result<T, E> = catching<E> { block() }

fun f() {
    val a = attempt<RuntimeException> { 1 }        // error: two type arguments are needed
    val b = attempt<RuntimeException, Int> { 1 }   // OK
    fun <A, B> catching(a: A, b: B): A = a
    val c = catching<Int>(1, 2)            // error: the local function needs two
    val d = catching<Int, Int>(1, 2)       // OK
}
```

### jumps-out-of-catching

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 5. They leave the enclosing function or loop, and `catching` gives no value.

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files

fun parse(s: String): Result<Int, String> = if s.length == 1 { Ok(s[0] - '0') } else { Err("bad $s") }

fun f(name: String, s: String): Result<Int, String> {
    val r = catching<IOException> {
        if name == "x" { return Ok(-1) }
        Files.size(name) + parse(s)?
    }
    println("after")
    return Ok(r else { 0 })
}

fun main() {
    println(f("x", "1") == Ok(-1))         // prints: true
    println(f("ab", "1") == Ok(3))         // prints: after | true
    println(f("ab", "11") == Err("bad 11"))        // prints: true
    println(f("long", "1") == Ok(0))       // prints: after | true
    for i in 1 ..< 5 {
        val r = catching<Throwable> {
            if i == 2 { continue }
            if i == 4 { break }
            i
        }
        println(r == Ok(i))
    }                                      // prints: true | true
    println(catching<IOException> { parse("11") } == Ok(Err("bad 11")))    // prints: true
}
```

### return-from-the-block-of-catching

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rules 2 and 5. `return@catching` gives the block its value.

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files

fun f(n: Int): Int {
    val r = catching<IOException> {
        if n == 0 { return@catching 10 }
        Files.size("ab")
    }
    println("after")
    return r else { -1 }
}

fun main() {
    println(f(0))                          // prints: after | 10
    println(f(1))                          // prints: after | 2
}
```

### errors-of-catching-are-not-converted-further

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 5, and [9.1.2](../09-error-handling.md#912-postfix-), rule 5.

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files

fun f(name: String): Result<Int, String> {
    val a = catching<IOException> { Files.size(name) }?    // error: an IOException is not a String
    val b = catching<IOException> { Files.size(name) } else { return Err("no size") }      // OK
    return Ok(b)
}
fun g(name: String): Result<Int, Exception> = Ok(catching<IOException> { Files.size(name) }? + 1)  // OK
```

### the-result-of-catching-is-used

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), and [6.3.2](../06-statements.md#632-unused-results).

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files

fun f(name: String) {
    catching<IOException> { Files.size(name) }     // error: the error would be ignored
    catching<IOException> { Files.size(name) } else { }    // OK
}
```

### panics-after-the-call-of-catching

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 6.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files
import p.Panics

fun main() {
    val r = catching<IOException> {
        val later = { Files.size("long") }
        later
    }
    println(r is Ok)                       // prints: true
    val f = r else { return }
    Panics.show { f() }                    // prints: IOException: too long
}
```

### catching-and-use

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 3, and [9.3](../09-error-handling.md#93-cleaning-up-with-use). The resource is closed before the result is made, and an exception of `close()` is converted too.

```kotlin
import java.io.IOException

class Res(val fails: Boolean) : AutoCloseable {
    override fun close() {
        println("close")
        if fails { panic(IOException("close failed")) }
    }
}
fun show(r: Result<Int, IOException>) {
    when r {
        is Ok -> println(r.value)
        is Err -> println("${r.error.message}, ${r.error.suppressed!!.size} more")
    }
}

fun main() {
    show(catching<IOException> { Res(false).use { 1 } })   // prints: close | 1
    show(catching<IOException> { Res(false).use { panic(IOException("block")) } }) // prints: close | block, 0 more
    show(catching<IOException> { Res(true).use { 1 } })    // prints: close | close failed, 0 more
    show(catching<IOException> { Res(true).use { panic(IOException("block")) } })  // prints: close | block, 1 more
}
```

### exceptions-of-an-initializer-in-catching

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), rule 3, and [9.2.3](../09-error-handling.md#923-panics-of-the-language). The initialization replaces the exception, so it is no longer an `IOException`.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```kotlin
import java.io.IOException
import p.Files
import p.Panics

enum class Size(val n: Int) { LONG(Files.size("long")) }

fun main() {
    Panics.show { catching<IOException> { Size.LONG.n } }  // prints: ExceptionInInitializerError: null
}
```

### a-reference-to-catching

Section: [9.4.1](../09-error-handling.md#941-the-function-catching), and [7.5.6](../07-declarations.md#756-inline-functions), rule 5.

```kotlin
import java.io.IOException

val f: (() -> Int) -> Result<Int, IOException> = ::catching        // error: E is reified
```

### checked-exceptions-are-not-errors

Section: [9.4.2](../09-error-handling.md#942-checked-exceptions). Uses that are not handled cause warnings, but the program is accepted. The exception is a panic.

```java
// file: p/Panics.java
package p;

import java.util.function.Supplier;

public class Panics {
    // calls f, and prints its value or the exception, with the suppressed ones
    public static void show(Supplier<Object> f) {
        try {
            System.out.println(f.get());
        } catch (Throwable e) {
            StringBuilder s = new StringBuilder(text(e));
            for (Throwable x : e.getSuppressed()) s.append(" + ").append(text(x));
            System.out.println(s);
        }
    }
    static String text(Throwable e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    public static Throwable caught(Supplier<Object> f) {
        try {
            f.get();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
```

```java
// file: p/Files.java
package p;

import java.io.FileNotFoundException;
import java.io.IOException;

public class Files {
    // fails with a FileNotFoundException for "", and with an IOException for a long name
    public static long size(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.length() > 3) throw new IOException("too long");
        return name.length();
    }
}
```

```java
// file: p/Source.java
package p;

import java.io.IOException;

public class Source {
    public Source() throws IOException {
        throw new IOException("no source");
    }
}
```

```kotlin
import java.util.concurrent.Callable
import p.Files
import p.Panics
import p.Source

class Broken : Source()                    // the constructor of Source declares an IOException
fun size(name: String): Int = Files.size(name)
val sizes = listOf("a", "ab").map(Files::size)

fun main() {
    println(sizes.size)                    // prints: 2
    Panics.show { size("long") }           // prints: IOException: too long
    Panics.show { Broken() }               // prints: IOException: no source
    val task = Callable<Int> { Files.size("ab") }
    println(task.call())                   // prints: 2
}
```

## Rules covered

| Rule | Cases |
| --- | --- |
| 9.1.1: `Result<T, E>`, `Ok`, a projection, and a type parameter | `operands-with-other-result-types`, `else-clause-with-other-result-types` |
| 9.1.1: `Err` | `propagation-of-an-err`, `else-clause-with-other-result-types`, `else-clause-statement-on-an-err` |
| 9.1.1: intersection types | not checked: they only arise after unchecked casts |
| 9.1.2 rule 1: the operand | `operands-that-are-not-results`, `operands-with-other-result-types`, `operands-with-smart-casts` |
| 9.1.2 rule 2: value and propagation | `propagate-an-error`, `propagation-skips-the-rest-of-an-expression` |
| 9.1.2 rule 3: the type | `propagate-an-error`, `propagation-as-a-statement`, `propagation-of-an-err` |
| 9.1.2 rule 4: the function that is left | `propagation-from-other-functions`, `propagation-without-a-function-to-leave` |
| 9.1.2 rule 4: lambdas | `propagation-from-an-inline-lambda`, `propagation-in-other-lambdas` |
| 9.1.2 rule 5: the return type | `return-type-of-the-function-that-is-left` |
| 9.1.2 rule 5: the error type | `subtypes-of-the-error-type`, `other-error-types` |
| 9.1.2 rule 6: type arguments and widening | `type-arguments-from-the-result-of-propagation`, `type-arguments-that-propagation-does-not-determine` |
| 9.1.2 rule 7, 9.1.4 rule 8: `null` in spite of the type | `operands-that-are-null-in-spite-of-their-type` |
| 9.1.2, 9.1.4: an operand with the error type `Nothing` SHOULD give a warning | not checked: a warning |
| 9.1.3: `?.` and assignment | `member-access-on-a-result`, `member-access-on-a-result-is-a-propagation` |
| 9.1.4 rule 1: the operand | `else-clause-operands`, `else-clause-with-other-result-types`, `operands-with-smart-casts` |
| 9.1.4 rule 2: value and evaluation | `else-clause`, `else-clause-evaluates-its-operand-once`, `jumps-in-an-else-clause` |
| 9.1.4 rule 3: `it` | `else-clause`, `it-in-an-else-clause`, `it-cannot-be-assigned` |
| 9.1.4 rule 4: the block is part of the function | `jumps-in-an-else-clause`, `jumps-in-an-else-clause-in-a-lambda`, `assignment-in-an-else-clause` |
| 9.1.4 rule 5: the type | `type-of-an-else-clause`, `type-of-an-else-clause-does-not-fit` |
| 9.1.4 rule 6: type arguments | `type-arguments-in-an-else-clause`, `type-arguments-that-an-else-clause-does-not-determine`, `operand-of-an-else-clause-has-no-expected-type` |
| 9.1.4 rule 7: as a statement | `else-clause-as-a-statement`, `else-clause-statement-errors`, `else-clause-statement-on-an-err` |
| 5.10.4 rules 1 and 6: smart casts | `smart-cast-after-propagation`, `smart-cast-in-an-else-clause`, `no-smart-cast-after-an-else-clause-that-ends` |
| 5.13 rules 1, 4, 5, and 6: the function that `return` leaves | `return-in-other-functions`, `return-where-no-function-is-left` |
| 5.1.2: the value of the block of an `else` clause | `else-clause`, `type-of-an-else-clause-does-not-fit` |
| 5.11: an `if` at the end of the block of an `else` clause in a lambda | `operand-of-an-else-clause-has-no-expected-type` |
| 5.14.1: `it` | `it-in-an-else-clause` |
| 5.14.2: `?` in a lambda | `propagation-from-an-inline-lambda`, `propagation-in-other-lambdas` |
| 6.3.1: `e?` and `else` clauses as statements | `propagation-as-a-statement`, `else-clause-as-a-statement` |
| 7.7.3: a `return` in a secondary constructor | `return-before-a-property-is-assigned` |
| 9.2.1: exceptions of Java methods are panics | `java-exceptions-are-panics` |
| 9.2.1: `StackOverflowError` is a panic | `use-closes-for-errors-of-the-jvm` |
| 9.2.1: `OutOfMemoryError` is a panic | not checked: when it happens depends on the JVM |
| 9.2.1 rule 1: what is not executed | `a-panic-leaves-every-caller`, `a-panic-skips-the-rest-of-an-expression` |
| 9.2.1 rule 2: effects remain | `a-panic-skips-the-rest-of-an-expression` |
| 9.2.1 rule 3: `use` and initializers | `panics-in-use`, `exceptions-of-an-enum-class` |
| 9.2.1 rule 3: Java code can catch it | `java-catches-a-checked-exception-from-garlic`, `an-exception-for-java` |
| 9.2.1 rule 4: the end of a thread | `a-panic-leaves-every-caller`, `a-panic-in-another-thread` |
| 9.2.1 rule 4: the file that contains `main` | not checked: a case has no comment for a panic before the main function |
| 9.2.1 rule 4: the output to `System.err` and the exit status | not checked: the comments of a case cannot express them |
| 9.2.1 rule 5: no `throws` clause | `garlic-methods-have-no-throws-clause`, `java-catches-a-checked-exception-from-garlic` |
| 9.2.2: the class `PanicException` | `panic-with-a-message`, `panic-with-an-exception`, `panic-arguments` |
| 9.2.2 rule 1: `panic(message)` | `panic-with-a-message` |
| 9.2.2 rule 2: `panic(exception)` | `panic-with-an-exception`, `an-exception-for-java` |
| 9.2.2 rule 3: overload resolution, and the type `Nothing` | `panic-arguments`, `panic-with-an-exception`, `panic-with-a-message` |
| 9.2.3: arithmetic, conversions, and division by zero | `exceptions-of-arithmetic` |
| 9.2.3: the limits of `BigInt` operations other than shifts | not checked: it needs numbers of about 2^31 bits, and with a small heap the JVM runs out of memory first |
| 9.2.3: indexes and array sizes | `exceptions-of-indexes-and-sizes` |
| 9.2.3: `null` for `!!` and casts, and other failed casts | `exceptions-of-null-and-casts` |
| 9.2.3: a value of another type | `exceptions-of-null-and-casts`, `exceptions-of-wrong-values-from-java` |
| 9.2.3: storing an element in an array | `exceptions-of-null-and-casts` |
| 9.2.3: `null` in spite of the type, and `Nothing` | `exceptions-of-null-from-java` |
| 9.2.3, 5.12.2: a `when` without a matching entry, for `null` | `exceptions-of-null-from-java` |
| 9.2.3, 5.12.2: a `when` without a matching entry, for other values | not checked: needs a class that is changed after the program is compiled |
| 9.2.3: initialization | `exceptions-of-an-initializer`, `exceptions-of-an-enum-class` |
| 9.2.3: the message SHOULD describe the reason | not checked: the text is unspecified |
| 9.2.3: exceptions of Java methods are not changed | `java-exceptions-are-panics` |
| 9.3: the block completes normally, or by `return@use` | `use-closes-after-the-block`, `return-from-the-block-of-use` |
| 9.3: the resource is `null` | `use-of-null`, `use-of-null-makes-the-parameter-nullable` |
| 9.3: the declaration of `use` | `use-errors`, `use-with-a-lambda-as-the-resource` |
| 9.3: the block is left by a jump or an error | `jumps-out-of-use`, `propagation-out-of-use` |
| 9.3: the block or `close()` panics | `panics-in-use`, `the-same-panic-from-the-block-and-from-close`, `java-exceptions-are-panics`, `use-closes-for-errors-of-the-jvm` |
| 9.3 rule 1: `use` is `inline` | `jumps-out-of-use`, `propagation-out-of-use`, `use-that-does-not-always-return` |
| 9.3 rule 2: an `Err` as the value | `propagation-out-of-use`, `use-with-an-unused-result` |
| 9.3 rule 3: `System.exit` in the block | `exit-in-the-block-of-use` |
| 9.3 rule 3: a block that never ends, and daemon threads | not checked: the case would not end, or would depend on timing |
| 9.4.1 rule 1: the type arguments | `type-arguments-of-catching`, `type-arguments-of-other-functions` |
| 9.4.1 rule 1: inferring the success type | `the-success-type-of-catching`, `catching-converts-an-exception` |
| 9.4.1 rule 1: arguments that are not lambda literals | `the-success-type-of-catching` |
| 9.4.1 rule 2: the block completes normally, or by `return@catching` | `catching-converts-an-exception`, `return-from-the-block-of-catching` |
| 9.4.1 rule 3: exceptions that are converted | `catching-converts-an-exception`, `catching-and-use` |
| 9.4.1 rule 3: exceptions that are not converted | `other-exceptions-are-not-converted`, `exceptions-of-an-initializer-in-catching` |
| 9.4.1 rule 4: panics | `catching-panics` |
| 9.4.1 rule 4: a reified type parameter, and `Nothing` | `the-success-type-of-catching`, `type-arguments-of-catching` |
| 9.4.1 rule 5: jumps, and an `Err` as the value | `jumps-out-of-catching`, `errors-of-catching-are-not-converted-further` |
| 9.4.1 rule 6: function values | `panics-after-the-call-of-catching` |
| 7.5.6 rule 5: a reference to `catching` | `a-reference-to-catching` |
| 6.3.2: the result of `catching` is unused | `the-result-of-catching-is-used` |
| 9.4.2: a use that is not handled is permitted | `checked-exceptions-are-not-errors` |
| 9.4.2: an implementation MUST warn, with rules 1 to 6 on where | not checked: a warning |
| 9.4.2: the text of the warning, `@Suppress`, and a setting | not checked: they depend on the implementation |
