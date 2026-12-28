# Cases for chapter 2: Syntax

These cases check the grammar of [chapter 2](../02-syntax.md). Each case is also checked against the later chapters, so that a case that is accepted is a valid program and not only syntactically correct. See [README.md](README.md) for the format.

## 2.2 Source files

### file-structure

Section: [2.2](../02-syntax.md#22-source-files).

```kotlin
@file:Suppress("unused")

package garlic.example

import java.nio.file.Files
import java.util.*
import java.util.ArrayList as JArrayList

fun main() {
    val xs = JArrayList<String>()
    xs.add("a")
    println(xs)                        // prints: [a]
}
```

### import-after-declaration

Section: [2.2](../02-syntax.md#22-source-files).

```kotlin
fun main() { }
import java.util.*                     // error: imports come before declarations
```

### statement-at-top-level

Section: [2.2](../02-syntax.md#22-source-files), rule 3.

```kotlin
println("hello")                       // error
```

## 2.3 Annotations and modifiers

### annotation-on-own-line

Section: [2.3](../02-syntax.md#23-annotations-and-modifiers), rule 2.

```kotlin
@Suppress("unused")
private fun helper(): Int = 1

@Suppress("unused") private inline fun <T> id(x: T): T = x
```

### modifier-on-own-line

Section: [2.3](../02-syntax.md#23-annotations-and-modifiers), rule 3.

```kotlin
private
fun helper(): Int = 1                  // error: a semicolon is inserted after "private"
```

## 2.4 Declarations

### function-forms

Section: [2.4.1](../02-syntax.md#241-functions).

```kotlin
fun add(a: Int, b: Int): Int = a + b
fun twice(x: Int) =
    x * 2                              // OK: no semicolon after "="
infix fun Int.divides(n: Int): Boolean = n % this == 0
fun sum(vararg xs: Int): Int {
    var s = 0
    for x in xs { s += x }
    return s
}
fun <T : Comparable<T>> List<T>.isSorted(): Boolean {
    for i in 1 ..< size {
        if this[i - 1] > this[i] { return false }
    }
    return true
}

fun main() {
    println(add(1, 2))                 // prints: 3
    println(twice(4))                  // prints: 8
    println(3 divides 9)               // prints: true
    println(sum(1, 2, 3))              // prints: 6
    println(listOf(1, 2, 2).isSorted())  // prints: true
}
```

### parameter-without-type

Section: [2.4.1](../02-syntax.md#241-functions).

```kotlin
fun f(x) = x                           // error: a parameter needs a type
```

### where-clause

Section: [2.4.2](../02-syntax.md#242-type-parameters-and-constraints).

```kotlin
fun <T> maxOf3(a: T, b: T, c: T): T where T : Comparable<T> {
    var m = a
    if b > m { m = b }
    if c > m { m = c }
    return m
}

fun <T> bad(a: T): T
    where T : Comparable<T> = a        // error: "where" must be on the line of the header
```

### properties

Section: [2.4.3](../02-syntax.md#243-properties-and-local-variables).

```kotlin
const val MOD = 998_244_353
val Int.isEven: Boolean
    get() = this % 2 == 0
var count = 0
    private set
val isEmpty: Boolean get() = count == 0

fun main() {
    val (q, r) = Pair(17 / 5, 17 % 5)  // a destructuring declaration in a block
    println("$q $r ${4.isEven} $MOD $isEmpty")   // prints: 3 2 true 998244353 true
}
```

### accessor-on-same-line-as-initializer

Section: [2.4.3](../02-syntax.md#243-properties-and-local-variables), rule 4.

```kotlin
var count = 0 private set              // error: read as the infix call "0 private set"
```

### destructuring-at-top-level

Section: [2.4.3](../02-syntax.md#243-properties-and-local-variables), rule 2.

```kotlin
val (a, b) = Pair(1, 2)                // error: destructuring is permitted only in blocks, for, and lambdas
```

### classes

Section: [2.4.4](../02-syntax.md#244-classes-and-interfaces).

```kotlin
data class Point(val x: Int, val y: Int)

sealed class ConfigError {
    data class NotFound(val path: String) : ConfigError()
    data class Invalid(val line: Int) : ConfigError()
}

open class Base(val n: Int)
class Derived(n: Int) : Base(n) {
    constructor() : this(0)
}

class Id private constructor(val value: Int)

fun main() {
    println(Point(1, 2))                       // prints: Point(x=1, y=2)
    println(ConfigError.NotFound("a.conf"))    // prints: NotFound(path=a.conf)
    println(Derived().n)                       // prints: 0
}
```

### vararg-and-other-modifiers

Section: [2.4.4](../02-syntax.md#244-classes-and-interfaces), rule 4.

```kotlin
class A(vararg private val xs: Int) {
    fun size(): Int = xs.size
}
class B(private vararg val xs: Int) {
    fun size(): Int = xs.size
}

fun main() {
    println(A(1, 2).size())            // prints: 2
    println(B(1, 2, 3).size())         // prints: 3
}
```

### repeated-vararg

Section: [2.4.4](../02-syntax.md#244-classes-and-interfaces), rule 4.

```kotlin
class A(vararg vararg x: Int)          // error
fun f(vararg vararg x: Int) { }        // error
```

### supertype-on-next-line

Section: [2.4.4](../02-syntax.md#244-classes-and-interfaces), rule 2.

```kotlin
open class Base
class Derived
    : Base()                           // error: ":" must be on the line of the header
```

### enum-classes

Section: [2.4.4](../02-syntax.md#244-classes-and-interfaces), rule 1.

```kotlin
enum class Dir(val dx: Int, val dy: Int) {
    UP(0, -1), DOWN(0, 1),
    LEFT(-1, 0), RIGHT(1, 0)
    fun opposite(): Dir = when this {
        UP -> DOWN
        DOWN -> UP
        LEFT -> RIGHT
        RIGHT -> LEFT
    }
}

enum class Color {
    RED,
    GREEN
}

fun main() {
    println(Dir.UP.opposite())         // prints: DOWN
    println(Color.GREEN.ordinal)       // prints: 1
}
```

### enum-entries-without-commas

Section: [2.4.4](../02-syntax.md#244-classes-and-interfaces), rule 1.

```kotlin
enum class Color {
    RED
    GREEN                              // error: entries must be separated by commas
}
```

### tests

Section: [2.4.5](../02-syntax.md#245-test-declarations).

```kotlin
fun double(x: Int): Int = x * 2

test "double doubles" {
    assert(double(2) == 4)
}

val name = "x"
test "template $name" { }              // error: the name of a test cannot contain templates
```

### test-in-block

Section: [2.4.5](../02-syntax.md#245-test-declarations).

```kotlin
fun main() {
    test "inner" { }                   // error: a test is permitted only at the top level
}
```

## 2.5 Types

### type-forms

Section: [2.5](../02-syntax.md#25-types).

```kotlin
val a: Map<String, List<Int>> = mapOf()
val b: java.util.List<String?>? = null
val c: (Int, Int) -> Int = { x, y -> x + y }
val d: StringBuilder.() -> Unit = { append("x") }
val e: (() -> Unit)? = null
val f: () -> Unit? = { null }          // a function that returns Unit?
val g: (Int) -> (Int) -> Int = { x -> { y -> x + y } }
val h: List<*> = listOf(1)

fun main() {
    println(c(1, 2))                   // prints: 3
    println(g(1)(2))                   // prints: 3
}
```

### function-type-needs-return-type

Section: [2.5](../02-syntax.md#25-types), and [3.6](../03-types.md#36-function-types).

```kotlin
val f: (Int) = { it }                  // error: "(Int)" is a parenthesized type, not a function type
```

### double-question-mark

Section: [2.5](../02-syntax.md#25-types).

```kotlin
val a: String?? = null                 // error: not in the grammar
```

## 2.6 Statements and expressions

### scope-with-run

Section: [2.6.1](../02-syntax.md#261-blocks-and-statements), rule 2.

```kotlin
fun main() {
    run {
        val x = 1
        println(x)                     // prints: 1
    }
}
```

### no-block-statement

Section: [2.6.1](../02-syntax.md#261-blocks-and-statements), rule 2.

```kotlin
fun main() {
    {
        val y = 2                      // error: a lambda whose value is not used
    }
}
```

### assignment-is-a-statement

Section: [2.6.2](../02-syntax.md#262-assignments).

```kotlin
fun next(): Int = 1

fun main() {
    var x = 0
    var y = 0
    var h = 17
    h &*= 31
    x = 1
    x = y = 2                          // error: an assignment has no value
    if x = next() { }                  // error
}
```

### loops

Section: [2.6.3](../02-syntax.md#263-loops).

```kotlin
fun main() {
    val xs = listOf(5, 6)
    for i in 0 ..< 2 { println(i) }            // prints: 0 | 1
    for (i, a) in xs.withIndex() { println("$i $a") }   // prints: 0 5 | 1 6
    var n = 3
    while n > 0 { n-- }
    do {
        n++
    } while n < 2
    println(n)                                  // prints: 2
}
```

### loop-errors

Section: [2.6.3](../02-syntax.md#263-loops), rules 2, 4, and 5.

```kotlin
fun main() {
    val xs = listOf(1)
    for (x in xs) { }                  // error: no parentheses around "x in xs"
    for x in xs println(x)             // error: the body must be a block
    var i = 0
    do {
        i++
    }
    while i < 3                        // error: "while" must follow "}" on the same line
}
```

### precedence

Section: [2.6.4](../02-syntax.md#264-expressions-and-precedence). `6 and 1 == 0` is `(6 and 1) == 0`, and `1 shl 1 + 1` is `1 shl (1 + 1)`.

```kotlin
fun main() {
    val a = 1
    val b = 2
    val c = 3
    println(a + b * c)                 // prints: 7
    val x: Int? = null
    println(x ?: b + 1)                // prints: 3
    println(2 in 0 ..< c)              // prints: true
    println(6 and 1 == 0)              // prints: true
    println(1 shl 1 + 1)               // prints: 4
    println(-2.toDouble())             // prints: -2.0
}
```

### prefix-minus-and-a-member-call

Section: [2.6.4](../02-syntax.md#264-expressions-and-precedence).

```kotlin
fun main() {
    val a = 1
    println(-a.toString())             // error: "-" applies to the String
}
```

### comparison-not-associative

Section: [2.6.4](../02-syntax.md#264-expressions-and-precedence), rule 1.

```kotlin
fun main() {
    val a = 1
    println(0 < a < 2)                 // error
}
```

### double-negation

Section: [2.6.4](../02-syntax.md#264-expressions-and-precedence), rule 5.

```kotlin
fun main() {
    val a = true
    println(! !a)                      // prints: true
    println(!(!a))                     // prints: true
}
```

### double-negation-without-a-space

Section: [2.6.4](../02-syntax.md#264-expressions-and-precedence), rule 5.

```kotlin
fun main() {
    val a = true
    println(!!a)                       // error: "!!" is a postfix operator
}
```

### type-check-as-an-operand

Section: [2.6.4](../02-syntax.md#264-expressions-and-precedence), rule 6.

```kotlin
fun main() {
    val x: Any = 1
    println(((x is Int) to 2).first)   // prints: true
    println(x is Int == true)          // prints: true
}
```

### type-check-before-a-tighter-operator

Section: [2.6.4](../02-syntax.md#264-expressions-and-precedence), rule 6.

```kotlin
fun main() {
    val x: Any = 1
    println(x is Int to 2)             // error: parentheses are needed around "x is Int"
}
```

### else-clause

Section: [2.6.5](../02-syntax.md#265-the-else-clause).

```kotlin
fun parse(s: String): Result<Int, String> = if s == "1" { Ok(1) } else { Err(s) }

fun main() {
    val n = parse("x") else { 0 }
    println(n)                         // prints: 0
}
```

### two-else-clauses

Section: [2.6.5](../02-syntax.md#265-the-else-clause).

```kotlin
fun parse(s: String): Result<Int, String> = if s == "1" { Ok(1) } else { Err(s) }

fun main() {
    val m = parse("x") else { 0 } else { 1 }     // error: at most one else clause
}
```

### postfix-on-next-line

Section: [2.6.6](../02-syntax.md#266-postfix-expressions), rule 1.

```kotlin
fun f(x: Int): Int = x

fun main() {
    val a = f
        (1)                            // error: "(1)" is a separate statement, and "f" is not a value
    val b = (f
        (1))                           // OK: inside parentheses
}
```

### trailing-lambdas

Section: [2.6.6](../02-syntax.md#266-postfix-expressions), rule 3.

```kotlin
fun twice(f: () -> Unit) { f(); f() }
fun pair(a: () -> Unit, b: () -> Unit) { a(); b() }

fun main() {
    twice { println("x") }             // prints: x | x
    twice() { println("y") }           // prints: y | y
    pair({ println("a") }) { println("b") }    // prints: a | b
}
```

### two-trailing-lambdas

Section: [2.6.6](../02-syntax.md#266-postfix-expressions), rule 3.

```kotlin
fun pair(a: () -> Unit, b: () -> Unit) { a(); b() }

fun main() {
    pair { println("a") } { println("b") }     // error: two trailing lambdas
}
```

### type-arguments-only-after-names

Section: [2.6.6](../02-syntax.md#266-postfix-expressions), rule 4.

```kotlin
fun <T> make(): List<T> = listOf()

fun main() {
    val a = make<Int>()                // OK
    val b = (make)<Int>()              // error
}
```

### named-and-spread-arguments

Section: [2.6.6](../02-syntax.md#266-postfix-expressions), rule 5.

```kotlin
fun show(vararg xs: Int, sep: String = ","): String = xs.joinToString(sep)

fun main() {
    val a = arrayOf(1, 2)
    println(show(*a, 3, sep = "-"))    // prints: 1-2-3
}
```

### suffix-after-if

Section: [2.6.7](../02-syntax.md#267-primary-expressions).

```kotlin
fun main() {
    val c = true
    println((if c { "ab" } else { "c" }).length)     // prints: 2
}
```

### suffix-after-an-unparenthesized-if

Section: [2.6.7](../02-syntax.md#267-primary-expressions).

```kotlin
fun main() {
    val c = true
    val n = if c { "ab" } else { "c" }.length         // error: parentheses are needed
}
```

### if-forms

Section: [2.6.8](../02-syntax.md#268-if-expressions).

```kotlin
fun find(id: Int): String? = if id == 1 { "garlic" } else { null }

fun main() {
    val x = 2
    if x > 0 { println("positive") }                 // prints: positive
    if val v = find(1); v != null {
        println(v.length)                            // prints: 6
    } else if x == 0 {
        println("zero")
    } else {
        println("missing")
    }
    if val v = find(2)
    v != null {                                      // OK: the ";" is inserted
        println(v)
    }
    val sign = if x >= 0 { 1 } else { -1 }
    println(sign)                                    // prints: 1
    if (x > 0) { println("ok") }                     // prints: ok
}
```

### if-errors

Section: [2.6.8](../02-syntax.md#268-if-expressions), rules 1, 2, and 5.

```kotlin
fun main() {
    val x = 1
    if (x > 0) println("a")            // error: the body must be a block
    if x > 0 { } else println("b")     // error: "else" needs a block or an if
    if println("c"); x > 0 { }         // error: the initializer must be a declaration
}
```

### when-forms

Section: [2.6.9](../02-syntax.md#269-when-expressions).

```kotlin
fun describe(x: Int): String = when x {
    0 -> "zero"
    1, 2 -> "small"
    in 3 ..< 10 -> "medium"
    else -> {
        val s = "large"
        s
    }
}

fun main() {
    println(describe(0))               // prints: zero
    println(describe(5))               // prints: medium
    val x = -3
    val sign = when {
        x < 0 -> -1
        else -> 1
    }
    println(sign)                      // prints: -1
    when x {
        0 -> println("zero")
        else -> { }
    }
}
```

### when-guards

Section: [2.6.9](../02-syntax.md#269-when-expressions), rule 4.

```kotlin
fun parse(s: String): Result<Int, String> = if s == "1" { Ok(1) } else { Err(s) }

fun main() {
    val text = when val r = parse("1") {
        is Ok if r.value > 0 -> "positive"
        is Ok -> "other"
        is Err -> "failed: ${r.error}"
    }
    println(text)                      // prints: positive
}
```

### guard-without-a-subject

Section: [2.6.9](../02-syntax.md#269-when-expressions), rule 4.

```kotlin
fun main() {
    val n = 1
    when {
        n > 0 if n < 5 -> println("a") // error: no guard in a when without a subject
        else -> { }
    }
}
```

### when-errors

Section: [2.6.9](../02-syntax.md#269-when-expressions), rules 4 to 6.

```kotlin
fun main() {
    val x = 1
    val a = when x {
        else -> 0
        1 -> 1                         // error: "else" must be the last entry
    }
    val b = when x {
        1, 2 if x > 0 -> 1             // error: a guard needs a single condition
        else -> 0
    }
    val c = when x {
        1
        -> 1                           // error: a semicolon is inserted after "1"
        else -> 0
    }
}
```

### jumps

Section: [2.6.10](../02-syntax.md#2610-jump-expressions).

```kotlin
fun first(x: Int?): Int {
    val v = x ?: return -1
    return v + 1
}

fun main() {
    println(first(null))               // prints: -1
    println(first(1))                  // prints: 2
    outer@ for i in 0 ..< 3 {
        for j in 0 ..< 3 {
            if j == 1 { continue@outer }
            println("$i $j")           // prints: 0 0 | 1 0 | 2 0
        }
    }
}
```

### lambdas

Section: [2.6.11](../02-syntax.md#2611-lambdas-and-anonymous-functions).

```kotlin
fun main() {
    val add = { a: Int, b: Int -> a + b }
    val answer = { -> 42 }
    val m = mapOf("a" to 1)
    val texts = m.entries.map { (k, v) -> "$k=$v" }
    val seconds = listOf(Pair(1, 2)).map { (_, v) -> v }
    val double = fun(x: Int): Int { return x * 2 }
    println("${add(1, 2)} ${answer()} $texts $seconds ${double(3)}")   // prints: 3 42 [a=1] [2] 6
}
```

### lambda-arrow-on-next-line

Section: [2.6.11](../02-syntax.md#2611-lambdas-and-anonymous-functions), rule 2.

```kotlin
fun main() {
    val f: (Int) -> Int = { x
        -> x + 1 }                     // error: a semicolon is inserted after "x"
}
```

## 2.7 Disambiguation

### trailing-lambda-in-condition

Section: [2.7.1](../02-syntax.md#271-condition-mode).

```kotlin
fun main() {
    val xs = listOf(1, -1)
    if (xs.any { it > 0 }) { println("a") }          // prints: a
    if xs.any({ it > 0 }) { println("b") }           // prints: b
    for x in (xs.filter { it > 0 }) { println(x) }   // prints: 1
    when (xs.count { it > 0 }) {
        1 -> println("one")                          // prints: one
        else -> { }
    }
}
```

### unparenthesized-trailing-lambda-in-condition

Section: [2.7.1](../02-syntax.md#271-condition-mode).

```kotlin
fun main() {
    val xs = listOf(1, -1)
    if xs.any { it > 0 } { println("c") }            // error: "{ it > 0 }" is parsed as the body
}
```

### anonymous-function-in-condition

Section: [2.7.1](../02-syntax.md#271-condition-mode). The block of an anonymous function at the top nesting level of a condition is not the body of the `if`.

```kotlin
fun main() {
    if fun(): Boolean { return true }() {
        println("called")                            // prints: called
    }
}
```

### type-arguments-in-expressions

Section: [2.7.2](../02-syntax.md#272-type-arguments-in-expressions).

```kotlin
fun g(a: Boolean, b: Boolean): Boolean = a && b

fun main() {
    val a = 1
    val b = 2
    val c = 3
    val d = 4
    println(g((a < b), (c > d)))       // prints: false
    println(listOf<Int>(1))            // prints: [1]
    println(a < b)                     // prints: true
}
```

### comparisons-parsed-as-type-arguments

Section: [2.7.2](../02-syntax.md#272-type-arguments-in-expressions).

```kotlin
fun g(a: Boolean, b: Boolean): Boolean = a && b

fun f() {
    val a = 1
    val b = 2
    val c = 3
    val d = 4
    println(g(a < b, c > (d)))         // error: parsed as g(a<b, c>(d)), a call of a with type arguments
}
```

### closing-angle-and-equals

Section: [2.7.3](../02-syntax.md#273-closing--and-).

```kotlin
val xs: List<Int>= listOf()            // OK: ">=" is read as ">" and "="
val ys: List<List<Int>> = listOf()     // OK: ">>" is two tokens
```

### else-after-if

Section: [2.7.4](../02-syntax.md#274-else-after-an-if-block).

```kotlin
fun parse(s: String): Result<Int, String> = if s == "1" { Ok(1) } else { Err(s) }

fun main() {
    val c = true
    val a = (if c { parse("1") } else { parse("2") }) else { 0 }    // OK
    val b = if c { parse("1") } else { parse("2") } else { 0 }      // error
}
```

### accessor-after-semicolon

Section: [2.7.5](../02-syntax.md#275-property-accessors-after-a-semicolon). Local variables have no accessors.

```kotlin
var total = 0
    private set

fun get(): Int = 1

fun main() {
    val x = 1
    get()                              // OK: a call of the function get
    println(x + total)                 // prints: 1
}
```

### soft-keywords-as-names

Section: [2.7.6](../02-syntax.md#276-soft-keywords-as-modifiers).

```kotlin
data class P(val x: Int)

fun load(): List<Int> = listOf(1)

fun main() {
    val data = load()                  // "data" is a name
    data.forEach { println(it) }       // prints: 1
    val open = 2
    println(open + P(1).x)             // prints: 3
}
```

### soft-keywords-in-infix-calls

Section: [2.7.6](../02-syntax.md#276-soft-keywords-as-modifiers).

```kotlin
class Log(val name: String) {
    infix fun get(key: Int) { println("$name get $key") }
    infix fun open(key: Int) { println("$name open $key") }
    infix fun data(key: Int) { println("$name data $key") }
    infix fun constructor(key: Int) { println("$name constructor $key") }
}

fun main() {
    val data = Log("d")
    val open = Log("o")
    data get 1                         // prints: d get 1
    data open 2                        // prints: d open 2
    open data 3                        // prints: o data 3
    data constructor 4                 // prints: d constructor 4
    data class P(val x: Int)           // "data" is a modifier
    @Suppress("unused") open class Q   // "open" is a modifier
    println(P(5).x)                    // prints: 5
}
```

### annotation-before-an-expression

Section: [2.7.6](../02-syntax.md#276-soft-keywords-as-modifiers).

```kotlin
class Log {
    infix fun get(key: Int) { println(key) }
}

fun main() {
    val data = Log()
    @Suppress("unused") data get 1     // error: an annotation begins a declaration
}
```

### soft-keywords-as-parameters

Section: [2.7.6](../02-syntax.md#276-soft-keywords-as-modifiers).

```kotlin
fun f(data: Int, vararg: Int): Int = data + vararg
class C(private val data: Int, open: Int)
```

### nullable-type-in-cast

Section: [2.7.7](../02-syntax.md#277-nullable-types-and-postfix-).

```kotlin
fun f(x: Any): Result<Int, String> {
    val r = x as Result<Int, String>?                // a nullable type: warning, unchecked cast
    val n = (x as Result<Int, String>)?              // postfix "?" on the cast
    return Ok(n)
}
```

### nullable-receiver-types

Section: [2.7.8](../02-syntax.md#278--after-a-nullable-receiver-type).

```kotlin
fun String?.orEmpty(): String = this ?: ""
val Int?.isPresent: Boolean get() = this != null
val f: String?.() -> Int = { this?.length ?: 0 }

fun main() {
    val s: String? = null
    println(s.orEmpty().length)        // prints: 0
    val n: Int? = 1
    println(n.isPresent)               // prints: true
    println(s.f())                     // prints: 0
    println(f(s))                      // prints: 0
}
```

### function-type-before-an-arrow

Section: [2.7.9](../02-syntax.md#279---after-a-parenthesized-type).

```kotlin
fun main() {
    val apply = { f: (Int) -> Int -> f(1) }          // the parameter has the type (Int) -> Int
    val orNull = { f: ((Int) -> Int)? -> f == null }
    println(apply { it + 1 })          // prints: 2
    println(orNull(null))              // prints: true
}
```

### parenthesized-type-before-an-arrow

Section: [2.7.9](../02-syntax.md#279---after-a-parenthesized-type).

```kotlin
fun f(x: Any): Int = when x {
    is (Int) -> 1                      // error: "(Int) ->" begins a function type
    else -> 0
}

fun main() {
    val b = 1
    val g = { x: (Int) -> b }          // error: "(Int) -> b" is a function type
    val h = { f: ((Int) -> Int) -> f } // error: "((Int) -> Int) -> f" is a function type
}
```
