# Cases for chapter 3: Types

These cases check the rules of [chapter 3](../03-types.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format.

## 3.1 Overview

### no-raw-types

Section: [3.1.2](../03-types.md#312-type-names).

```kotlin
val a: List = listOf(1)                // error: List alone is not a type
val b: Map<String> = mapOf()           // error: Map has two type parameters
val c: List<*> = listOf(1)             // OK
```

## 3.2 Built-in types

### int-is-64-bit

Section: [3.2.1](../03-types.md#321-numeric-types), rule 1.

```kotlin
fun main() {
    val n = 3_000_000_000
    println(n * 2)                     // prints: 6000000000
}
```

### no-numeric-subtyping

Section: [3.2.1](../03-types.md#321-numeric-types), rule 2. Widening converts a value, not a type ([4.3](../04-conversions.md#43-implicit-conversions)).

```kotlin
fun f(xs: List<Int32>, i: Int32) {
    val n: Int = i                     // OK: widened
    val ys: List<Int> = xs             // error: List<Int32> is not a List<Int>
}
```

### bigint-is-biginteger

Section: [3.2.1](../03-types.md#321-numeric-types), rule 3.

```kotlin
fun main() {
    val b: java.math.BigInteger = 123n
    val c: BigInt = b
    println(c + 1)                     // prints: 124
}
```

### boolean-is-not-numeric

Section: [3.2.2](../03-types.md#322-boolean).

```kotlin
val a: Int = true                      // error
fun f(n: Int) {
    if n { }                           // error: the condition is not a Boolean
}
```

### char-is-not-numeric

Section: [3.2.3](../03-types.md#323-char), and [4.4.3](../04-conversions.md#443-conversions-of-char).

```kotlin
val a: Int = 'a'                       // error: Char is not a numeric type
val b: Char = 97                       // error
val c: Int = 'a'.code                  // OK
```

### string-is-utf-16

Section: [3.2.3](../03-types.md#323-char), [3.2.4](../03-types.md#324-string).

```kotlin
fun main() {
    val s = "a\u{1F600}"
    println(s.length)                  // prints: 3
    val c: Char = s[0]
    println(c)                         // prints: a
}
```

### hashcode-is-int32

Section: [3.2.5](../03-types.md#325-any).

```kotlin
fun f(s: String) {
    val h: Int32 = s.hashCode()        // OK
    val n: Int = s.hashCode()          // OK: widened
    val c: Int32 = s.compareTo("a")    // OK: compareTo returns Int32
}
```

### object-members-not-in-any

Section: [3.2.5](../03-types.md#325-any). Access to `getClass` is specified in chapter 8.

```kotlin
fun f(x: Any) {
    val c = x.getClass()               // error: getClass is not a member of Any
    val s = x.toString()               // OK
}
```

### unit-through-a-type-parameter

Section: [3.2.6](../03-types.md#326-unit).

```kotlin
interface Producer<T> {
    fun get(): T
}

class Silent : Producer<Unit> {
    override fun get() { }             // the return type is Unit
}

fun main() {
    val p: Producer<Unit> = Silent()
    println(p.get() == Unit)           // prints: true
}
```

### nothing-is-a-subtype-of-every-type

Section: [3.2.7](../03-types.md#327-nothing).

```kotlin
fun fail(message: String): Nothing = panic(message)

fun parse(s: String): Int {
    val n: Int = if s == "one" { 1 } else { fail("bad: $s") }
    return n
}

fun main() {
    println(parse("one"))              // prints: 1
    parse("two")                       // panics
}
```

### supertypes-of-built-in-types

Section: [3.2.8](../03-types.md#328-supertypes-of-the-built-in-types). The values are boxed, and widening does not apply ([4.3](../04-conversions.md#43-implicit-conversions), rule 4).

```kotlin
val a: Number = 1                      // OK: an Int
val b: Comparable<Int> = 1             // OK
val c: CharSequence = "a"              // OK
val d: Comparable<Char> = 'a'          // OK
val e: Comparable<String> = 1          // error
val f: Number = 'a'                    // error: Char is not a Number
val g: Number = true                   // error
```

### built-in-types-are-final

Section: [3.2.8](../03-types.md#328-supertypes-of-the-built-in-types).

```kotlin
class Big : BigInt("1")                // error: BigInt is treated as final
```

## 3.3 Nullable types

### null-safety-basics

Section: [3.3](../03-types.md#33-nullable-types), rules 2 and 4.

```kotlin
fun f(b: String?) {
    val a: String = null               // error: null is not a String
    val n = b.length                   // error: b may be null
    val m = b?.length ?: 0             // OK
}
```

### nullable-of-nullable

Section: [3.3](../03-types.md#33-nullable-types), rule 1. `T??` is not in the grammar ([2.5](../02-syntax.md#25-types)), but the same type arises through parentheses and substitution.

```kotlin
fun <T> orNull(x: T): T? = x

fun main() {
    val a: (String?)? = null           // OK: the type String?
    val b: String? = a                 // OK: the same type
    val c: String? = orNull<String?>("x")   // OK: T? is String?
    println(c)                         // prints: x
}
```

### member-of-nullable-type

Section: [3.3](../03-types.md#33-nullable-types), rule 4.

```kotlin
fun String?.lengthOrZero(): Int = this?.length ?: 0

fun main() {
    val s: String? = null
    println(s.lengthOrZero())          // prints: 0
}
```

### type-parameter-neither-nullable-nor-non-null

Section: [3.3](../03-types.md#33-nullable-types).

```kotlin
fun <T> f(x: T) {
    val y: T = null                    // error: T may be non-null
    val z: T? = null                   // OK
    val a: Any = x                     // error: x may be null
    val b: Any? = x                    // OK
}

fun <T : Comparable<T>?> g(x: T, y: T) {
    val c = x.compareTo(y)             // error: x may be null
}

fun <T : Any> h(x: T) {
    val a: Any = x                     // OK: T is non-null
    val z: T = null                    // error
}
```

### non-null-part-of-a-type-parameter

Section: [3.3](../03-types.md#33-nullable-types), [3.10](../03-types.md#310-intersection-types), and [5.10](../05-expressions.md#510-smart-casts).

```kotlin
fun <T> describe(x: T): String {
    if x != null {
        val a: Any = x                 // OK: x is a T & Any
        return a.toString()
    }
    return "none"
}

fun main() {
    println(describe(1))               // prints: 1
    println(describe<String?>(null))   // prints: none
}
```

### nothing-nullable-is-the-type-of-null

Section: [3.2.7](../03-types.md#327-nothing), and [3.3](../03-types.md#33-nullable-types).

```kotlin
fun main() {
    var n = null                       // Nothing?
    n = null                           // OK
    n = "a"                            // error: a String is not a Nothing?
}
```

## 3.4 Array types

### array-creation-and-zero-values

Section: [3.4.4](../03-types.md#344-creation), and [3.9](../03-types.md#39-zero-values).

```kotlin
fun main() {
    val a = Array<Int>(3)
    val b = Array<String>(2)
    val c = Array<Int?>(2)
    val d = Array<Int>(3) { i -> i * i }
    println(a[2])                      // prints: 0
    println(b[1].length)               // prints: 0
    println(c[0])                      // prints: null
    println(d[2])                      // prints: 4
}
```

### more-zero-values

Section: [3.9](../03-types.md#39-zero-values).

```kotlin
fun main() {
    println(Array<Double>(1)[0])       // prints: 0.0
    println(Array<Boolean>(1)[0])      // prints: false
    println(Array<BigInt>(1)[0])       // prints: 0
    println(Array<Char>(1)[0] == '\u0000')   // prints: true
}
```

### array-of-type-without-zero-value

Section: [3.4.4](../03-types.md#344-creation), and [3.9](../03-types.md#39-zero-values), rule 1.

```kotlin
class Point(val x: Int, val y: Int)

val a = Array<Point>(3)                         // error: Point has no zero value
val b = Array<Point?>(3)                        // OK: the elements are null
val c = Array<Point>(3) { i -> Point(i, i) }    // OK
val d = Array<Any>(1)                           // error
val e = Array<Nothing?>(1)                      // error: 3.4.1

inline fun <reified T> make(n: Int): Array<T> = Array<T>(n)     // error: T has no zero value
inline fun <reified T> makeNull(n: Int): Array<T?> = Array<T?>(n)   // OK
```

### array-size

Section: [3.4.4](../03-types.md#344-creation).

```kotlin
fun main() {
    val a = Array<Int>(0)              // OK
    val n = -1
    val b = Array<Int>(n)              // panics
}
```

### array-size-too-large

Section: [3.4.4](../03-types.md#344-creation).

```kotlin
fun main() {
    val n = 3_000_000_000
    val a = Array<Int>(n)              // panics: n is greater than 2^31 - 1
}
```

### array-creation-needs-reified

Section: [3.4.4](../03-types.md#344-creation).

```kotlin
fun <T> f(n: Int, x: T): Array<T> = Array<T>(n) { x }        // error: T is not reified
inline fun <reified T> g(n: Int, x: T): Array<T> = Array<T>(n) { x }   // OK
fun <T> h(n: Int): Array<List<T>> = Array<List<T>>(n) { listOf() }    // OK
```

### no-specialized-array-types

Section: [3.4](../03-types.md#34-array-types).

```kotlin
val a = IntArray(3)                    // error: there is no IntArray
val b: IntArray = Array<Int>(3)        // error
```

### array-invariance

Section: [3.4.2](../03-types.md#342-subtyping-of-arrays).

```kotlin
fun f(s: Array<String>) {
    val a: Array<Any> = s              // error: arrays are invariant
    val b: Array<out Any> = s          // OK
    val c: Array<*> = s                // OK
    val d: Any = s                     // OK
}
```

### primitive-arrays-and-projections

Section: [3.4.2](../03-types.md#342-subtyping-of-arrays), rules 1 and 2.

```kotlin
fun f(xs: Array<Int>) {
    val a: Array<out Any> = xs         // error: rule 1
    val b: Array<*> = xs               // error: rule 1
    val c: Any = xs                    // OK
    val d: Array<out Int> = xs         // error: rule 2
}
```

### array-representation

Section: [3.4.1](../03-types.md#341-representation). `Int::class` is `java.lang.Long` ([5.14.7](../05-expressions.md#5147-class-literals)).

```kotlin
fun main() {
    println(Array<Int>::class.getName())             // prints: [J
    println(Array<Int?>::class.getName())            // prints: [Ljava.lang.Long;
    println(Array<Int32>::class.getName())           // prints: [I
    println(Array<Array<Int>>::class.getName())      // prints: [[J
    println(Array<String>::class.getName())          // prints: [Ljava.lang.String;
}
```

### generic-arrays-and-non-inline-functions

Section: [3.4.3](../03-types.md#343-arrays-and-type-parameters), rules 1 and 3.

```kotlin
inline fun <T> Array<T>.swap(i: Int, j: Int) {
    val t = this[i]
    this[i] = this[j]
    this[j] = t
}
fun <T> first(a: Array<T>): T = a[0]

fun main() {
    val xs = Array<Int>(2) { i -> i }
    xs.swap(0, 1)                      // OK: swap is inline
    println(xs[0])                     // prints: 1
    println(first(Array<String>(1) { "s" }))     // prints: s
    println(first(Array<Array<Int>>(1) { Array<Int>(3) }).size)   // prints: 3
}
```

### generic-array-of-primitive-to-non-inline-function

Section: [3.4.3](../03-types.md#343-arrays-and-type-parameters), rule 1.

```kotlin
fun <T> first(a: Array<T>): T = a[0]

fun f(xs: Array<Int>, ys: Array<Int?>) {
    val a = first(xs)                  // error: T = Int, and first is not inline
    val b = first(ys)                  // OK: T = Int?, and Array<Int?> holds references
}
```

### not-possibly-primitive

Section: [3.4.3](../03-types.md#343-arrays-and-type-parameters), and [3.1.1](../03-types.md#311-primitive-and-reference-types).

```kotlin
fun <T : CharSequence> firstOf(a: Array<T>): T = a[0]      // OK: T is not possibly primitive

fun main() {
    println(firstOf(Array<String>(1) { "x" }))          // prints: x
}
```

### generic-arrays-in-classes

Section: [3.4.3](../03-types.md#343-arrays-and-type-parameters), rules 2 and 5.

```kotlin
interface Source<T> {
    fun toArray(): Array<T>
    fun one(): T
}
class Names : Source<String> {
    override fun toArray(): Array<String> = Array<String>(3)   // OK
    override fun one(): String = "a"
}
class Numbers : Source<Int> {
    override fun toArray(): Array<Int> = Array<Int>(3)         // error: rule 2
    override fun one(): Int = 1
}

fun use(s: Source<Int>) {
    println(s.one())                   // OK: one does not mention Array<T>
    val a = s.toArray()                // error: rule 2
}

interface Sink<A> { fun put(a: A) }
interface ArraySink<T> : Sink<Array<T>>
fun f(s: ArraySink<Int>) { }           // error: rule 5
fun g(s: ArraySink<String>) { }        // OK
```

### generic-arrays-inside-inline-functions

Section: [3.4.3](../03-types.md#343-arrays-and-type-parameters), rule 4.

```kotlin
fun <U> count(a: Array<U>): Int = 0
inline fun <U> countOut(a: Array<out U>): Int = 0

inline fun <T> f(a: Array<T>) {
    val b: Array<out T> = a            // OK
    val c: Array<in T> = a             // OK
    val n = countOut(a)                // OK: U = T, and countOut is inline
    val m = count(a)                   // error: count is not inline
    val d: Array<*> = a                // error
}
```

### vararg-of-a-type-parameter

Section: [3.4.5](../03-types.md#345-vararg-parameters).

```kotlin
fun <T> countAll(vararg xs: T): Int = xs.size
inline fun <T> countInline(vararg xs: T): Int = xs.size

fun main() {
    println(countAll("a", "b"))        // prints: 2
    println(countInline(1, 2, 3))      // prints: 3
}
```

### vararg-of-primitives-to-non-inline-function

Section: [3.4.5](../03-types.md#345-vararg-parameters).

```kotlin
fun <T> countAll(vararg xs: T): Int = xs.size

val n = countAll(1, 2)                 // error: T = Int, and countAll is not inline
```

### array-member-size

Section: [3.4.6](../03-types.md#346-the-number-of-elements).

```kotlin
fun main() {
    val xs = Array<Int>(3)
    var n = xs.size
    n = n * 3_000_000_000              // OK: n is an Int, not an Int32
    println(n)                         // prints: 9000000000
    println(Array<String>(0).size)     // prints: 0
}
```

### array-member-size-is-a-val

Section: [3.4.6](../03-types.md#346-the-number-of-elements).

```kotlin
fun f(xs: Array<Int>) {
    xs.size = 3                        // error
    xs.size += 1                       // error
}
```

## 3.5 Class and interface types

### type-arguments-and-bounds

Section: [3.5](../03-types.md#35-class-and-interface-types), and [3.8.1](../03-types.md#381-type-parameters-and-bounds), rule 1.

```kotlin
class Box<T : Number>(val x: T)

fun f(a: Box<Int>, b: Box<*>, c: Box<out Number>) { }        // OK
fun g(a: Box<String>) { }              // error: String is not a Number
fun h(a: Box<out String>) { }          // error: the projection must satisfy the bound too
fun k(a: Box<Int?>) { }                // error: Int? is not a Number
```

### nested-class-and-outer-type-parameters

Section: [3.5](../03-types.md#35-class-and-interface-types).

```kotlin
class Outer<T> {
    class Inner {
        fun f(x: T) { }                // error: T is not visible in Inner
    }
    class Generic<U> {
        fun f(x: U) { }                // OK
    }
}
```

## 3.6 Function types

### function-type-subtyping

Section: [3.6](../03-types.md#36-function-types), rules 1 and 2.

```kotlin
fun f(p: (Any) -> String) {
    val q: (String) -> Any = p         // OK: parameters are contravariant, results covariant
    val r: (Any) -> Any = q            // error
    val s: (x: Any) -> String = p      // OK: the names are documentation
    val t: (Any, Any) -> String = p    // error: different numbers of parameters
    val u: Any = p                     // OK: rule 4
}
```

### function-type-with-receiver

Section: [3.6](../03-types.md#36-function-types), rule 3, and [5.5.2](../05-expressions.md#552-candidates).

```kotlin
fun main() {
    val e: String.(Int) -> Char = { i -> this[i] }
    val g: (String, Int) -> Char = e   // OK
    val h: String.(Int) -> Char = g    // OK
    println("abc".e(1))                // prints: b
    println(e("abc", 2))               // prints: c
    println(g("abc", 0))               // prints: a
    println(h("abc", 0))               // prints: a
}
```

### function-type-without-receiver

Section: [3.6](../03-types.md#36-function-types), rule 3, and [5.5.2](../05-expressions.md#552-candidates).

```kotlin
fun f(g: (String, Int) -> Char) {
    val c = "abc".g(0)                 // error: g has no receiver
}
```

### function-type-return-type-required

Section: [3.6](../03-types.md#36-function-types).

```kotlin
val f: (Int) -> = { it }               // error: the return type must be written
val g: () -> Unit = { }                // OK
```

### receiver-and-plain-types-have-the-same-signature

Section: [3.11](../03-types.md#311-erasure-and-runtime-types), and [7.2.5](../07-declarations.md#725-conflicting-declarations), rule 4.

```kotlin
fun call(f: (String) -> Int) { }
fun call(f: String.() -> Int) { }      // error: the same JVM signature
```

## 3.7 `Result`

### result-variance-and-exhaustiveness

Section: [3.7](../03-types.md#37-result), rules 1 and 2, [3.8.5](../03-types.md#385-omitted-type-arguments), and [5.12.2](../05-expressions.md#5122-exhaustiveness).

```kotlin
fun parse(s: String): Result<Int, String> =
    if s == "1" { Ok(1) } else { Err("bad: $s") }

fun show(r: Result<Int, String>): String = when r {
    is Ok -> "ok ${r.value}"
    is Err -> "err ${r.error}"
}

fun main() {
    val o: Ok<Int> = Ok(1)
    val r: Result<Int, String> = o    // OK: rule 1
    println(show(r))                   // prints: ok 1
    println(show(parse("x")))          // prints: err bad: x
}
```

### result-with-nullable-value

Section: [3.7](../03-types.md#37-result), rule 3.

```kotlin
fun find(): Result<String?, String> = Ok(null)

fun main() {
    val r = find()
    if r is Ok {
        println(r.value)               // prints: null
    }
}
```

### nullable-result

Section: [3.7](../03-types.md#37-result), rule 4. The operators `?` and `?.` on `Result` are specified in chapter 9.

```kotlin
fun f(): Result<Int, String>? = null

fun main() {
    val r = f()
    println(r == null)                 // prints: true
}
```

### result-types

Section: [3.7](../03-types.md#37-result), rule 5, and [6.3.2](../06-statements.md#632-unused-results).

```kotlin
fun one(): Ok<Int> = Ok(1)
fun maybe(): Result<Int, String>? = null
fun <R : Result<Int, String>> twice(f: () -> R) {
    f()                                // error: R is a Result type
}

fun main() {
    one()                              // error: Ok<Int> is a Result type
    maybe()                            // error: the nullable form of a Result type
}
```

## 3.8 Type parameters and generics

### upper-bounds

Section: [3.8.1](../03-types.md#381-type-parameters-and-bounds), rules 1 and 4.

```kotlin
fun <T : Comparable<T>> larger(a: T, b: T): T = if a > b { a } else { b }
fun <T> id(x: T): T = x
fun <T : Any> nonNull(x: T): T = x

fun main() {
    println(larger(1, 2))              // prints: 2
    println(larger("b", "a"))          // prints: b
    println(id(null))                  // prints: null
}
```

### upper-bounds-not-satisfied

Section: [3.8.1](../03-types.md#381-type-parameters-and-bounds), rules 1 and 4.

```kotlin
fun <T : Comparable<T>> larger(a: T, b: T): T = if a > b { a } else { b }
fun <T : Any> nonNull(x: T): T = x

val a = nonNull(null)                  // error: T must be non-null
val b = larger(listOf(1), listOf(2))   // error: List<Int> is not Comparable
```

### bounds-in-where

Section: [3.8.1](../03-types.md#381-type-parameters-and-bounds), and [2.4.1](../02-syntax.md#241-functions).

```kotlin
interface Named { fun name(): String }

fun <T> best(a: T, b: T): String where T : Comparable<T>, T : Named =
    if a > b { a.name() } else { b.name() }     // OK: T has the members of both bounds
```

### invalid-bounds

Section: [3.8.1](../03-types.md#381-type-parameters-and-bounds), rules 2 and 3.

```kotlin
open class A
open class B

fun <T : T> f() { }                    // error: T is its own bound
fun <T : U, U : T> g() { }             // error: through U
fun <T> h() where T : A, T : B { }     // error: two classes
fun <T, U> k() where T : U, T : Comparable<T> { }   // error: a type parameter must be the only bound
fun <T : Comparable<T>> m() { }        // OK: the bound may refer to T
```

### variance-positions

Section: [3.8.2](../03-types.md#382-declaration-site-variance).

```kotlin
interface Source<out T> {
    fun next(): T                      // OK
    fun each(f: (T) -> Unit)           // OK: two reversals
}
interface Bad<out T> {
    fun put(x: T)                      // error: an in position
    fun reader(): (T) -> Unit          // error: an in position
    fun <U : T> put2(x: U)             // error: a bound is an in position
}
interface Consumer<in T> {
    fun put(x: T)                      // OK
    fun get(): T                       // error: an out position
}
interface Both<out T> : Consumer<T>    // error: a supertype is an out position
```

### variance-of-properties

Section: [3.8.2](../03-types.md#382-declaration-site-variance).

```kotlin
class A<out T>(x: T)                   // OK: constructor parameters are not checked
class B<out T>(val x: T)               // OK
class C<out T>(var x: T)               // error: var is both positions
class D<in T>(val x: T)                // error
```

### variance-of-private-members

Section: [3.8.2](../03-types.md#382-declaration-site-variance).

```kotlin
class Cell<out T>(private var value: T) {
    fun get(): T = value                                      // OK
    fun sameAs(other: Cell<*>): Boolean = other.value == value    // error: only through this
}
```

### no-variance-on-functions

Section: [3.8.2](../03-types.md#382-declaration-site-variance).

```kotlin
fun <out T> f(x: T) { }                // error
```

### projections-out

Section: [3.8.3](../03-types.md#383-projections).

```kotlin
fun f(xs: MutableList<out Number>) {
    val n: Number = xs[0]              // OK
    xs.add(1)                          // error: only Nothing is accepted
}

fun main() {
    val xs: MutableList<Int> = mutableListOf(1, 2)
    f(xs)                              // OK
}
```

### projections-in-and-star

Section: [3.8.3](../03-types.md#383-projections).

```kotlin
fun f(xs: MutableList<in Int>, ys: MutableList<*>) {
    xs.add(1)                          // OK
    val a: Any? = xs[0]                // OK
    val b: Int = xs[0]                 // error: the element is an Any?
    val c: Any? = ys[0]                // OK
    ys.add(1)                          // error
}
```

### projection-not-copied-into-parameter

Section: [3.8.3](../03-types.md#383-projections), rules 2 and 3.

```kotlin
class Writer<T>(val value: T) {
    fun writeTo(dst: MutableList<T>) { dst.add(value) }
    fun toList(): MutableList<T> = mutableListOf(value)
}

fun f(w: Writer<out Any>, xs: MutableList<Int>) {
    val v: Any = w.value               // OK
    val l: MutableList<out Any> = w.toList()     // OK
    val m: MutableList<Any> = w.toList()         // error
    w.writeTo(xs)                      // error: the parameter type is MutableList<K>
}
```

### projection-against-declared-variance

Section: [3.8.3](../03-types.md#383-projections).

```kotlin
fun f(a: Comparable<out Int>) { }      // error: Comparable is declared with "in"
fun g(a: List<in Int>) { }             // error: List is declared with "out"
fun h(a: List<out Int>) { }            // OK: repeats the declared variance (warning)
```

### reified

Section: [3.8.4](../03-types.md#384-reified-type-parameters).

```kotlin
inline fun <reified T> isA(x: Any?): Boolean = x is T

fun main() {
    println(isA<String>("a"))          // prints: true
    println(isA<Int>("a"))             // prints: false
    println(isA<String?>(null))        // prints: true
}
```

### reified-only-on-inline-functions

Section: [3.8.4](../03-types.md#384-reified-type-parameters).

```kotlin
fun <reified T> f(x: Any): Boolean = x is T    // error: f is not inline
class C<reified T>                     // error
fun <T> g(x: Any): Boolean = x is T    // error: T is not testable
```

### reified-type-arguments

Section: [3.8.4](../03-types.md#384-reified-type-parameters).

```kotlin
inline fun <reified T> isA(x: Any?): Boolean = x is T
inline fun <reified T> one(x: T): Array<T> = Array<T>(1) { x }

fun <T> g(x: Any): Boolean = isA<T>(x)     // error: T is not reified

fun main() {
    val names: List<String> = listOf("a")
    val a = one(names)                 // OK: T = List<String>, used only to create an array
    val b = isA<List<String>>(names)   // error: T must be testable
    val c = isA<Nothing>(1)            // error
    val d = isA<List<*>>(names)        // OK
}
```

### primitive-substitution-without-reified

Section: [3.8.4](../03-types.md#384-reified-type-parameters), and [3.4.3](../03-types.md#343-arrays-and-type-parameters), rule 3.

```kotlin
inline fun <T> firstOf(a: Array<T>): T = a[0]

fun main() {
    println(firstOf(Array<Int>(1) { 7 }))      // prints: 7
}
```

### omitted-type-arguments

Section: [3.8.5](../03-types.md#385-omitted-type-arguments).

```kotlin
fun f(r: Result<Int, String>, c: Collection<String>, x: Any) {
    if r is Err {
        val e: String = r.error        // r is an Err<String>
    }
    if c is List {
        val s: String = c[0]           // c is a List<String>
    }
    if x is List { }                   // error: the type argument is not determined
    if x is List<*> { }                // OK
}
```

## 3.10 Intersection types

### inferred-intersection

Section: [3.10](../03-types.md#310-intersection-types), and [3.13](../03-types.md#313-common-supertype).

```kotlin
fun f(c: Boolean) {
    val v = if c { 1 } else { 2.0 }    // OK: Number & Comparable<*>, with a warning
    val n: Number = v                  // OK
}

fun g(c: Boolean) = if c { 1 } else { 2.0 }      // error: write the return type
val top = if true { 1 } else { 2.0 }             // error: write the type
```

### intersection-from-smart-cast

Section: [3.10](../03-types.md#310-intersection-types), and [5.10.1](../05-expressions.md#5101-principle).

```kotlin
interface Named { fun name(): String }
interface Aged { fun age(): Int }

fun show(x: Named) {
    if x is Aged {
        println("${x.name()} ${x.age()}")    // OK: x is a Named & Aged
    }
}
```

## 3.11 Erasure and runtime types

### same-signature-after-erasure

Section: [3.11](../03-types.md#311-erasure-and-runtime-types), and [7.2](../07-declarations.md#72-scope-and-name-resolution).

```kotlin
fun f(xs: List<Int>) { }
fun f(xs: List<String>) { }            // error: the same JVM signature
```

### array-type-tests

Section: [3.11.1](../03-types.md#3111-type-tests).

```kotlin
fun main() {
    val x: Any = Array<String?>(1)
    println(x is Array<out String?>)   // prints: true
    println(x is Array<*>)             // prints: true
    println(x is Array<Int>)           // prints: false
    val y: Any = Array<Int>(1)
    println(y is Array<*>)             // prints: false
    println(y is Array<Int>)           // prints: true
}
```

### untestable-array-types

Section: [3.11.1](../03-types.md#3111-type-tests).

```kotlin
fun f(x: Any, a: Array<String>?) {
    if x is Array<String> { }          // error: not testable
    if x is Array<String?> { }         // error: it could be an Array<String>
    if a is Array<String> { }          // OK: follows from the static type
}
```

### generic-type-tests

Section: [3.11.1](../03-types.md#3111-type-tests).

```kotlin
fun f(x: Any, c: Collection<String>) {
    if x is List<String> { }           // error: not testable
    if c is List<String> { }           // OK: String follows from the static type
}
```

### boxed-values-keep-their-type

Section: [3.11.2](../03-types.md#3112-boxed-values).

```kotlin
fun main() {
    val x: Any = 1
    val i: Int32 = 1
    val y: Any = i
    println(x is Int)                  // prints: true
    println(x is Int32)                // prints: false
    println(y is Int32)                // prints: true
    println(x == y)                    // prints: false
}
```

## 3.12 Subtyping

### subtyping-of-generic-types

Section: [3.12](../03-types.md#312-subtyping).

```kotlin
class AnyOrder : Comparable<Any> {
    override fun compareTo(other: Any): Int32 = 0
}

fun f(s: List<String>, m: MutableList<String>) {
    val a: List<Any> = s               // OK: List is covariant
    val b: MutableList<Any> = m        // error: MutableList is invariant
    val c: MutableList<out Any> = m    // OK
    val d: Comparable<String> = AnyOrder()   // OK: Comparable is contravariant
    val e: List<Any?> = s              // OK
}
```

### subtyping-and-null

Section: [3.12](../03-types.md#312-subtyping), rules 3 and 4.

```kotlin
fun f(s: String?, t: List<String>) {
    val a: Any? = s                    // OK
    val b: Any = s                     // error: s may be null
    val c: List<String>? = t           // OK
    val d: List<String?>? = t          // OK
}
```

## 3.13 Common supertype

### common-supertype-basics

Section: [3.13](../03-types.md#313-common-supertype).

```kotlin
fun f(c: Boolean) {
    val a = if c { 1 } else { null }
    val a1: Int? = a                   // OK
    val a2: Int = a                    // error: a is an Int?
    val b = if c { Ok(1) } else { Err("x") }
    val b1: Result<Int, String> = b    // OK
    val e = if c { 1 } else { "x" }
    val e1: Comparable<*> = e          // OK
    val g = if c { Array<Int>(1) } else { Array<String>(1) }
    val g1: Array<*> = g               // error: g is an Any
}
```

### common-supertype-int32-and-int

Section: [3.13](../03-types.md#313-common-supertype), step 2, and [4.3](../04-conversions.md#43-implicit-conversions).

```kotlin
fun f(c: Boolean, i: Int32, j: Int32?) {
    val a = if c { i } else { 2 }
    val a1: Int = a                    // OK: the Int32 is widened
    val b = if c { i } else { null }
    val b1: Int32? = b                 // OK: no Int occurs, so nothing is widened
    val d = if c { j } else { 2 }
    val d1: Int? = d                   // error: step 2 does not apply to Int32?
    val e = if c { Ok(i) } else { Ok(2) }
    val e1: Ok<Int> = e                // error: no widening inside Ok
}
```

### common-supertype-with-type-parameter

Section: [3.13](../03-types.md#313-common-supertype), step 5.

```kotlin
fun <T> f(c: Boolean, x: T) {
    val v = if c { x } else { "s" }
    val a: Any? = v                    // OK
    val b: Any = v                     // error: v is an Any?
}
```

### common-supertype-of-receiver-types

Section: [3.13](../03-types.md#313-common-supertype), step 4.

```kotlin
fun f(c: Boolean, p: String.() -> Int, q: (String) -> Int) {
    val r = if c { p } else { q }      // (String) -> Int
    val a = r("abc")                   // OK
    val b = "abc".r()                  // error: r has no receiver
}
```

### elvis-with-nothing

Section: [3.13](../03-types.md#313-common-supertype), step 1.

```kotlin
fun f(x: String?): Int {
    val s = x ?: return 0              // String
    return s.length
}
```

## 3.14 Omitted types in declarations

### inferred-types

Section: [3.14](../03-types.md#314-omitted-types-in-declarations).

```kotlin
fun twice(x: Int) = x * 2              // Int
fun nothing() { }                      // Unit

fun main() {
    val n = 10                         // Int
    val m: Int = twice(n)              // OK
    val u: Unit = nothing()            // OK
    println(m)                         // prints: 20
}
```

### types-that-must-be-written

Section: [3.14](../03-types.md#314-omitted-types-in-declarations), rules 1 to 4.

```kotlin
fun a(x) = x                           // error: parameter types must be written
fun b(x: Int) { return x }             // error: the return type is Unit
fun fact(n: Int) = if n <= 1 { 1 } else { n * fact(n - 1) }   // error: write the return type
val c = { x -> x }                     // error: no expected function type
val d = { x: Int -> x }                // OK: (Int) -> Int
fun fact2(n: Int): Int = if n <= 1 { 1 } else { n * fact2(n - 1) }   // OK
```

### type-that-cannot-be-inferred

Section: [3.14](../03-types.md#314-omitted-types-in-declarations), rule 5.

```kotlin
fun <T> empty(): List<T> = listOf()

fun main() {
    val a = empty()                    // error: T cannot be inferred
    val b: List<String> = empty()      // OK
    val c = empty<String>()            // OK
}
```
