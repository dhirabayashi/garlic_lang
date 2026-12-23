# Cases for chapter 5: Expressions

These cases check the rules of [chapter 5](../05-expressions.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format.

The cases cover 5.1 to 5.9. The cases for the remaining sections are yet to be written. No case depends on the rules that chapters 8 and 9 are to specify, such as postfix `?` and the types of Java members.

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

## 5.5 Calls

### positional-and-named-arguments

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters), rules 1 and 2.

```kotlin
fun box(a: Int, b: Int, c: Int): Int = a * 100 + b * 10 + c

fun main() {
    println(box(1, 2, 3))              // prints: 123
    println(box(c = 3, a = 1, b = 2))  // prints: 123
    println(box(a = 1, 2, c = 3))      // prints: 123
}
```

### positional-after-named-at-another-position

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters), rules 2 and 4.

```kotlin
fun box(a: Int, b: Int, c: Int): Int = a * 100 + b * 10 + c

fun f() {
    val x = box(b = 2, 1, 3)           // error: b = 2 is not at the position of b
    val y = box(1, 2)                  // error: c has no argument
    val z = box(1, 2, 3, 4)            // error: too many arguments
    val w = box(1, 2, 3, a = 1)        // error: a is assigned twice
    val v = box(1, 2, d = 3)           // error: there is no parameter d
}
```

### trailing-lambda-is-the-last-parameter

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters), rule 3.

```kotlin
fun twice(n: Int, f: (Int) -> Int): Int = f(f(n))

fun main() {
    println(twice(1) { it * 3 })       // prints: 9
    println(twice(1, { it + 1 }))      // prints: 3
}
```

### vararg-parameters

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters), and [3.4.5](../03-types.md#345-vararg-parameters).

```kotlin
fun sum(vararg xs: Int): Int {
    var total = 0
    for x in xs {
        total += x
    }
    return total
}

fun tags(first: String, vararg rest: String, last: String = "."): String {
    var s = first
    for r in rest {
        s += r
    }
    return s + last
}

fun main() {
    println(sum())                     // prints: 0
    println(sum(1, 2, 3))              // prints: 6
    val a = Array<Int>(2) { i -> i + 10 }
    println(sum(*a))                   // prints: 21
    println(sum(1, *a, 4))             // prints: 26
    println(sum(xs = *a))              // prints: 21
    println(tags("a", "b", "c"))       // prints: abc.
    println(tags("a", "b", last = "!"))   // prints: ab!
}
```

### vararg-is-a-new-array

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters). The array passed with `*` is not the parameter.

```kotlin
fun clear(vararg xs: Int) {
    xs[0] = 0
}

fun main() {
    val a = Array<Int>(1) { 7 }
    clear(*a)
    println(a[0])                      // prints: 7
}
```

### vararg-literals-take-the-element-type

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters).

```kotlin
fun count32(vararg xs: Int32): Int = xs.size

fun f() {
    val a = count32(1, 2)              // OK: the literals are Int32
    val b = count32(3_000_000_000)     // error: does not fit in Int32
}
```

### spread-errors

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters).

```kotlin
fun one(x: Int): Int = x

fun sum(vararg xs: Int): Int = 0

fun f(a: Array<Int>, b: Array<Int32>) {
    val x = one(*a)                    // error: x is not a vararg parameter
    val y = sum(*b)                    // error: an Array<Int32> is not an Array<Int>
    val z = sum(xs = a)                // error: write xs = *a
}
```

### default-value-uses-earlier-parameters

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters), and rule 2 of [7.5.1](../07-declarations.md#751-parameters-and-bodies).

```kotlin
fun area(w: Int, h: Int = w): Int = w * h

fun bad(a: Int = b, b: Int = 1): Int = a      // error: b is a later parameter

fun main() {
    println(area(3))                   // prints: 9
}
```

### generic-vararg-needs-inline-for-primitives

Section: [5.5.1](../05-expressions.md#551-arguments-and-parameters), [3.4.5](../03-types.md#345-vararg-parameters), and rule 1 of [3.4.3](../03-types.md#343-arrays-and-type-parameters).

```kotlin
fun <T> many(vararg xs: T): Int = xs.size

inline fun <T> manyInline(vararg xs: T): Int = xs.size

fun f() {
    val a = many("a", "b")             // OK: T = String
    val b = many(1, 2)                 // error: T = Int, and many is not inline
    val c = manyInline(1, 2)           // OK
}
```

### inner-level-wins

Section: [5.5.2](../05-expressions.md#552-candidates). The local function is applicable, so the more specific top-level function is not considered.

```kotlin
fun g(x: Int): String = "top-level"

fun main() {
    fun g(x: Any): String = "local"
    println(g(1))                      // prints: local
}
```

### member-of-the-implicit-receiver-first

Section: [5.5.2](../05-expressions.md#552-candidates).

```kotlin
fun name(): String = "top-level"

class K {
    fun name(): String = "member"
    fun show(): String = name()
}

fun main() {
    println(K().show())                // prints: member
}
```

### extension-when-the-member-is-not-applicable

Section: [5.5.2](../05-expressions.md#552-candidates).

```kotlin
class A {
    fun f(x: Int): String = "member"
}

fun A.f(x: String): String = "extension"

fun main() {
    println(A().f(1))                  // prints: member
    println(A().f("s"))                // prints: extension
}
```

### local-extension-first

Section: [5.5.2](../05-expressions.md#552-candidates).

```kotlin
fun String.tag(): String = "top-level"

class K {
    fun String.tag(): String = "member extension"
    fun show(): String = "a".tag()
}

fun main() {
    println(K().show())                // prints: member extension
    fun String.tag(): String = "local"
    println("a".tag())                 // prints: local
}
```

### calling-a-function-value

Section: [5.5.2](../05-expressions.md#552-candidates).

```kotlin
class Adder(val n: Int) {
    operator fun invoke(x: Int): Int = x + n
}

fun main() {
    val double: (Int) -> Int = { it * 2 }
    val add = Adder(10)
    println(double(3))                 // prints: 6
    println(add(1))                    // prints: 11
}
```

### function-before-function-value

Section: [5.5.2](../05-expressions.md#552-candidates).

```kotlin
fun k(x: Int): String = "function"

val k: (Int) -> String = { "value" }

fun main() {
    println(k(1))                      // prints: function
}
```

### calling-a-value-with-a-receiver

Section: [5.5.2](../05-expressions.md#552-candidates), and rule 3 of [3.6](../03-types.md#36-function-types).

```kotlin
fun main() {
    val ext: String.(Int) -> String = { this + it }
    println("ab".ext(1))               // prints: ab1
    println(ext("ab", 2))              // prints: ab2
    val plain: (String, Int) -> String = { s, n -> s + n }
    println(plain("cd", 3))            // prints: cd3
}
```

### calling-a-plain-function-value-with-a-receiver

Section: [5.5.2](../05-expressions.md#552-candidates).

```kotlin
fun f() {
    val plain: (String, Int) -> String = { s, n -> s + n }
    val a = "cd".plain(3)              // error: plain has no receiver
}
```

### calling-a-property-of-a-function-type

Section: [5.5.2](../05-expressions.md#552-candidates). The value of the member property is called, and `h` is not passed to it.

```kotlin
class Handler(val name: String) {
    val act: (Int) -> String = { "$name$it" }
}

fun find(ok: Boolean): Handler? = if ok { Handler("h") } else { null }

fun main() {
    val h = Handler("h")
    println(h.act(1))                  // prints: h1
    println(find(false)?.act(2))       // prints: null
    println(find(true)?.act(3))        // prints: h3
}
```

### receiver-is-not-converted

Section: [5.5.3](../05-expressions.md#553-applicable-candidates).

```kotlin
fun Int.twice(): Int = this * 2

fun f(i: Int32) {
    val a = i.twice()                  // error: an extension of Int is not applicable to an Int32
    val b = i.toInt().twice()          // OK
    val c = 5.twice()                  // OK: the literal is an Int
}
```

### invisible-candidate-is-not-applicable

Section: [5.5.3](../05-expressions.md#553-applicable-candidates), rule 5.

```kotlin
class A {
    private fun f(x: Int): String = "private"
    fun f(x: Any): String = "public"
    fun inside(): String = f(1)
}

fun main() {
    println(A().f(1))                  // prints: public
    println(A().inside())              // prints: private
}
```

### type-arguments-must-fit

Section: [5.5.3](../05-expressions.md#553-applicable-candidates), rule 2.

```kotlin
fun <T : Number> num(x: T): T = x

fun f() {
    val a = num<String>("a")           // error: String is not a Number
    val b = num<Int, Int>(1)           // error: one type parameter
    val c = num<Int>(1)                // OK
}
```

### literal-argument-must-fit

Section: [5.5.3](../05-expressions.md#553-applicable-candidates).

```kotlin
fun b(x: Byte): Byte = x

fun f() {
    val a = b(1)                       // OK
    val c = b(200)                     // error: no applicable candidate
}
```

### lambda-arity-selects-the-candidate

Section: [5.5.3](../05-expressions.md#553-applicable-candidates). The second function has a further parameter before the function, which takes the trailing lambda, so that the two do not depend on the JVM representation of function types (chapter 8) to differ in their signatures.

```kotlin
fun run1(f: (Int) -> Int): String = "one"

fun run1(tag: String = "", f: (Int, Int) -> Int): String = "two"

fun main() {
    println(run1 { a, b -> a + b })    // prints: two
    println(run1 { it + 1 })           // prints: one
}
```

### lambda-without-parameters-is-ambiguous

Section: [5.5.3](../05-expressions.md#553-applicable-candidates), and [5.5.4](../05-expressions.md#554-the-most-specific-candidate). A lambda without a parameter list agrees with zero and with one parameter, and neither function type is more specific. As in the previous case, the second function has a further parameter. The default value does not help, because no candidate is at least as specific as the other.

```kotlin
fun h(f: () -> Int): String = "zero"

fun h(tag: String = "", f: (Int) -> Int): String = "one"

fun g() {
    val a = h { 5 }                    // error: ambiguous
    val b = h { -> 5 }                 // OK: zero parameters
}
```

### most-specific-numeric-candidate

Section: [5.5.4](../05-expressions.md#554-the-most-specific-candidate), rules 1 and 2.

```kotlin
fun f(x: Int32): String = "Int32"
fun f(x: Int): String = "Int"
fun f(x: Any): String = "Any"

fun g(x: Int): String = "Int"
fun g(x: Any): String = "Any"

fun main() {
    val i: Int32 = 1
    println(f(1))                      // prints: Int
    println(f(i))                      // prints: Int32
    println(f("a"))                    // prints: Any
    println(g(i))                      // prints: Int
}
```

### most-specific-for-a-literal

Section: [5.5.4](../05-expressions.md#554-the-most-specific-candidate), rule 3.

```kotlin
fun k(x: Int32): String = "Int32"
fun k(x: Byte): String = "Byte"

fun m(x: Short): String = "Short"
fun m(x: Byte): String = "Byte"

fun q(x: BigInt): String = "BigInt"
fun q(x: Int32): String = "Int32"

fun n(x: Int?): String = "Int?"
fun n(x: Int32): String = "Int32"

fun main() {
    println(k(1))                      // prints: Int32
    println(m(1))                      // prints: Short
    println(q(1))                      // prints: Int32
    println(q(10_000_000_000))         // prints: BigInt
    println(n(1))                      // prints: Int?
    val i: Int32 = 1
    println(n(i))                      // prints: Int32
}
```

### tie-breaking-criteria

Section: [5.5.4](../05-expressions.md#554-the-most-specific-candidate).

```kotlin
fun <T> p(x: T): String = "generic"
fun p(x: String): String = "String"

fun d(a: Int): String = "one"
fun d(a: Int, b: Int = 0): String = "default"

fun v(a: Int): String = "one"
fun v(vararg a: Int): String = "vararg"

fun main() {
    println(p("a"))                    // prints: String
    println(p(1))                      // prints: generic
    println(d(1))                      // prints: one
    println(v(1))                      // prints: one
    println(v())                       // prints: vararg
}
```

### ambiguous-call

Section: [5.5.4](../05-expressions.md#554-the-most-specific-candidate).

```kotlin
fun amb(a: Int, b: Any): String = "first"
fun amb(a: Any, b: Int): String = "second"

fun f() {
    val x = amb(1, 1)                  // error: ambiguous
    val y = amb(1, "s")                // OK: only the first is applicable
}
```

### receiver-as-the-first-argument

Section: [5.5.4](../05-expressions.md#554-the-most-specific-candidate). Extensions are selected by the static type of the receiver.

```kotlin
fun Any.w(): String = "Any"
fun String.w(): String = "String"

fun main() {
    println("a".w())                   // prints: String
    val x: Any = "a"
    println(x.w())                     // prints: Any
}
```

### infix-calls

Section: [5.5.5](../05-expressions.md#555-infix-calls).

```kotlin
class V(val n: Int) {
    infix fun join(o: V): V = V(n * 10 + o.n)
    fun plain(o: V): V = V(n + o.n)
}

infix fun Int.times10(k: Int): Int = this * 10 + k

fun main() {
    println((V(1) join V(2)).n)        // prints: 12
    println(3 times10 4)               // prints: 34
}
```

### infix-needs-the-modifier

Section: [5.5.5](../05-expressions.md#555-infix-calls).

```kotlin
class V(val n: Int) {
    fun plain(o: V): V = V(n + o.n)
}

fun f() {
    val a = V(1) plain V(2)            // error: plain is not declared with infix
}
```

### type-of-a-call

Section: [5.5.6](../05-expressions.md#556-type-of-a-call), and [5.6](../05-expressions.md#56-type-argument-inference).

```kotlin
class Box<T>(val v: T)

fun fail(): Nothing = panic("fail")

fun main() {
    val a: Box<Int> = Box(1)
    val b: Box<Int32> = Box(1)         // T = Int32, from the expected type
    val c = Box("s")
    val d: Box<String> = c
    println(b.v)                       // prints: 1
    val n: Int = fail()                // panics
}
```

## 5.6 Type argument inference

### inference-from-arguments

Section: [5.6](../05-expressions.md#56-type-argument-inference).

```kotlin
open class Animal
class Cat : Animal()
class Dog : Animal()

fun <T> pick(a: T, b: T): T = a

fun main() {
    val p = pick(Cat(), Dog())         // T = Animal
    val q: Animal = p
    val xs = listOf(1, 2)
    val ys: List<Int> = xs
    println(pick("a", "b"))            // prints: a
}
```

### inferred-common-supertype-is-not-more-specific

Section: [5.6](../05-expressions.md#56-type-argument-inference), and [3.13](../03-types.md#313-common-supertype).

```kotlin
open class Animal
class Cat : Animal()
class Dog : Animal()

fun <T> pick(a: T, b: T): T = a

fun f() {
    val c: Cat = pick(Cat(), Dog())    // error: Dog is not a Cat
    val p = pick(Cat(), Dog())
    val d: Cat = p                     // error: p is an Animal
}
```

### inference-with-the-expected-type

Section: [5.6](../05-expressions.md#56-type-argument-inference), step 2.

```kotlin
fun <T> pick(a: T, b: T): T = a

fun main() {
    val xs: List<Int32> = listOf(1, 2)
    val s: List<String> = emptyList()
    val i: Int32 = 3
    val n: Int = pick(i, i)            // T = Int: the arguments are widened
    println(n * 1_000_000_000)         // prints: 3000000000
}
```

### inference-fails

Section: [5.6](../05-expressions.md#56-type-argument-inference), step 4.

```kotlin
fun <T> make(): List<T> = emptyList()

fun <A, B> two(a: A, b: B): A = a

fun f() {
    val a = emptyList()                // error: T cannot be inferred
    val b = make()                     // error
    val c = two<Int>(1, 2)             // error: all type arguments or none
    val d: List<String> = make()       // OK
}
```

### numeric-arguments-for-a-type-parameter

Section: [5.6](../05-expressions.md#56-type-argument-inference), numeric arguments.

```kotlin
fun <T> pick(a: T, b: T): T = a

fun main() {
    val i: Int32 = 5
    val xs = listOf(i)                 // List<Int32>
    val ys = listOf(i, 0)              // List<Int>: the Int32 is widened
    val zs: List<Int> = listOf(i)      // T = Int
    val e: List<Int32> = xs
    val g: List<Int> = ys
    val p = pick(i, 3_000_000_000)     // T = Int
    println(p + 3_000_000_000)         // prints: 3000000005
    val q = pick(i, 7)                 // T = Int
    println(q * 1_000_000_000)         // prints: 5000000000
}
```

### numeric-arguments-types

Section: [5.6](../05-expressions.md#56-type-argument-inference), numeric arguments.

```kotlin
fun f(i: Int32) {
    val xs = listOf(i)
    val a: List<Int> = xs              // error: xs is a List<Int32>
    val ys = listOf(i, 0)
    val b: List<Int32> = ys            // error: ys is a List<Int>
}
```

### inference-with-a-bound

Section: [5.6](../05-expressions.md#56-type-argument-inference).

```kotlin
fun <T : Comparable<T>> larger(a: T, b: T): T = if a > b { a } else { b }

fun main() {
    println(larger(1, 2))              // prints: 2
    println(larger("b", "a"))          // prints: b
    val i: Int32 = 5
    println(larger(i, 7))              // prints: 7
    println(larger<Int32>(i, 7))       // prints: 7
}
```

### inference-for-lambdas

Section: [5.6](../05-expressions.md#56-type-argument-inference), step 3.

```kotlin
fun <T, R> apply1(x: T, f: (T) -> R): R = f(x)

fun main() {
    println(apply1(3) { it * 2 })      // prints: 6
    println(apply1("ab") { it.length })   // prints: 2
    val xs = listOf(1, 2)
    println(xs.map { "$it!" })         // prints: [1!, 2!]
}
```

## 5.7 Operators

### operator-functions

Section: [5.7.1](../05-expressions.md#571-operator-functions).

```kotlin
data class Vec(val x: Int, val y: Int) {
    operator fun plus(o: Vec): Vec = Vec(x + o.x, y + o.y)
    operator fun unaryMinus(): Vec = Vec(-x, -y)
    operator fun times(k: Int): Vec = Vec(x * k, y * k)
    operator fun get(i: Int): Int = if i == 0 { x } else { y }
    operator fun contains(v: Int): Boolean = v == x || v == y
    operator fun compareTo(o: Vec): Int32 = (x * x + y * y).compareTo(o.x * o.x + o.y * o.y)
    operator fun invoke(k: Int): Int = x * k
}

fun main() {
    val a = Vec(1, 2)
    val b = Vec(3, 4)
    println(a + b)                     // prints: Vec(x=4, y=6)
    println(-a)                        // prints: Vec(x=-1, y=-2)
    println(a * 3)                     // prints: Vec(x=3, y=6)
    println(b[1])                      // prints: 4
    println(2 in a)                    // prints: true
    println(5 !in a)                   // prints: true
    println(a < b)                     // prints: true
    println(a(7))                      // prints: 7
}
```

### operator-needs-the-modifier

Section: [5.7.1](../05-expressions.md#571-operator-functions).

```kotlin
class V(val n: Int) {
    fun plus(o: V): V = V(n + o.n)
}

fun f(a: V, b: V) {
    val c = a + b                      // error: plus is not declared with operator
    val d = a.plus(b)                  // OK: an ordinary call
}
```

### operators-that-cannot-be-defined

Section: [5.7.1](../05-expressions.md#571-operator-functions), rules 2 and 3.

```kotlin
class V(val n: Int) {
    operator fun plus(o: V): V = V(n + o.n)
}

fun f(a: V, b: V) {
    val c = a &+ b                     // error: &+ is defined only for the numeric types
    val d = a && b                     // error: the operands must be Boolean
}
```

### comparable-provides-comparison

Section: [5.7.1](../05-expressions.md#571-operator-functions), rule 1, and [7.10](../07-declarations.md#710-enum-classes).

```kotlin
enum class Size { S, M, L }

fun <T : Comparable<T>> less(a: T, b: T): Boolean = a < b

fun main() {
    println("apple" < "banana")        // prints: true
    println(Size.S < Size.L)           // prints: true
    println(less(Size.L, Size.M))      // prints: false
}
```

### string-concatenation

Section: [5.7.2](../05-expressions.md#572-string-concatenation).

```kotlin
data class P(val x: Int)

fun main() {
    val n: Int? = null
    println("a" + 1)                   // prints: a1
    println("a" + n)                   // prints: anull
    println("a" + 'c' + 2.5)           // prints: ac2.5
    println("p=" + P(1))               // prints: p=P(x=1)
}
```

### concatenation-needs-a-string-on-the-left

Section: [5.7.2](../05-expressions.md#572-string-concatenation).

```kotlin
fun f() {
    val a = 1 + "a"                    // error
    val b = 'c' + "a"                  // error
}
```

### increment-values

Section: [5.7.3](../05-expressions.md#573-increment-and-decrement).

```kotlin
fun main() {
    var a = 5
    val b = a++
    println(b)                         // prints: 5
    println(a)                         // prints: 6
    val c = ++a
    println(c)                         // prints: 7
    val d = a--
    println(d)                         // prints: 7
    println(--a)                       // prints: 5
    var s: Int32 = 1
    val t: Int32 = s++                 // the type is that of s
    println(t)                         // prints: 1
}
```

### increment-evaluates-the-parts-once

Section: [5.7.3](../05-expressions.md#573-increment-and-decrement).

```kotlin
fun idx(): Int {
    println("idx")                     // prints: idx
    return 1
}

fun main() {
    val xs = Array<Int>(3)
    xs[idx()]++
    println(xs[1])                     // prints: 1
}
```

### increment-with-an-operator-function

Section: [5.7.3](../05-expressions.md#573-increment-and-decrement).

```kotlin
class Counter(val n: Int) {
    operator fun inc(): Counter = Counter(n + 1)
}

fun main() {
    var c = Counter(0)
    c++
    val old = c++
    println(old.n)                     // prints: 1
    println(c.n)                       // prints: 2
}
```

### increment-errors

Section: [5.7.3](../05-expressions.md#573-increment-and-decrement), and [6.4.1](../06-statements.md#641-targets).

```kotlin
class User(var count: Int)

fun get(): Int = 1

fun f(u: User?, xs: Array<Int>, i: User?) {
    val a = 1
    a++                                // error: a is a val
    get()++                            // error: a call cannot be assigned
    u?.count++                         // error: the target is a safe call
    xs[i?.count ?: 0]++                // OK
}
```

### ranges-of-fixed-width-types-are-int

Section: [5.7.4](../05-expressions.md#574-ranges).

```kotlin
fun f(n: Int32) {
    for i in 0 ..< n {
        val a: Int = i                 // OK
        val b: Int32 = i               // error: i is an Int
    }
}
```

### ranges

Section: [5.7.4](../05-expressions.md#574-ranges).

```kotlin
fun main() {
    var s = ""
    for i in 1 .. 3 {
        s += "$i"
    }
    for i in 1 ..< 3 {
        s += "-$i"
    }
    for i in 3 .. 1 {
        s += "never"
    }
    for c in 'a' .. 'c' {
        s += c
    }
    println(s)                         // prints: 123-1-2abc
}
```

### logical-operators

Section: [5.7.5](../05-expressions.md#575-logical-operators).

```kotlin
class Flag(val on: Boolean) {
    operator fun not(): Flag = Flag(!on)
}

fun main() {
    println((!Flag(true)).on)          // prints: false
    println(!true || true)             // prints: true
}
```

### logical-operator-errors

Section: [5.7.5](../05-expressions.md#575-logical-operators).

```kotlin
fun f(n: Int, s: String) {
    val a = n && true                  // error
    val b = !s                         // error: String has no not()
}
```

## 5.8 Equality

### equality-uses-equals

Section: [5.8.1](../05-expressions.md#581--and-).

```kotlin
data class P(val x: Int)

class Loose(val x: Int) {
    override fun equals(other: Any?): Boolean = other is Loose
}

fun none(): P? = null

fun main() {
    println(P(1) == P(1))              // prints: true
    println(P(1) != P(2))              // prints: true
    println(Loose(1) == Loose(2))      // prints: true
    val n = none()
    println(n == P(1))                 // prints: false
    println(n == null)                 // prints: true
}
```

### equality-evaluates-both-operands

Section: [5.8.1](../05-expressions.md#581--and-), and [5.1.1](../05-expressions.md#511-order-of-evaluation).

```kotlin
fun f(n: Int): String {
    println(n)                         // prints: 1 | 2
    return "x"
}

fun main() {
    println(f(1) == f(2))              // prints: true
}
```

### disjoint-types

Section: [5.8.1](../05-expressions.md#581--and-).

```kotlin
class A
class B
open class C
interface I

fun f(a: A, b: B, c: C, i: I, s: String?) {
    val x = a == b                     // error: disjoint classes
    val y = a == i                     // error: A is final and does not implement I
    val z = c == i                     // OK: a subclass of C could implement I
    val w = "a" == 1                   // error
    val v = s == null                  // OK
    val u = a == null                  // OK, with a warning: a is not nullable
}
```

### disjoint-type-parameters

Section: [5.8.1](../05-expressions.md#581--and-).

```kotlin
class A
class B

fun <T : A> f(t: T, b: B, a: A) {
    val x = t == b                     // error: the bound A is disjoint from B
    val y = t == a                     // OK
}
```

### identity

Section: [5.8.2](../05-expressions.md#582--and-).

```kotlin
data class P(val x: Int)

fun main() {
    val a = P(1)
    val b = P(1)
    println(a == b)                    // prints: true
    println(a === b)                   // prints: false
    println(a === a)                   // prints: true
    println(a !== b)                   // prints: true
}
```

### identity-of-primitives

Section: [5.8.2](../05-expressions.md#582--and-).

```kotlin
fun f(n: Int, m: Int?, c: Char) {
    val a = n === n                    // error: a primitive type
    val b = m === 1                    // error
    val d = m === null                 // OK
    val e = c === 'a'                  // error
}
```

## 5.9 Type tests and casts

### type-tests

Section: [5.9.1](../05-expressions.md#591-is-and-is), and [3.11.1](../03-types.md#3111-type-tests).

```kotlin
fun none(): Any? = null

fun main() {
    val x: Any = "s"
    println(x is String)               // prints: true
    println(x !is String)              // prints: false
    println(x is Int)                  // prints: false
    val n = none()
    println(n is String)               // prints: false
    println(n is String?)              // prints: true
    val xs: Any = listOf(1)
    println(xs is List<*>)             // prints: true
    val a: Any = Array<Int>(1)
    println(a is Array<Int>)           // prints: true
    println(a is Array<*>)             // prints: true
}
```

### untestable-types

Section: [5.9.1](../05-expressions.md#591-is-and-is), and [3.11.1](../03-types.md#3111-type-tests).

```kotlin
fun <T> isT(x: Any): Boolean = x is T          // error: T is not reified

fun f(x: Any) {
    val a = x is List<String>          // error
    val b = x is Array<String>         // error
    val c = x is Array<Int?>           // OK
}
```

### reified-type-test

Section: [5.9.1](../05-expressions.md#591-is-and-is), and [3.8](../03-types.md#38-type-parameters-and-generics).

```kotlin
inline fun <reified T> isA(x: Any): Boolean = x is T

fun main() {
    println(isA<String>("a"))          // prints: true
    println(isA<Int>("a"))             // prints: false
}
```

### casts

Section: [5.9.2](../05-expressions.md#592-as).

```kotlin
fun none(): Any? = null

fun main() {
    val x: Any = "s"
    val s = x as String
    println(s.length)                  // prints: 1
    val n = none()
    println(n as String?)              // prints: null
    val m = n as String                // panics: null is not a String
}
```

### cast-fails

Section: [5.9.2](../05-expressions.md#592-as).

```kotlin
fun main() {
    val x: Any = "s"
    val n = x as Int                   // panics
}
```

### unchecked-cast

Section: [5.9.2](../05-expressions.md#592-as). An implementation must warn about the cast to `List<String>`.

```kotlin
fun main() {
    val x: Any = listOf(1)
    val xs = x as List<String>         // only List is checked
    val ys = x as List<*>
    println(ys)                        // prints: [1]
}
```

### cast-between-disjoint-types

Section: [5.9.2](../05-expressions.md#592-as).

```kotlin
class A
class B

fun f(a: A, n: Int, s: String?) {
    val x = a as B                     // error: disjoint
    val y = n as Int32                 // error: use n.toInt32()
    val z = "a" as Int                 // error
    val w = null as String?            // OK
    val v = s as Int?                  // OK: both are nullable
}
```

### safe-cast

Section: [5.9.3](../05-expressions.md#593-as).

```kotlin
fun main() {
    val x: Any = "s"
    println(x as? String)              // prints: s
    println(x as? Int)                 // prints: null
}
```

### unchecked-safe-cast

Section: [5.9.3](../05-expressions.md#593-as).

```kotlin
class A
class B

fun f(x: Any, a: A) {
    val xs = x as? List<String>        // error: the test would be unchecked
    val ys = x as? List<*>             // OK
    val b = a as? B                    // error: disjoint
}
```
