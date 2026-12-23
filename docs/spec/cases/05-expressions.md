# Cases for chapter 5: Expressions

These cases check the rules of [chapter 5](../05-expressions.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format.

The cases cover 5.1 to 5.4. The cases for the remaining sections are yet to be written. No case depends on the rules that chapters 8 and 9 are to specify, such as postfix `?` and the types of Java members.

## 5.1 Evaluation

### operands-left-to-right

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation), rule 1. The precedence of `*` does not change the order of evaluation.

```kotlin
fun f(n: Int): Int {
    println(n)                         // prints: 1 | 2 | 3
    return n
}

fun main() {
    val a = f(1) + f(2) * f(3)
    println(a)                         // prints: 7
}
```

### in-evaluates-the-left-operand-first

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation), rule 1.

```kotlin
class Everything {
    operator fun contains(x: Int): Boolean = true
}

fun f(n: Int): Int {
    println(n)                         // prints: 1
    return n
}

fun all(): Everything {
    println("all")                     // prints: all
    return Everything()
}

fun main() {
    println(f(1) in all())             // prints: true
}
```

### receiver-then-arguments

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation), rule 2.

```kotlin
class K(val n: Int) {
    fun add(m: Int): Int = n + m
}

fun k(n: Int): K {
    println("k")                       // prints: k
    return K(n)
}

fun f(n: Int): Int {
    println(n)                         // prints: 2
    return n
}

fun main() {
    println(k(1).add(f(2)))            // prints: 3
}
```

### named-arguments-in-written-order

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation), rule 2.

```kotlin
fun f(n: Int): Int {
    println(n)                         // prints: 2 | 1
    return n
}

fun pair(a: Int, b: Int): Int = a * 10 + b

fun main() {
    println(pair(b = f(2), a = f(1)))  // prints: 12
}
```

### default-values-after-arguments

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation), rule 2.

```kotlin
fun f(n: Int): Int {
    println(n)                         // prints: 3 | 1 | 2
    return n
}

fun g(a: Int = f(1), b: Int = f(2), c: Int): Int = a + b + c

fun main() {
    println(g(c = f(3)))               // prints: 6
}
```

### index-checked-after-evaluation

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation), rule 3.

```kotlin
fun arr(): Array<Int> {
    println("arr")                     // prints: arr
    return Array<Int>(3)
}

fun idx(): Int {
    println("idx")                     // prints: idx
    return 5
}

fun main() {
    val v = arr()[idx()]               // panics
}
```

### abrupt-completion-stops-evaluation

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation).

```kotlin
fun f(n: Int): Int {
    println(n)                         // prints: 1
    return n
}

fun boom(): Int {
    panic("boom")
}

fun main() {
    val a = f(1) + boom() + f(3)       // panics
}
```

### return-in-an-operand

Section: [5.1.1](../05-expressions.md#511-order-of-evaluation), and [5.1.2](../05-expressions.md#512-the-value-of-a-block).

```kotlin
fun f(n: Int): Int {
    println(n)                         // prints: 1
    return n
}

fun g(stop: Boolean): Int {
    val a = f(1) + (if stop { return -1 } else { 2 }) + f(3)
    return a
}

fun main() {
    println(g(true))                   // prints: -1
}
```

### block-value-is-the-last-expression

Section: [5.1.2](../05-expressions.md#512-the-value-of-a-block).

```kotlin
fun main() {
    val c = true
    val a = if c {
        val x = 2
        x * 3
    } else {
        0
    }
    println(a)                         // prints: 6
    val f = { n: Int ->
        val m = n + 1
        m * m
    }
    println(f(2))                      // prints: 9
}
```

### block-ending-with-a-declaration-is-unit

Section: [5.1.2](../05-expressions.md#512-the-value-of-a-block).

```kotlin
fun f(c: Boolean) {
    val a: Int = if c { val y = 1 } else { 2 }    // error: the first branch is Unit
    var v = 0
    val b: Int = if c { v = 1 } else { 2 }        // error: an assignment is not an expression
    val d: Int = if c { for i in 0 ..< 3 { } } else { 2 }   // error: a loop gives Unit
}
```

### lambda-ending-with-a-statement-is-unit

Section: [5.1.2](../05-expressions.md#512-the-value-of-a-block).

```kotlin
fun main() {
    var v = 0
    val f = { v = 5 }
    val u: Unit = f()
    println(v)                         // prints: 5
    println(u == Unit)                 // prints: true
}
```

### block-that-cannot-complete-is-nothing

Section: [5.1.2](../05-expressions.md#512-the-value-of-a-block).

```kotlin
fun f(s: String?): Int {
    val n: Int = if s == null {
        println("none")                // prints: none
        return 0
    } else {
        s.length
    }
    return n
}

fun main() {
    println(f(null))                   // prints: 0
    println(f("abc"))                  // prints: 3
}
```

### expected-type-flows-into-branches

Section: [5.1.3](../05-expressions.md#513-expected-types). The last expression of each block has the expected type of the `if` and `when`.

```kotlin
fun pick(n: Int): Int32 {
    return when n {
        0 -> 1
        else -> {
            val m: Int32 = 2
            m + 1
        }
    }
}

fun main() {
    val a: Int32 = if pick(0) > 0 { 5 } else { 6 }
    val b: Int32? = (7)
    println(pick(1))                   // prints: 3
}
```

### not-assignable-to-the-expected-type

Section: [5.1.3](../05-expressions.md#513-expected-types).

```kotlin
fun take(s: String) { }

fun f(n: Int): String {
    val a: String = n                  // error
    take(n)                            // error
    var s = "a"
    s = n                              // error
    return n                           // error
}
```

### lambda-for-unit-discards-the-value

Section: [5.1.3](../05-expressions.md#513-expected-types), and [5.14.2](../05-expressions.md#5142-the-body).

```kotlin
fun count(): Int {
    println("counted")                 // prints: counted
    return 1
}

fun main() {
    val f: () -> Unit = { count() }    // OK: the Int is discarded
    f()
}
```

### lambda-for-unit-needs-a-permitted-statement

Section: [5.1.3](../05-expressions.md#513-expected-types), [5.14.2](../05-expressions.md#5142-the-body), and [6.3](../06-statements.md#63-expression-statements).

```kotlin
fun parse(): Result<Int, String> = Ok(1)

fun f(n: Int) {
    val a: () -> Unit = { 42 }         // error: 42 is not permitted as a statement
    val b: () -> Unit = { n + 1 }      // error
    val c: () -> Unit = { parse() }    // error: a Result is discarded
    val d: () -> Unit = { println(n) } // OK
}
```

## 5.2 Names and receivers

### inner-scope-first

Section: [5.2.1](../05-expressions.md#521-simple-names).

```kotlin
val top = "top-level"

class K {
    val top = "member"
    fun member(): String = top
    fun local(): String {
        val top = "local"
        return top
    }
}

fun main() {
    println(top)                       // prints: top-level
    println(K().member())              // prints: member
    println(K().local())               // prints: local
}
```

### local-used-before-its-declaration

Section: [5.2.1](../05-expressions.md#521-simple-names), and [6.2.2](../06-statements.md#622-scope). Before the declaration, the name denotes the outer variable.

```kotlin
val y = "outer"

fun main() {
    println(y)                         // prints: outer
    val y = "inner"
    println(y)                         // prints: inner
}
```

### local-used-before-its-declaration-without-outer

Section: [5.2.1](../05-expressions.md#521-simple-names).

```kotlin
fun f() {
    println(z)                         // error: z is not yet declared
    val z = 1
    println(nope)                      // error: no declaration
}
```

### initializer-uses-the-outer-variable

Section: [5.2.1](../05-expressions.md#521-simple-names), and [6.2.2](../06-statements.md#622-scope). An implementation should warn that the local variable hides the parameter.

```kotlin
fun f(x: Int) {
    val x = x + 1
    println(x)                         // prints: 11
}

fun main() {
    f(10)
}
```

### constructor-parameter-in-initializers

Section: [5.2.1](../05-expressions.md#521-simple-names), and [7.7.2](../07-declarations.md#772-constructors).

```kotlin
class A(x: Int) {
    val x: Int = x * 2                 // the parameter x
}

class C(var n: Int) {
    init {
        n = n + 1                      // the property n
    }
}

fun main() {
    println(A(3).x)                    // prints: 6
    println(C(1).n)                    // prints: 2
}
```

### constructor-parameter-in-superclass-arguments

Section: [5.2.1](../05-expressions.md#521-simple-names), and [7.7.3](../07-declarations.md#773-initialization). In the arguments of the superclass, `n` is the parameter, because the property is not yet initialized.

```kotlin
open class Base(val s: String)

class D(val n: Int) : Base("n=$n")

fun main() {
    println(D(3).s)                    // prints: n=3
}
```

### constructor-parameter-only-in-initializers

Section: [5.2.1](../05-expressions.md#521-simple-names), and rule 1 of [7.7.2](../07-declarations.md#772-constructors).

```kotlin
class B(y: Int) {
    val z = y                          // OK
    fun g(): Int = y                   // error: the parameter is not in scope here
}
```

### enum-entries-in-the-class-body

Section: [5.2.1](../05-expressions.md#521-simple-names), rule 1, and [7.10](../07-declarations.md#710-enum-classes).

```kotlin
enum class Dir {
    UP, DOWN;

    fun flip(): Dir = if this == UP { DOWN } else { UP }
}

fun main() {
    println(Dir.UP.flip())             // prints: DOWN
}
```

### this-in-a-class-and-an-extension

Section: [5.2.2](../05-expressions.md#522-this-and-super).

```kotlin
class Box<T>(val v: T) {
    fun self(): Box<T> = this
}

fun String.twice(): String = this + this

fun main() {
    println(Box(1).self().v)           // prints: 1
    println("ab".twice())              // prints: abab
}
```

### labeled-this

Section: [5.2.2](../05-expressions.md#522-this-and-super).

```kotlin
fun <T> with2(x: T, f: T.() -> Int): Int = x.f()

fun String.outer(): Int {
    return with2(10) inner@{ this@inner + this@outer.length }
}

fun main() {
    println("abc".outer())             // prints: 13
}
```

### implicit-label-of-a-lambda

Section: [5.2.2](../05-expressions.md#522-this-and-super), and rule 2 of [5.13](../05-expressions.md#513-jump-expressions). A lambda that is an argument of `with2`, and has no label of its own, has the label `with2`.

```kotlin
fun <T> with2(x: T, f: T.() -> Int): Int = x.f()

fun String.outer(): Int {
    return with2(10) { this@with2 * 2 + this@outer.length }
}

fun main() {
    println("abc".outer())             // prints: 23
}
```

### super-calls-the-superclass

Section: [5.2.2](../05-expressions.md#522-this-and-super).

```kotlin
open class Base {
    open fun name(): String = "base"
}

class Derived : Base() {
    override fun name(): String = "derived+" + super.name()
}

fun main() {
    println(Derived().name())          // prints: derived+base
}
```

### super-with-several-implementations

Section: [5.2.2](../05-expressions.md#522-this-and-super), and rule 6 of [7.7.5](../07-declarations.md#775-overriding).

```kotlin
interface A {
    fun hi(): String = "A"
}

interface B {
    fun hi(): String = "B"
}

class C : A, B {
    override fun hi(): String = super<A>.hi() + super<B>.hi()
}

fun main() {
    println(C().hi())                  // prints: AB
}
```

### super-errors

Section: [5.2.2](../05-expressions.md#522-this-and-super).

```kotlin
interface A {
    fun hi(): String = "A"
}

interface B {
    fun hi(): String = "B"
}

interface I {
    fun f(): Int
}

class C : A, B {
    override fun hi(): String = super.hi()     // error: both A and B implement hi
}

class K : I {
    override fun f(): Int = super.f()          // error: f is abstract
    fun g(): Any = super                       // error: super is not an expression
}
```

## 5.3 String templates

### template-conversions

Section: [5.3](../05-expressions.md#53-string-templates).

```kotlin
data class P(val x: Int)

class Named {
    override fun toString(): String = "named"
}

fun main() {
    val n: Int32 = 5
    val s: String? = null
    val c = 'x'
    val d = 1.5
    println("n=$n s=$s c=$c d=$d")     // prints: n=5 s=null c=x d=1.5
    println("${1 + 2} ${P(1)}")        // prints: 3 P(x=1)
    println("${Named()}")              // prints: named
    val b = true
    println("$b${null}")               // prints: truenull
}
```

### template-expressions-left-to-right

Section: [5.3](../05-expressions.md#53-string-templates).

```kotlin
fun f(n: Int): Int {
    println(n)                         // prints: 1 | 2
    return n
}

fun main() {
    println("${f(1)}-${f(2)}")         // prints: 1-2
}
```

### template-of-an-array

Section: [5.3](../05-expressions.md#53-string-templates). An implementation should warn. The text of the result is not specified here.

```kotlin
fun main() {
    val xs = Array<Int>(1)
    val s = "$xs"
}
```

## 5.4 Member access

### variable-before-type

Section: [5.4.1](../05-expressions.md#541-), and [7.2.2](../07-declarations.md#722-resolving-names).

```kotlin
enum class Color { RED }

fun main() {
    val Color = "v"
    println(Color.length)              // prints: 1
}
```

### variable-hides-the-type-for-qualified-names

Section: [5.4.1](../05-expressions.md#541-), and [7.2.2](../07-declarations.md#722-resolving-names).

```kotlin
enum class Color { RED }

fun f() {
    val Color = "v"
    val c = Color.RED                  // error: Color is the String variable
}
```

### members-through-a-type-name

Section: [5.4.1](../05-expressions.md#541-).

```kotlin
class Outer {
    class Inner(val n: Int)
}

enum class Dir { UP }

fun main() {
    println(Outer.Inner(1).n)          // prints: 1
    val d: Dir = Dir.UP
    println(d)                         // prints: UP
    println(Int32.MAX_VALUE)           // prints: 2147483647
}
```

### wrong-kind-of-member

Section: [5.4.1](../05-expressions.md#541-).

```kotlin
fun f(n: Int, s: String) {
    val a = String.length              // error: an instance member through a type name
    val b = n.MAX_VALUE                // error: through an expression
}
```

### nullable-receiver

Section: [5.4.1](../05-expressions.md#541-).

```kotlin
fun String?.orBlank(): String = this ?: ""

fun String.shout(): String = this + "!"

fun f(s: String?) {
    val a = s.length                   // error: s is nullable
    val b = s.shout()                  // error: shout needs a non-null receiver
    val c = s.orBlank()                // OK
}
```

### nullable-receiver-extension-runs

Section: [5.4.1](../05-expressions.md#541-), and [7.5.2](../07-declarations.md#752-extension-functions).

```kotlin
fun String?.orBlank(): String = this ?: "(blank)"

fun none(): String? = null

fun main() {
    println(none().orBlank())          // prints: (blank)
    println("a".orBlank())             // prints: a
}
```

### member-before-extension

Section: [5.4.1](../05-expressions.md#541-), and [7.5.2](../07-declarations.md#752-extension-functions). An implementation should warn that the extension is hidden.

```kotlin
class A {
    fun hi(): String = "member"
}

fun A.hi(): String = "extension"

fun main() {
    println(A().hi())                  // prints: member
}
```

### safe-call

Section: [5.4.2](../05-expressions.md#542-), rule 1.

```kotlin
class User(val name: String) {
    fun greet(prefix: String): String = prefix + name
}

fun find(ok: Boolean): User? = if ok { User("ann") } else { null }

fun arg(): String {
    println("arg")                     // prints: arg
    return "hi "
}

fun main() {
    val u = find(false)
    val v = find(true)
    println(u?.name)                   // prints: null
    println(v?.name)                   // prints: ann
    println(u?.greet(arg()))           // prints: null
    println(v?.greet(arg()))           // prints: hi ann
}
```

### safe-call-evaluates-the-receiver-once

Section: [5.4.2](../05-expressions.md#542-), rule 1.

```kotlin
class User(val name: String)

fun next(): User? {
    println("next")                    // prints: next
    return User("bo")
}

fun main() {
    println(next()?.name)              // prints: bo
}
```

### safe-call-type-is-nullable

Section: [5.4.2](../05-expressions.md#542-), rule 1.

```kotlin
class User(val name: String)

fun f(u: User?) {
    val a: String = u?.name            // error: a String?
    val b: String? = u?.name           // OK
    val c: Int? = u?.name?.length      // OK
}
```

### safe-call-chain

Section: [5.4.2](../05-expressions.md#542-).

```kotlin
class User(val name: String)

fun f(u: User?) {
    val a = u?.name.length             // error: u?.name is a String?
    val b = u?.name?.length            // OK
}
```

### safe-call-on-a-non-null-type

Section: [5.4.2](../05-expressions.md#542-), rule 5. An implementation should warn.

```kotlin
class User(val name: String)

fun main() {
    val w = User("x")
    val s: String = w?.name            // the type is String
    println(s)                         // prints: x
}
```

### safe-call-on-a-type-parameter

Section: [5.4.2](../05-expressions.md#542-), rule 4.

```kotlin
fun <T> show(x: T): String? = x?.toString()

fun main() {
    println(show<String?>(null))       // prints: null
    println(show(5))                   // prints: 5
}
```

### safe-call-on-a-nullable-result

Section: [5.4.2](../05-expressions.md#542-), rule 3, and rule 4 of [3.7](../03-types.md#37-result).

```kotlin
fun f(r: Result<Int, String>?) {
    val s = r?.toString()              // error
}
```

### not-null-assertion

Section: [5.4.3](../05-expressions.md#543-). An implementation should warn about each `!!`.

```kotlin
fun find(ok: Boolean): String? = if ok { "abc" } else { null }

fun <T> force(x: T): Any = x!!         // the type of x!! is T & Any

fun main() {
    val s: String = find(true)!!
    println(s.length)                  // prints: 3
    println(force("t"))                // prints: t
    val t = find(false)!!              // panics
}
```

### not-null-assertion-on-a-type-parameter

Section: [5.4.3](../05-expressions.md#543-).

```kotlin
fun <T> force(x: T): Any = x!!

fun main() {
    val a = force<String?>(null)       // panics
}
```

### elvis

Section: [5.4.4](../05-expressions.md#544-).

```kotlin
fun find(ok: Boolean): String? = if ok { "abc" } else { null }

fun fallback(): String {
    println("fallback")                // prints: fallback
    return "none"
}

fun main() {
    println(find(true) ?: fallback())  // prints: abc
    println(find(false) ?: fallback()) // prints: none
    println(find(false) ?: find(false) ?: "last")   // prints: last
}
```

### elvis-with-a-jump

Section: [5.4.4](../05-expressions.md#544-). The type of `return` is `Nothing`, so the type of the `?:` is `String`.

```kotlin
fun len(s: String?): Int {
    val t = s ?: return -1
    return t.length
}

fun main() {
    println(len(null))                 // prints: -1
    println(len("ab"))                 // prints: 2
}
```

### elvis-with-a-panic

Section: [5.4.4](../05-expressions.md#544-).

```kotlin
fun find(): String? = null

fun main() {
    val t: String = find() ?: panic("missing")     // panics
}
```

### elvis-types

Section: [5.4.4](../05-expressions.md#544-).

```kotlin
fun maybe32(): Int32? = 7

fun f(s: String?) {
    val a: String = s ?: "x"           // OK
    val b = s ?: "x"
    val c: String = b                  // OK: b is a String
    val d = maybe32() ?: 0
    val e: Int = d                     // OK: d is an Int
    val g: Int32 = maybe32() ?: 0      // OK: the literal is an Int32
    val h: Int = maybe32() ?: 0        // OK: the value is widened
    val k: String = s ?: 1             // error: 1 is not a String
}
```

### elvis-on-a-non-null-type

Section: [5.4.4](../05-expressions.md#544-). An implementation should warn.

```kotlin
fun never(): String {
    println("never")
    return "b"
}

fun main() {
    println("a" ?: never())            // prints: a
}
```

### index-expressions

Section: [5.4.5](../05-expressions.md#545-index-expressions).

```kotlin
class Grid {
    operator fun get(i: Int, j: Int): Int = i * 10 + j
}

fun main() {
    val xs = Array<Int>(3) { i -> i + 1 }
    println(xs[2])                     // prints: 3
    println("abc"[1])                  // prints: b
    println(Grid()[1, 2])              // prints: 12
}
```

### map-index-gives-the-zero-value

Section: [5.4.5](../05-expressions.md#545-index-expressions), and [3.9](../03-types.md#39-zero-values).

```kotlin
fun main() {
    val a = MutableMap<String, Int>()
    val b = MutableMap<String, String>()
    val c = MutableMap<String, Int?>()
    val d = MutableMap<String, Boolean>()
    a["k"] = 5
    println(a["k"])                    // prints: 5
    println(a["x"])                    // prints: 0
    println(b["x"].length)             // prints: 0
    println(c["x"])                    // prints: null
    println(d["x"])                    // prints: false
}
```

### map-get-returns-null

Section: [5.4.5](../05-expressions.md#545-index-expressions).

```kotlin
fun main() {
    val b = MutableMap<String, String>()
    println(b.get("x"))                // prints: null
    b["x"] = "y"
    println(b.get("x"))                // prints: y
}
```

### map-index-without-zero-value

Section: [5.4.5](../05-expressions.md#545-index-expressions), and [3.9](../03-types.md#39-zero-values).

```kotlin
fun <T> first(m: Map<String, T>): T = m["a"]                // error: T has no zero value

fun f(m: Map<String, List<Int>>, n: Map<String, Int>) {
    val a = m["a"]                     // error: List<Int> has no zero value
    val b = n.get("a")                 // error: there is no get for a primitive value type
    val c = m.get("a")                 // OK: a List<Int>?
}
```

### index-errors

Section: [5.4.5](../05-expressions.md#545-index-expressions).

```kotlin
class Plain {
    fun get(i: Int): Int = i
}

fun f(xs: Array<Int>, m: Map<String, Int>) {
    val a = xs[0, 1]                   // error: an array takes one index
    val b = "abc"[0, 1]                // error
    val c = Plain()[0]                 // error: get is not declared with operator
    val d = m[1]                       // error: the key type is String
}
```
