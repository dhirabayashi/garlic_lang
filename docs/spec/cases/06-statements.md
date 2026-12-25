# Cases for chapter 6: Statements and control flow

These cases check the rules of [chapter 6](../06-statements.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format.

No case depends on the rules that chapters 8 and 9 are to specify, such as postfix `?`, the `else` clause, and the members of Java types.

## 6.1 Execution

### end-of-a-body-that-can-be-reached

Section: [6.1.2](../06-statements.md#612-reachability). The loop may have no elements, so the end of the body can be reached.

```kotlin
fun find(xs: Array<Int>, x: Int): Int {
    for (i, a) in xs.withIndex() {
        if a == x { return i }
    }
}                                      // error: the end can be reached
```

### loop-with-the-condition-true

Section: [6.1.2](../06-statements.md#612-reachability), rule 3. A literal `true` in parentheses counts as well.

```kotlin
fun isPrime(n: Int): Boolean {
    if n < 2 { return false }
    var d = 2
    while d * d <= n {
        if n % d == 0 { return false }
        d++
    }
    return true
}

fun nextPrime(n: Int): Int {
    var k = n
    while true {
        k++
        if isPrime(k) { return k }
    }
}

fun third(): Int {
    var i = 0
    do {
        i++
        if i == 3 { return i }
    } while (true)
}

fun main() {
    println(nextPrime(7))              // prints: 11
    println(third())                   // prints: 3
}
```

### loop-with-the-condition-true-and-a-break

Section: [6.1.2](../06-statements.md#612-reachability), rule 3.

```kotlin
fun done(): Boolean = true

fun f(): Int {
    while true {
        if done() { break }
    }
}                                      // error: the end can be reached by the break
```

### conditions-are-not-evaluated

Section: [6.1.2](../06-statements.md#612-reachability). No condition is treated as `true` unless it is the literal `true`.

```kotlin
const val ON = true

fun f(): Int {
    while 1 < 2 { }
}                                      // error: the end can be reached

fun g(): Int {
    while ON { }
}                                      // error: the end can be reached

fun h(): Int {
    if true { return 1 }
}                                      // error: the if has no else branch
```

### branches-that-all-end

Section: [6.1.2](../06-statements.md#612-reachability), rule 2.

```kotlin
enum class Dir { UP, DOWN }

fun sign(n: Int): Int {
    if n > 0 { return 1 } else if n < 0 { return -1 } else { return 0 }
}

fun code(d: Dir): Int {
    when d {
        Dir.UP -> return 1
        Dir.DOWN -> return 2
    }
}

fun main() {
    println(sign(-5))                  // prints: -1
    println(code(Dir.DOWN))            // prints: 2
}
```

### elvis-does-not-end-the-path

Section: [6.1.2](../06-statements.md#612-reachability), rule 6.

```kotlin
fun f(s: String?): Int {
    s ?: return 0
}                                      // error: the end can be reached
```

### safe-call-assignment-does-not-end-the-path

Section: [6.1.2](../06-statements.md#612-reachability), rule 6. The right side is not evaluated if `n` is `null`.

```kotlin
class Node(var v: Int)

fun f(n: Node?): Int {
    n?.v = panic("never")
}                                      // error: the end can be reached
```

### do-while-whose-body-always-returns

Section: [6.1.2](../06-statements.md#612-reachability), rule 4. The condition cannot be reached, so neither can the point after the loop. An implementation should warn about the condition.

```kotlin
fun size(xs: List<Int>): Int {
    do {
        return xs.size
    } while xs.size > 0
}

fun main() {
    println(size(listOf(1, 2)))        // prints: 2
}
```

### unreachable-statement

Section: [6.1.2](../06-statements.md#612-reachability). An implementation should warn.

```kotlin
fun f(): Int {
    return 1
    println("never")
}

fun main() {
    println(f())                       // prints: 1
}
```

### end-of-an-anonymous-function-and-a-getter

Section: [6.1.2](../06-statements.md#612-reachability).

```kotlin
class C {
    val n: Int
        get() {
            if 1 > 0 { return 1 }
        }                              // error: the end can be reached
}

fun f() {
    val g = fun(x: Int): Int {
        if x > 0 { return x }
    }                                  // error: the end can be reached
}
```

## 6.2 Local declarations

### local-variable-without-an-initializer

Section: [6.2.1](../06-statements.md#621-local-variables), rules 2 and 3.

```kotlin
fun f() {
    val x                              // error: no type and no initializer
    if val n: Int; n > 0 { }           // error: no initializer
}
```

### local-variable-assigned-later

Section: [6.2.1](../06-statements.md#621-local-variables), rule 2.

```kotlin
fun main() {
    val x: Int
    x = 5
    var y: String
    y = "a"
    y = "b"
    println("$x $y")                   // prints: 5 b
}
```

### same-name-in-one-scope

Section: [6.2.2](../06-statements.md#622-scope).

```kotlin
data class P(val a: Int, val b: Int)

fun g(a: Int, a: Int) { }                      // error: two parameters named a

fun f() {
    val x = 1
    val x = 2                                  // error: x is already declared in this block
    val h: (Int, Int) -> Int = { a, a -> a }   // error: two parameters named a
    val (p, p) = P(1, 2)                       // error: two entries named p
}
```

### underscore-declares-nothing

Section: [6.2.2](../06-statements.md#622-scope). `_` can occur several times. `` `_` `` declares a variable.

```kotlin
data class P3(val a: Int, val b: Int, val c: Int)

fun main() {
    val (_, _, c) = P3(1, 2, 3)
    val f: (Int, Int) -> Int = { _, _ -> 0 }
    val `_` = 5
    println(c)                         // prints: 3
    println(f(1, 2))                   // prints: 0
    println(`_`)                       // prints: 5
}
```

### hiding

Section: [6.2.2](../06-statements.md#622-scope). An implementation should warn about both declarations.

```kotlin
fun inc(x: Int): Int {
    val x = x + 1                      // the x on the right is the parameter
    return x
}

fun main() {
    val y = 1
    if y > 0 {
        val y = 2
        println(y)                     // prints: 2
    }
    println(y)                         // prints: 1
    println(inc(1))                    // prints: 2
}
```

### variable-in-its-own-initializer

Section: [6.2.2](../06-statements.md#622-scope).

```kotlin
fun f() {
    val z = z + 1                      // error: there is no other z
}
```

### variables-of-if-initializers

Section: [6.2.2](../06-statements.md#622-scope). `n` can be used in the following `else if`, with its initializer.

```kotlin
fun find(): Int = 3

fun main() {
    if val n = find(); n > 5 {
        println("big")
    } else if val m = n * 2; m > 5 {
        println("$n $m")               // prints: 3 6
    }
}
```

### end-of-the-scopes-of-if-when-and-for

Section: [6.2.2](../06-statements.md#622-scope).

```kotlin
fun f(xs: List<Int>) {
    if val n = xs.size; n > 0 { }
    println(n)                         // error: n is not in scope
    when val v = xs.size {
        else -> { }
    }
    println(v)                         // error: v is not in scope
    for x in xs { }
    println(x)                         // error: x is not in scope
}
```

### local-functions

Section: [6.2.2](../06-statements.md#622-scope). A local function can be used in its own body.

```kotlin
fun main() {
    fun fact(n: Int): Int = if n <= 1 { 1 } else { n * fact(n - 1) }
    println(fact(5))                   // prints: 120
}
```

### local-function-before-its-declaration

Section: [6.2.2](../06-statements.md#622-scope).

```kotlin
fun f() {
    g()                                // error: g is declared later
    fun g() { }
}
```

### val-assigned-on-every-path

Section: [6.2.3](../06-statements.md#623-definite-assignment).

```kotlin
fun describe(n: Int): String {
    val s: String
    if n > 0 {
        s = "positive"
    } else if n < 0 {
        s = "negative"
    } else {
        return "zero"
    }
    return s
}

fun pick(b: Boolean): Int {
    val x: Int
    when b {
        true -> x = 1
        false -> x = 2
    }
    return x
}

fun main() {
    println(describe(-3))              // prints: negative
    println(describe(0))               // prints: zero
    println(pick(false))               // prints: 2
}
```

### val-not-assigned-on-every-path

Section: [6.2.3](../06-statements.md#623-definite-assignment).

```kotlin
fun f(n: Int) {
    val s: String
    if n > 0 { s = "positive" }
    println(s)                         // error: s may not have been assigned
}

fun g(n: Int) {
    val s: String
    s = "a"
    s = "b"                            // error: s has already been assigned
}
```

### val-in-a-loop

Section: [6.2.3](../06-statements.md#623-definite-assignment), rule 2.

```kotlin
fun next(): Boolean = false

fun f() {
    val t: Int
    while next() { t = 1 }             // error: t may already have been assigned
    println(t)                         // error: t may not have been assigned
}
```

### val-in-a-loop-that-is-left

Section: [6.2.3](../06-statements.md#623-definite-assignment), rule 2. The loop is always left after the assignment.

```kotlin
fun main() {
    val t: Int
    while true {
        t = 5
        break
    }
    println(t)                         // prints: 5
}
```

### variables-in-lambdas

Section: [6.2.3](../06-statements.md#623-definite-assignment), rules 3 and 4.

```kotlin
inline fun once(f: () -> Unit) { f() }

fun f() {
    var x: Int
    val g = { x = 1 }                  // OK
    g()
    println(x)                         // error: the assignment in the lambda does not count
    val y: Int
    val h = { println(y) }             // error: y has not been assigned
    val z: Int
    once { z = 1 }                     // error: z is a val declared outside the lambda
}
```

### var-assigned-in-a-lambda

Section: [6.2.3](../06-statements.md#623-definite-assignment), rule 3.

```kotlin
fun main() {
    var x: Int
    x = 0
    val g = { x = 1 }
    g()
    println(x)                         // prints: 1
}
```

### do-while-condition-uses-the-body

Section: [6.2.2](../06-statements.md#622-scope), and [6.5.2](../06-statements.md#652-while-and-do-while).

```kotlin
fun main() {
    var i = 0
    do {
        val sq = i * i
        i++
    } while sq < 10
    println(i)                         // prints: 5
}
```

### continue-that-skips-a-declaration

Section: [6.5.2](../06-statements.md#652-while-and-do-while), and [6.2.3](../06-statements.md#623-definite-assignment).

```kotlin
fun f(c: Boolean) {
    do {
        if c { continue }
        val line = "x"
    } while line != ""                 // error: line may not have been assigned
}
```

### components-from-left-to-right

Section: [6.2.4](../06-statements.md#624-destructuring), rules 1, 2, and 4. `e` is evaluated once, and `component2` is not needed for `_`.

```kotlin
class Three(val a: Int, val c: Int) {
    operator fun component1(): Int {
        println("c1")                  // prints: c1
        return a
    }
    operator fun component3(): Int {
        println("c3")                  // prints: c3
        return c
    }
}

fun make(): Three {
    println("make")                    // prints: make
    return Three(1, 3)
}

fun main() {
    val (x, _, z) = make()
    println(x + z)                     // prints: 4
}
```

### fewer-entries-than-components

Section: [6.2.4](../06-statements.md#624-destructuring), rule 4.

```kotlin
data class P3(val a: Int, val b: Int, val c: Int)

fun main() {
    val (a, b) = P3(1, 2, 3)
    var (x, y) = P3(4, 5, 6)
    x = 10
    println(a + b)                     // prints: 3
    println(x + y)                     // prints: 15
}
```

### types-of-entries

Section: [6.2.4](../06-statements.md#624-destructuring), rule 3.

```kotlin
data class P(val a: Int, val b: String?)

fun f() {
    val (n: Any, s: String?) = P(1, null)      // OK
    val (m, t: String) = P(1, "x")             // error: a String? is not assignable to String
}
```

### component-that-is-not-an-operator

Section: [6.2.4](../06-statements.md#624-destructuring), rule 1.

```kotlin
class Q(val a: Int, val b: Int) {
    operator fun component1(): Int = a
    fun component2(): Int = b
}

fun f() {
    val (x, y) = Q(1, 2)               // error: component2 is not declared with operator
}
```

### destructuring-in-for-and-lambdas

Section: [6.2.4](../06-statements.md#624-destructuring). A type after the parentheses is the type of the whole parameter.

```kotlin
data class P(val a: Int, val b: Int)

fun main() {
    for (a, b) in listOf(P(1, 2), P(3, 4)) {
        println(a + b)                 // prints: 3 | 7
    }
    for (k, v) in mapOf("x" to 1) {
        println("$k=$v")               // prints: x=1
    }
    val f: (P) -> Int = { (a, b): P -> a * b }
    println(f(P(3, 4)))                // prints: 12
}
```

### no-destructuring-assignment

Section: [6.2.4](../06-statements.md#624-destructuring).

```kotlin
data class P(val a: Int, val b: Int)

fun f() {
    var a = 0
    var b = 0
    (a, b) = P(1, 2)                   // error: a syntax error
}
```

## 6.3 Expression statements

### permitted-expression-statements

Section: [6.3.1](../06-statements.md#631-permitted-expressions).

```kotlin
class C {
    fun f(): Int = 1
}

infix fun Int.add(o: Int): Int = this + o

fun g(): Int = 2
fun none(): C? = null

fun main() {
    val c = C()
    g()
    val h = { 1 }
    h()
    c.f()
    none()?.f()
    C()
    1 add 2
    var i = 0
    i++
    ++i
    (g())
    Unit
    val m = MutableMap<String, Int>()
    m["a"]++
    println(i)                         // prints: 2
    println(m["a"])                    // prints: 1
    val u = none()
    u ?: return
    println("not reached")
}
```

### expressions-that-are-not-permitted

Section: [6.3.1](../06-statements.md#631-permitted-expressions).

```kotlin
class C(val p: Int)

fun ok(): Boolean = true

fun f(x: Int, c: C, xs: Array<Int>, s: String?) {
    x + 1                              // error
    "done"                             // error
    c.p                                // error: a property access has no effect
    xs[0]                              // error
    x == 1                             // error
    x > 0 && ok()                      // error: write if x > 0 { ok() }
    { println("a") }                   // error: a lambda that is not called
    x.toInt32()                        // error: a function of chapter 4
    x shl 1                            // error: a function of chapter 4
    s ?: "none"                        // error: "none" is not permitted
}
```

### branches-of-statements

Section: [6.3.1](../06-statements.md#631-permitted-expressions), rule 3.

```kotlin
fun f(n: Int) {
    if n > 0 { 1 } else { println("a") }       // error: 1 has no effect
    when n {
        0 -> println("zero")
        1 -> n + 1                             // error: n + 1 has no effect
        else -> Unit
    }
}
```

### discarded-results

Section: [6.3.2](../06-statements.md#632-unused-results).

```kotlin
fun save(): Result<Unit, String> = Ok(Unit)
fun find(): Result<Int, String>? = null

fun f(c: Boolean) {
    save()                             // error: the Result is discarded
    find()                             // error: also for a nullable Result
    save() ?: return                   // error: the left operand is a Result
    if c { save() }                    // error: the last expression of the branch
}
```

### discarded-values-of-other-types

Section: [6.3.2](../06-statements.md#632-unused-results).

```kotlin
fun main() {
    val xs = mutableListOf(1)
    xs.add(2)                          // the Boolean result is discarded
    println(xs)                        // prints: [1, 2]
}
```

### last-expression-of-a-unit-lambda

Section: [6.3.1](../06-statements.md#631-permitted-expressions), and [6.3.2](../06-statements.md#632-unused-results). The last expression of a lambda for which the return type `Unit` is expected is an expression statement.

```kotlin
inline fun each(xs: List<Int>, f: (Int) -> Unit) {
    for x in xs { f(x) }
}

fun save(x: Int): Result<Unit, String> = Ok(Unit)

fun f(xs: List<Int>) {
    val g: () -> Unit = { 1 }          // error: 1 has no effect
    each(xs) { save(it) }              // error: the lambda discards a Result
}
```

## 6.4 Assignment

### targets-that-cannot-be-assigned

Section: [6.4.1](../06-statements.md#641-targets).

```kotlin
class C(val p: Int) {
    var q: Int = 0
        private set
}

fun f(x: Int, c: C, xs: List<Int>, s: String) {
    x = 1                              // error: a parameter
    for y in xs { y = 2 }              // error: a for variable
    when val v = x {
        else -> v = 3                  // error: the variable of a when subject
    }
    c.p = 4                            // error: a val
    c.q = 5                            // error: the setter is private
    s[0] = 'a'                         // error: strings are immutable
    val k = 1
    k = 2                              // error: k is already assigned
}
```

### targets-in-parentheses-and-smart-casts

Section: [6.4.1](../06-statements.md#641-targets). The type of a target is its declared type.

```kotlin
fun main() {
    var s: String? = "a"
    println(s.length)                  // prints: 1
    s = null
    println(s)                         // prints: null
    var x = 1
    (x) = 2
    (x)++
    println(x)                         // prints: 3
}
```

### order-of-an-assignment

Section: [6.4.2](../06-statements.md#642-simple-assignment).

```kotlin
fun arr(xs: Array<Int>): Array<Int> {
    println("array")                   // prints: array
    return xs
}

fun idx(i: Int): Int {
    println("index")                   // prints: index
    return i
}

fun value(): Int {
    println("value")                   // prints: value
    return 7
}

fun main() {
    val xs = Array<Int>(2)
    arr(xs)[idx(1)] = value()
    println(xs[1])                     // prints: 7
}
```

### index-is-checked-after-the-value

Section: [6.4.2](../06-statements.md#642-simple-assignment), step 3.

```kotlin
fun next(): Int {
    println("next")                    // prints: next
    return 1
}

fun main() {
    val xs = Array<Int>(2)
    xs[5] = next()                     // panics
}
```

### set-operator

Section: [6.4.1](../06-statements.md#641-targets), rule 3, and [6.4.4](../06-statements.md#644-compound-assignment).

```kotlin
class Grid {
    val cells = Array<Int>(4)
    operator fun get(r: Int, c: Int): Int = cells[r * 2 + c]
    operator fun set(r: Int, c: Int, v: Int) { cells[r * 2 + c] = v }
}

fun main() {
    val g = Grid()
    g[1, 0] = 5
    g[1, 0] += 2
    println(g[1, 0])                   // prints: 7
}
```

### expected-type-from-set

Section: [6.4.1](../06-statements.md#641-targets), rule 3. The right side has the expected type of the parameter of `set`.

```kotlin
class Small {
    operator fun set(i: Int, v: Int32) { }
}

fun f(b: Small) {
    b[0] = 1                           // OK: the literal is an Int32
    b[0] = 5000000000                  // error: out of the range of Int32
}
```

### map-assignment

Section: [6.4.1](../06-statements.md#641-targets), rule 3, and [6.4.4](../06-statements.md#644-compound-assignment). A missing key is added. For `+=`, it counts as the zero value.

```kotlin
fun main() {
    val m = MutableMap<String, Int>()
    m["a"] = 1
    m["a"] += 2
    m["b"] += 5
    println(m["a"])                    // prints: 3
    println(m["b"])                    // prints: 5
}
```

### map-assignment-without-a-zero-value

Section: [6.4.1](../06-statements.md#641-targets), rule 3. Plain assignment does not need a zero value.

```kotlin
fun f() {
    val m = MutableMap<String, List<Int>>()
    m["a"] = listOf(1)
}
```

### compound-assignment-to-a-map-without-a-zero-value

Section: [6.4.4](../06-statements.md#644-compound-assignment), step 2. A type parameter has no zero value, even if it has a bound ([3.9](../03-types.md#39-zero-values)).

```kotlin
interface Addable<T> {
    operator fun plus(o: T): T
}

fun <T : Addable<T>> add(m: MutableMap<String, T>, k: String, v: T) {
    m[k] = v                           // OK
    m[k] += v                          // error: T has no zero value
}
```

### assignment-through-a-safe-call

Section: [6.4.3](../06-statements.md#643-assignment-through-). If the receiver is `null`, the right side is not evaluated.

```kotlin
class Node(var v: Int)

fun node(b: Boolean): Node? = if b { Node(0) } else { null }

fun value(): Int {
    println("value")                   // prints: value
    return 1
}

fun main() {
    val a = node(false)
    a?.v = value()
    val b = node(true)
    b?.v = value()
    println(b?.v)                      // prints: 1
}
```

### safe-calls-in-targets

Section: [6.4.3](../06-statements.md#643-assignment-through-), and [6.4.4](../06-statements.md#644-compound-assignment).

```kotlin
class In(var x: Int)
class Out(val inner: In)

fun f(o: Out?, xs: Array<Int>) {
    o?.inner?.x = 1                    // OK
    o?.inner.x = 1                     // error: o?.inner is nullable
    o?.inner?.x += 1                   // error: compound assignment through a safe call
    o?.inner?.x++                      // error
    xs[o?.inner?.x ?: 0] += 1          // OK: the safe call is not the target
}
```

### compound-assignment-evaluates-the-target-once

Section: [6.4.4](../06-statements.md#644-compound-assignment), step 1.

```kotlin
fun idx(): Int {
    println("idx")                     // prints: idx
    return 0
}

fun main() {
    val xs = Array<Int>(1)
    xs[idx()] += 5
    println(xs[0])                     // prints: 5
}
```

### compound-assignment-reads-before-the-right-side

Section: [6.4.4](../06-statements.md#644-compound-assignment), steps 2 and 3. `x` is read before `f()` assigns 10 to it.

```kotlin
fun main() {
    var x = 1
    val f = { x = 10; 5 }
    x += f()
    println(x)                         // prints: 6
}
```

### compound-assignment-is-plus-and-assignment

Section: [6.4.4](../06-statements.md#644-compound-assignment).

```kotlin
class Vec(val n: Int) {
    operator fun plus(o: Vec): Vec = Vec(n + o.n)
}

fun main() {
    var v = Vec(1)
    val w = v
    v += Vec(2)
    println(v.n)                       // prints: 3
    println(w.n)                       // prints: 1
    var text = "a"
    text += 'b'
    text += 1
    println(text)                      // prints: ab1
}
```

### compound-assignment-to-a-val

Section: [6.4.4](../06-statements.md#644-compound-assignment). The target must be assignable, even if a `plus` exists.

```kotlin
class Vec(val n: Int) {
    operator fun plus(o: Vec): Vec = Vec(n + o.n)
}

fun f() {
    val v = Vec(1)
    v += Vec(2)                        // error: v is a val
}
```

## 6.5 Loops

### for-over-an-array

Section: [6.5.1](../06-statements.md#651-for), rule 1. Each element is read at the beginning of its iteration.

```kotlin
fun main() {
    val xs = Array<Int>(3) { it }
    for x in xs {
        if x == 0 { xs[2] = 9 }
        println(x)                     // prints: 0 | 1 | 9
    }
}
```

### for-over-a-string

Section: [6.5.1](../06-statements.md#651-for), rule 2.

```kotlin
fun main() {
    for c in "ab" {
        val d: Char = c
        println(d)                     // prints: a | b
    }
}
```

### for-with-an-iterator

Section: [6.5.1](../06-statements.md#651-for), rule 3.

```kotlin
class CountdownIterator(var n: Int) {
    operator fun hasNext(): Boolean = n > 0
    operator fun next(): Int {
        val v = n
        n--
        return v
    }
}

class Countdown(val from: Int) {
    operator fun iterator(): CountdownIterator = CountdownIterator(from)
}

fun main() {
    for i in Countdown(3) {
        println(i)                     // prints: 3 | 2 | 1
    }
}
```

### for-without-a-valid-iterator

Section: [6.5.1](../06-statements.md#651-for), rule 3.

```kotlin
class It {
    fun hasNext(): Boolean = false
    operator fun next(): Int = 0
}

class Bag {
    operator fun iterator(): It = It()
}

fun f(xs: List<Int>?) {
    for x in Bag() { }                 // error: hasNext is not declared with operator
    for x in xs { }                    // error: xs may be null
    for i in 10 { }                    // error: an Int has no iterator()
}
```

### for-variables

Section: [6.5.1](../06-statements.md#651-for). The variable is a new `val` in each iteration.

```kotlin
fun main() {
    val fs = Array<() -> Int>(3) { { 0 } }
    for i in 0 ..< 3 {
        fs[i] = { i }
    }
    val f1 = fs[1]
    println(f1())                      // prints: 1
    for x: Any in listOf(1, 2) {
        println(x)                     // prints: 1 | 2
    }
    for _ in 0 ..< 2 {
        println("hi")                  // prints: hi | hi
    }
}
```

### invalid-for-variables

Section: [6.5.1](../06-statements.md#651-for).

```kotlin
fun f() {
    for x: String in listOf(1) { }     // error: an Int is not a String
    for i in 0 ..< 3 { i += 1 }        // error: i is a val
}
```

### range-bounds-are-evaluated-once

Section: [6.5.1](../06-statements.md#651-for).

```kotlin
fun n(): Int {
    println("n")                       // prints: n
    return 2
}

fun main() {
    for i in 0 ..< n() {
        println(i)                     // prints: 0 | 1
    }
}
```

### range-that-ends-at-the-largest-value

Section: [6.5.1](../06-statements.md#651-for).

```kotlin
fun main() {
    for i in Int.MAX_VALUE - 1 .. Int.MAX_VALUE {
        println(i)                     // prints: 9223372036854775806 | 9223372036854775807
    }
}
```

### while-and-do-while

Section: [6.5.2](../06-statements.md#652-while-and-do-while). The body of a `do`-`while` is executed before the condition.

```kotlin
fun main() {
    var i = 0
    while i < 0 {
        println("never")
    }
    do {
        println("once")                // prints: once
    } while i < 0
}
```

### conditions-of-loops-must-be-boolean

Section: [6.5.2](../06-statements.md#652-while-and-do-while).

```kotlin
fun f(n: Int) {
    while n { }                        // error: not a Boolean
    do { } while n                     // error: not a Boolean
}
```

### labeled-break-and-continue

Section: [6.5.3](../06-statements.md#653-break-and-continue).

```kotlin
fun main() {
    outer@ for i in 0 ..< 3 {
        for j in 0 ..< 3 {
            if j == 1 { continue@outer }
            if i == 2 { break@outer }
            println("$i $j")           // prints: 0 0 | 1 0
        }
    }
}
```

### continue-in-while-and-do-while

Section: [6.5.3](../06-statements.md#653-break-and-continue). `continue` continues with the condition.

```kotlin
fun main() {
    var i = 0
    while i < 4 {
        i++
        if i % 2 == 0 { continue }
        println(i)                     // prints: 1 | 3
    }
    var k = 0
    do {
        k++
        if k < 3 { continue }
        println(k)                     // prints: 3
    } while k < 3
}
```

### jumps-in-a-when

Section: [6.5.3](../06-statements.md#653-break-and-continue).

```kotlin
fun main() {
    for i in 0 ..< 5 {
        when i {
            1 -> continue
            3 -> break
            else -> println(i)         // prints: 0 | 2
        }
    }
}
```

### jumps-without-a-loop

Section: [6.5.3](../06-statements.md#653-break-and-continue), rules 2 and 3.

```kotlin
fun f() {
    break                              // error: no loop
}

inline fun each(xs: List<Int>, f: (Int) -> Unit) {
    for x in xs { f(x) }
}

fun g(xs: List<Int>) {
    each(xs) lit@{
        if it == 0 { break@lit }       // error: lit is not a loop
    }
    for x in xs {
        continue@outer                 // error: no loop has the label outer
    }
}
```

### jump-in-the-header-of-a-loop

Section: [6.5.3](../06-statements.md#653-break-and-continue), rule 3. The `break` after `in` ends the `while` loop.

```kotlin
fun sum(a: List<Int>?): Int {
    var n = 0
    while true {
        for x in a ?: break {
            n += x
        }
        return n
    }
    return -1
}

fun main() {
    println(sum(listOf(1, 2)))         // prints: 3
    println(sum(null))                 // prints: -1
}
```

### jump-in-the-header-without-an-outer-loop

Section: [6.5.3](../06-statements.md#653-break-and-continue), rule 3.

```kotlin
fun f(a: List<Int>?) {
    for x in a ?: break { }            // error: the break cannot refer to this loop
}
```
