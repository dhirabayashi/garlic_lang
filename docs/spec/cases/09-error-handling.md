# Cases: Error handling

These cases check chapter [9](../09-error-handling.md). The format is described in [README.md](README.md).

The cases use `listOf`, `List.forEach`, `List.map`, and `run`, which are `inline` functions of the standard library except for `listOf`.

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
