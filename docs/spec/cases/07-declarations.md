# Cases for chapter 7: Declarations

These cases check the rules of [chapter 7](../07-declarations.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format.

Each case is one source file in one module. Rules that need several files or modules, such as the default package, `internal` across modules, and the order of initialization between files, are therefore not checked here. No case depends on the rules that chapters 8 and 9 are to specify, except that some cases import Java classes and use them as types, without using their members, and some cases apply the Java annotations `java.lang.Deprecated` and `java.lang.SuppressWarnings`.

## 7.1 Modules, packages, and files

### statement-at-the-top-level

Section: [7.1.3](../07-declarations.md#713-top-level-declarations).

```kotlin
val x = 1
println(x)                             // error: a statement at the top level
```

### declarations-of-a-package

Section: [7.1.2](../07-declarations.md#712-packages). A top-level declaration can be named with the name of its package.

```kotlin
package demo.util

fun twice(x: Int): Int = x * 2

fun main() {
    println(demo.util.twice(4))        // prints: 8
}
```

## 7.2 Scope and name resolution

### scope-of-primary-constructor-parameters

Section: [7.2.1](../07-declarations.md#721-scopes). A parameter without `val` or `var` can be used in the initializers and the `init` blocks.

```kotlin
class Pair2(a: Int, b: Int) {
    val sum = a + b
    init {
        println(a)                     // prints: 1
    }
}

fun main() {
    println(Pair2(1, 2).sum)           // prints: 3
}
```

### primary-constructor-parameter-in-a-function

Section: [7.2.1](../07-declarations.md#721-scopes).

```kotlin
class A(x: Int) {
    fun f(): Int = x                   // error: x is not a property
}
```

### type-parameter-in-a-nested-class

Section: [7.2.1](../07-declarations.md#721-scopes).

```kotlin
class Box<T>(val v: T) {
    class Nested {
        fun f(x: T) { }                // error: T is not in scope
    }
}
```

### members-before-top-level-declarations

Section: [7.2.2](../07-declarations.md#722-resolving-names), level 1. The member of the receiver is found before the top-level property.

```kotlin
val size = 100

class Bag(val size: Int) {
    fun show() {
        println(size)                  // prints: 3
    }
}

fun main() {
    Bag(3).show()
    println(size)                      // prints: 100
}
```

### nested-class-of-a-supertype

Section: [7.2.2](../07-declarations.md#722-resolving-names), level 1.

```kotlin
open class Base {
    class Item(val n: Int)
}

class Derived : Base() {
    fun make(): Base.Item = Item(5)
}

fun main() {
    println(Derived().make().n)        // prints: 5
}
```

### same-package-before-default-imports

Section: [7.2.2](../07-declarations.md#722-resolving-names), levels 3 and 5. `Math` is the class of this file, and not `java.lang.Math`.

```kotlin
class Math {
    fun pi(): Int = 3
}

fun main() {
    println(Math().pi())               // prints: 3
}
```

### same-package-before-star-imports

Section: [7.2.2](../07-declarations.md#722-resolving-names), levels 3 and 4. `Random` is the class of this file, and not `java.util.Random`.

```kotlin
import java.util.*

class Random {
    fun roll(): Int = 4
}

fun main() {
    println(Random().roll())           // prints: 4
}
```

### qualified-names-in-expressions-and-types

Section: [7.2.2](../07-declarations.md#722-resolving-names). In a type, the variable `demo` is not considered.

```kotlin
package demo

class Item(val n: Int)

fun top(): Int = 1

fun main() {
    println(demo.top())                // prints: 1
    val demo = 2
    val i: demo.Item = Item(demo)
    println(i.n)                       // prints: 2
}
```

### variable-before-a-package-name

Section: [7.2.2](../07-declarations.md#722-resolving-names). If `demo` is a variable, the other interpretations are not tried.

```kotlin
package demo

fun top(): Int = 1

fun f() {
    val demo = "x"
    demo.top()                         // error: demo is the String variable
}
```

### imports-of-enum-entries

Section: [7.2.3](../07-declarations.md#723-imports), rules 1 to 3.

```kotlin
package demo

import demo.Dir.UP
import demo.Dir.DOWN as D
import demo.Color.*

enum class Dir { UP, DOWN }

enum class Color { RED, GREEN }

fun main() {
    println(UP)                        // prints: UP
    println(D)                         // prints: DOWN
    println(GREEN)                     // prints: GREEN
}
```

### renamed-import

Section: [7.2.3](../07-declarations.md#723-imports), rule 3. Only the new name is imported.

```kotlin
package demo

import demo.Dir.DOWN as D

enum class Dir { UP, DOWN }

fun f() {
    val d = DOWN                       // error: DOWN is not imported
}
```

### invalid-imports

Section: [7.2.3](../07-declarations.md#723-imports).

```kotlin
import java.util.NoSuchClass           // error: no such declaration
import java.util.Date
import java.sql.Date                   // error: two imports give the name Date to different classes
```

### same-name-from-two-star-imports

Section: [7.2.3](../07-declarations.md#723-imports). `java.util.Date` and `java.sql.Date` are both imported with `*`.

```kotlin
import java.util.*
import java.sql.*

fun f(d: Date?) { }                    // error: Date is ambiguous
```

### star-imports-and-an-explicit-import

Section: [7.2.3](../07-declarations.md#723-imports), and [7.2.2](../07-declarations.md#722-resolving-names). The explicit import is at a more specific level.

```kotlin
import java.util.*
import java.sql.*
import java.util.Date

fun f(d: Date?) { }
```

### import-of-a-built-in-type-name

Section: [7.2.3](../07-declarations.md#723-imports).

```kotlin
import java.util.List                  // error: List is a built-in type name
```

### built-in-type-names-and-imports

Section: [7.2.3](../07-declarations.md#723-imports), and [7.2.4](../07-declarations.md#724-default-imports). `import java.util.*` does not import `java.util.List`, and `Byte` is not `java.lang.Byte`. `StringBuilder` is imported from `java.lang` by default.

```kotlin
import java.util.*
import java.util.List as JList

fun f(xs: JList<String>?, sb: StringBuilder?) { }

fun main() {
    val ys: List<Int> = listOf(1, 2)
    val b: Byte = 1
    println(ys.size)                   // prints: 2
    println(b)                         // prints: 1
}
```

### conflicting-declarations

Section: [7.2.5](../07-declarations.md#725-conflicting-declarations).

```kotlin
class A
class A                                // error: two classes named A

val p = 1
val p = 2                              // error: two properties named p

fun f(x: Int): Int = x
fun f(y: Int): String = ""             // error: only the parameter name and the return type differ

fun g(xs: List<Int>) { }
fun g(xs: List<String>) { }            // error: the same JVM signature after erasure

class B
fun B.h() { }
fun h(b: B) { }                        // error: the same JVM signature

fun k() {
    fun local(x: Int) { }
    fun local(y: Int) { }              // error: the same parameter types in one block
}
```

### declarations-that-do-not-conflict

Section: [7.2.5](../07-declarations.md#725-conflicting-declarations).

```kotlin
fun f(x: Int): String = "Int"
fun f(x: Int32): String = "Int32"
fun f(x: Int?): String = "Int?"

val size = 1
fun size(): Int = 2

fun none(): Int? = null

fun main() {
    fun g(x: Int): Int = 1
    fun g(x: String): Int = 2
    println(f(none()))                 // prints: Int?
    println(size + size())             // prints: 3
    println(g("a"))                    // prints: 2
}
```

## 7.3 Visibility

### private-members

Section: [7.3](../07-declarations.md#73-visibility). A nested class can use the `private` members of the enclosing class.

```kotlin
class C {
    private val secret = 1
    private fun hidden(): Int = secret
    fun show(): Int = hidden()
    class Nested {
        fun peek(c: C): Int = c.secret
    }
}

fun main() {
    val c = C()
    println(c.show())                  // prints: 1
    println(C.Nested().peek(c))        // prints: 1
}
```

### private-member-outside-its-class

Section: [7.3](../07-declarations.md#73-visibility).

```kotlin
class C {
    private val secret = 1
    private fun hidden() { }
}

fun f(c: C) {
    println(c.secret)                  // error: secret is private
    c.hidden()                         // error: hidden is private
}
```

### invisible-member-is-not-a-candidate

Section: [7.3](../07-declarations.md#73-visibility). The member is not visible, so the extension is called.

```kotlin
class C {
    private fun name(): String = "member"
}

fun C.name(): String = "extension"

fun main() {
    println(C().name())                // prints: extension
}
```

### protected-members

Section: [7.3](../07-declarations.md#73-visibility), rule 1.

```kotlin
open class P {
    protected fun f(): Int = 1
}

class S : P() {
    fun g(s: S): Int = f() + this.f() + super.f() + s.f()
}

fun main() {
    println(S().g(S()))                // prints: 4
}
```

### protected-member-through-the-superclass

Section: [7.3](../07-declarations.md#73-visibility), rule 1.

```kotlin
open class P {
    protected fun f(): Int = 1
}

class S : P() {
    fun g(p: P): Int = p.f()           // error: an access through an expression of type P
}

fun h(p: P) {
    p.f()                              // error: f is protected
}
```

### exposed-types

Section: [7.3](../07-declarations.md#73-visibility), rule 2.

```kotlin
private class Secret
private open class Hidden
internal class Inner

fun leak(): Secret = Secret()          // error: a public function exposes a private class
fun take(x: Inner) { }                 // error: a public function exposes an internal class
class D : Hidden()                     // error: a public class has a private superclass
class E<T : Inner>                     // error: the bound exposes an internal class

open class P {
    protected fun g(): Inner = Inner() // error: a protected member of a public class exposes an internal class
}
```

### types-that-are-not-exposed

Section: [7.3](../07-declarations.md#73-visibility), rule 2. `f` is effectively `internal`, because its class is.

```kotlin
private class Secret
internal class Inner

private fun make(): Secret = Secret()

internal class A {
    fun f(): Inner = Inner()
}
```

### visibility-of-setters

Section: [7.3](../07-declarations.md#73-visibility), rule 3.

```kotlin
class C {
    var a = 0
        private set                    // OK
    private var b = 0
        public set                     // error: the setter is more visible than the property
}
```

### private-constructor

Section: [7.3](../07-declarations.md#73-visibility), rule 4.

```kotlin
class Id private constructor(val n: Int) {
    fun next(): Id = Id(n + 1)         // OK: inside the class
}

fun f() {
    val i = Id(1)                      // error: the constructor is private
}
```

### visibility-of-interface-members

Section: [7.3](../07-declarations.md#73-visibility), rule 5.

```kotlin
interface I {
    private fun helper(): Int = 1      // OK
    private fun broken(): Int          // error: a private member of an interface needs a body
    protected fun p(): Int = 1         // error: interface members are public or private
    internal fun q(): Int = 1          // error: interface members are public or private
}
```

### visibility-of-local-declarations

Section: [7.3](../07-declarations.md#73-visibility), rule 5.

```kotlin
fun f() {
    private val x = 1                  // error: a local declaration has no visibility
    private fun g() { }                // error: a local declaration has no visibility
}
```

## 7.4 Modifiers

### repeated-and-conflicting-modifiers

Section: [7.4](../07-declarations.md#74-modifiers).

```kotlin
public public fun a() { }              // error: the modifier appears twice
public private fun b() { }             // error: two visibility modifiers

abstract class A {
    abstract private fun c()           // error: abstract and private
    abstract fun d() { }               // error: abstract with a body
    open private fun e() { }           // error: open and private
}

open data class D1(val x: Int)         // error: data and open
abstract data class D2(val x: Int)     // error: data and abstract
open enum class E1 { X }               // error: enum and open
sealed data class D3(val x: Int)       // error: data and sealed
abstract enum class E2 { X }           // error: enum and abstract
sealed enum class E3 { X }             // error: enum and sealed
```

### modifiers-on-the-wrong-declarations

Section: [7.4](../07-declarations.md#74-modifiers).

```kotlin
protected fun a() { }                  // error: protected at the top level
const var b = 1                        // error: const on a var
data fun c() { }                       // error: data on a function
infix fun d(x: Int): Int = x           // error: infix on a function that is not a member or an extension
operator fun plus(x: Int, y: Int): Int = x   // error: operator on a function that is not a member or an extension
override fun toString(): String = ""   // error: override at the top level
inline val e = 1                       // error: inline on a property with a backing field

class C {
    const val f = 2                    // error: const on a member
    abstract fun g()                   // error: abstract in a class that is not abstract
    open inline fun h() { }            // error: inline on an open function
}
```

### modifiers-on-local-declarations

Section: [7.4](../07-declarations.md#74-modifiers).

```kotlin
fun f() {
    inline fun g() { }                 // error: inline on a local function
    infix fun h(x: Int): Int = x       // error: a local infix function must be an extension
    sealed class S                     // error: a local class cannot be sealed
    enum class E { X }                 // error: a local class cannot be an enum class
    interface I                        // error: a local class cannot be an interface
}
```

### permitted-modifiers-on-local-declarations

Section: [7.4](../07-declarations.md#74-modifiers).

```kotlin
fun main() {
    data class P(val a: Int)
    abstract class Shape {
        abstract fun area(): Int
    }
    open class Sq(val s: Int) : Shape() {
        override fun area(): Int = s * s
    }
    infix fun Int.times2(o: Int): Int = this * o * 2
    operator fun P.plus(o: P): P = P(a + o.a)
    println(P(1) + P(2))               // prints: P(a=3)
    println(Sq(3).area())              // prints: 9
    println(2 times2 3)                // prints: 12
}
```

## 7.5 Functions

### invalid-parameters-and-bodies

Section: [7.5.1](../07-declarations.md#751-parameters-and-bodies), rules 1 and 4.

```kotlin
fun a(vararg xs: Int, vararg ys: Int) { }    // error: two vararg parameters
fun b(x) { }                                 // error: the type of x is missing
fun c(): Int                                 // error: a top-level function needs a body

interface I {
    fun d(): Int                             // OK: an interface member
}
```

### default-values-are-evaluated-for-each-call

Section: [7.5.1](../07-declarations.md#751-parameters-and-bodies), rule 2. The default value uses the receiver.

```kotlin
var counter = 0

fun next(): Int {
    counter++
    return counter
}

fun Int.add(n: Int = this + next()): Int = this + n

fun main() {
    val t = 10
    println(t.add())                   // prints: 21
    println(t.add())                   // prints: 22
    println(t.add(1))                  // prints: 11
}
```

### extension-in-the-body-of-its-receiver-type

Section: [7.5.2](../07-declarations.md#752-extension-functions). An extension declared in the body of `C` can use the `private` members of `C`. In `twice`, `secret` is that of the receiver of the extension, which is the innermost receiver.

```kotlin
class C(private val secret: Int) {
    private fun C.twice(): Int = secret * 2
    fun reveal(o: C): Int = o.twice()
}

fun main() {
    println(C(1).reveal(C(3)))         // prints: 6
}
```

### extension-outside-its-receiver-type

Section: [7.5.2](../07-declarations.md#752-extension-functions).

```kotlin
class C(private val secret: Int)

fun C.peek(): Int = secret             // error: secret is private
```

### extension-with-two-receivers

Section: [7.5.2](../07-declarations.md#752-extension-functions). `this` is the `Int`, and `this@Scale` the instance of `Scale`.

```kotlin
class Scale(val k: Int) {
    fun Int.scaled(): Int = this * this@Scale.k
    fun run(x: Int): Int = x.scaled()
}

fun main() {
    println(Scale(3).run(5))           // prints: 15
}
```

### operator-functions

Section: [7.5.4](../07-declarations.md#754-operator-functions). `invoke` can have default values.

```kotlin
class V(val n: Int) {
    operator fun compareTo(o: V): Int32 = (n - o.n).toInt32()
    operator fun invoke(k: Int = 2): Int = n * k
    operator fun inc(): V = V(n + 1)
    operator fun unaryMinus(): V = V(-n)
}

fun main() {
    var v = V(1)
    v++
    println(V(1) < V(2))               // prints: true
    println(v())                       // prints: 4
    println((-v).n)                    // prints: -2
}
```

### invalid-operator-functions

Section: [7.5.4](../07-declarations.md#754-operator-functions).

```kotlin
class V(val n: Int) {
    operator fun plus(): V = this              // error: plus needs exactly one parameter
    operator fun contains(x: Int): Int = 0     // error: contains must return Boolean
    operator fun compareTo(o: V): Int = 0      // error: compareTo must return Int32
    operator fun inc(): String = ""            // error: inc must return a subtype of V
    operator fun get(): Int = 0                // error: get needs at least one parameter
    operator fun set(v: Int) { }               // error: set needs at least two parameters
    operator fun hasNext(): Int = 0            // error: hasNext must return Boolean
    operator fun minus(vararg o: V): V = this  // error: a vararg parameter
    operator fun times(o: V = V(0)): V = this  // error: a default value
    operator fun plusAssign(o: V) { }          // error: not an operator in Garlic
    operator fun frobnicate() { }              // error: not the name of an operator
    override operator fun equals(other: Any?): Boolean = true   // error: equals is not an operator
}
```

### invalid-infix-functions

Section: [7.5.5](../07-declarations.md#755-infix-functions).

```kotlin
class A {
    infix fun two(x: Int, y: Int): Int = x     // error: exactly one parameter
    infix fun def(x: Int = 1): Int = x         // error: a default value
    infix fun va(vararg x: Int): Int = 0       // error: a vararg parameter
}
```

### uses-of-inlined-parameters

Section: [7.5.6](../07-declarations.md#756-inline-functions), rule 1.

```kotlin
fun store(f: () -> Unit) { }

inline fun twice(f: () -> Unit) {
    f()
    f()
}

inline fun bad1(f: () -> Unit) {
    val g = f                          // error: an inlined parameter is stored
}

inline fun bad2(f: () -> Unit) {
    store(f)                           // error: store is not inline
}

inline fun bad3(f: () -> Unit) {
    val g = { f() }                    // error: captured in a lambda that is not inlined
}
```

### permitted-uses-of-inlined-parameters

Section: [7.5.6](../07-declarations.md#756-inline-functions), rules 1 and 2. The lambda passed to `twice` is inlined as well, so it can use `f`. A parameter of a nullable function type is not inlined.

```kotlin
inline fun twice(f: () -> Unit) {
    f()
    f()
}

inline fun pass(f: () -> Unit) {
    twice(f)
}

inline fun wrap(f: () -> Unit) {
    twice { f() }
}

inline fun keep(f: (() -> Unit)?): (() -> Unit)? {
    val g = f
    return g
}

fun main() {
    var n = 0
    pass { n++ }
    wrap { n += 10 }
    println(n)                         // prints: 22
    twice { println("a") }             // prints: a | a
}
```

### inline-function-that-calls-itself

Section: [7.5.6](../07-declarations.md#756-inline-functions), rule 3.

```kotlin
inline fun count(n: Int): Int = if n == 0 { 0 } else { count(n - 1) + 1 }   // error: calls itself
```

### inline-functions-and-visibility

Section: [7.5.6](../07-declarations.md#756-inline-functions), rule 4.

```kotlin
private fun secret(): Int = 1
internal fun inside(): Int = 2

inline fun pub1(): Int = secret()            // error: a public inline function uses a private function
inline fun pub2(): Int = inside()            // error: a public inline function uses an internal function
internal inline fun int1(): Int = inside()   // OK
internal inline fun int2(): Int = secret()   // error: an internal inline function uses a private function
private inline fun priv(): Int = secret()    // OK
```

### references-to-inline-functions

Section: [7.5.6](../07-declarations.md#756-inline-functions), rule 5.

```kotlin
inline fun inc(x: Int): Int = x + 1

fun main() {
    val f = ::inc
    println(f(1))                      // prints: 2
}
```

### reference-to-an-inline-function-with-reified-type-parameters

Section: [7.5.6](../07-declarations.md#756-inline-functions), rule 5.

```kotlin
inline fun <reified T> name(x: T): String = ""

fun f() {
    val g: (Int) -> String = ::name    // error: name has a reified type parameter
}
```

### inline-property

Section: [7.5.6](../07-declarations.md#756-inline-functions), and [3.4.3](../03-types.md#343-arrays-and-type-parameters). An `inline` extension property of `Array<T>` can be used for `Array<Int>`.

```kotlin
inline val <T> Array<T>.lastPos: Int
    get() = size - 1

fun main() {
    val xs = Array<Int>(3)
    println(xs.lastPos)                // prints: 2
}
```

### property-of-arrays-that-is-not-inline

Section: [7.5.6](../07-declarations.md#756-inline-functions), and [3.4.3](../03-types.md#343-arrays-and-type-parameters), rule 1.

```kotlin
val <T> Array<T>.lastPos: Int
    get() = size - 1

fun f() {
    val xs = Array<Int>(3)
    println(xs.lastPos)                // error: T = Int, and lastPos is not inline
}
```

## 7.6 Properties

### property-accessors

Section: [7.6.1](../07-declarations.md#761-backing-fields-and-accessors). `celsius` and `isFreezing` have no backing field. The type of `isFreezing` is inferred from its getter.

```kotlin
class Temp {
    var fahrenheit = 32.0
    var celsius: Double
        get() = (fahrenheit - 32.0) / 1.8
        set(v) { fahrenheit = v * 1.8 + 32.0 }
    val isFreezing get() = celsius <= 0.0
    var count = 0
        private set
    fun tick() { count++ }
}

val Int.isEven: Boolean
    get() = this % 2 == 0

fun main() {
    val t = Temp()
    t.celsius = 10.0
    t.tick()
    println(t.fahrenheit)              // prints: 50.0
    println(t.isFreezing)              // prints: false
    println(t.count)                   // prints: 1
    val n = 4
    println(n.isEven)                  // prints: true
}
```

### invalid-properties

Section: [7.6.1](../07-declarations.md#761-backing-fields-and-accessors).

```kotlin
class C {
    var a = 0                          // error: a backing field and a setter with a body
        set(v) { println(v) }
    var b: Int                         // error: a var without a backing field needs a setter with a body
        get() = 1
    val c: Int = 1                     // error: an initializer and a getter with a body
        get() = 2
    val d: Int                         // error: a val cannot have a setter
        get() = 1
        set(v) { }
}

val Int.e: Int = 1                     // error: an extension property has no backing field

interface I {
    val f: Int = 1                     // error: a property of an interface has no backing field
    val g: Int get() = 1               // OK
}
```

### top-level-properties-without-initializers

Section: [7.6.2](../07-declarations.md#762-top-level-properties).

```kotlin
val x: Int                             // error: no initializer
var y: String                          // error: no initializer
```

### order-of-top-level-initializers

Section: [7.6.2](../07-declarations.md#762-top-level-properties). The properties are initialized in order, before `main` is executed.

```kotlin
fun trace(name: String, v: Int): Int {
    println(name)                      // prints: a | b
    return v
}

val a = trace("a", 1)
val b = trace("b", 2)

fun main() {
    println(a + b)                     // prints: 3
}
```

### property-read-before-its-initializer

Section: [7.6.2](../07-declarations.md#762-top-level-properties). `early` reads `b` before it is initialized, and gets the default value of `long`. An implementation should warn.

```kotlin
val a = early()
val b = 5

fun early(): Int = b

fun main() {
    println(a)                         // prints: 0
    println(b)                         // prints: 5
}
```

### initializers-that-use-later-properties

Section: [7.6.2](../07-declarations.md#762-top-level-properties).

```kotlin
val a = b + 1                          // error: b is declared later
val b = 1
val c: Int = c + 1                     // error: c is used in its own initializer
```

### constants

Section: [7.6.3](../07-declarations.md#763-constants).

```kotlin
const val MOD = 998_244_353
const val LIMIT = MOD * 2
const val SMALL: Int32 = 5
const val SHIFT = 1 shl 4
const val FLAG = MOD > 0 && !false
const val NAME = "garlic-${MOD}"
const val WRAP = Int.MAX_VALUE &+ 1
const val AB = "a" + "b"
const val LETTER: Char = 'x'

fun main() {
    println(LIMIT)                     // prints: 1996488706
    println(SMALL)                     // prints: 5
    println(SHIFT)                     // prints: 16
    println(FLAG)                      // prints: true
    println(NAME)                      // prints: garlic-998244353
    println(WRAP)                      // prints: -9223372036854775808
    println(AB)                        // prints: ab
    println(LETTER)                    // prints: x
}
```

### constants-used-before-their-declarations

Section: [7.6.3](../07-declarations.md#763-constants), rule 4, and [7.6.2](../07-declarations.md#762-top-level-properties). The value of `TOTAL` is computed at compile time, and `doubled` reads the value of `BASE` and not a default value.

```kotlin
const val TOTAL = BASE + 1
val doubled = BASE * 2
const val BASE = 10

fun main() {
    println(TOTAL)                     // prints: 11
    println(doubled)                   // prints: 20
}
```

### constants-that-depend-on-themselves

Section: [7.6.3](../07-declarations.md#763-constants), rule 4.

```kotlin
const val X = Y + 1                    // error: X depends on itself through Y
const val Y = X + 1                    // error: Y depends on itself through X
const val Z = Z                        // error: Z depends on itself
```

### invalid-constants

Section: [7.6.3](../07-declarations.md#763-constants).

```kotlin
fun f(): Int = 1

const val M = 5
const val A = f()                      // error: a call is not a constant expression
const val B = M.toInt32()              // error: a conversion is not a constant expression
const val C = Int.MAX_VALUE + 1        // error: overflows
const val D = 1 / 0                    // error: division by zero
const val E = 10n                      // error: a BigInt literal
const val F = listOf(1)                // error: not a constant expression, and List is not permitted
const val G: Int get() = 1             // error: a getter with a body
```

### types-that-constants-cannot-have

Section: [7.6.3](../07-declarations.md#763-constants), rule 1. The initializers are constant expressions, but the types are not permitted.

```kotlin
const val H: Int? = 1                  // error: a nullable type
const val J: Any = 1                   // error: Any is not permitted
```

### member-properties-that-are-not-initialized

Section: [7.6.4](../07-declarations.md#764-member-properties).

```kotlin
class C {
    val a: Int                         // error: not initialized
    var b: String                      // error: not initialized
}

abstract class D {
    abstract val c: Int                // OK: abstract
}
```

## 7.7 Classes and interfaces

### nested-and-local-classes

Section: [7.7.1](../07-declarations.md#771-kinds-of-classes). A local class can use the variables of the enclosing scopes.

```kotlin
class Outer {
    class Nested(val n: Int)
}

fun main() {
    val k = 3
    class Mul(val n: Int) {
        fun value(): Int = n * k
    }
    println(Outer.Nested(4).n)         // prints: 4
    println(Mul(2).value())            // prints: 6
}
```

### nested-class-without-an-outer-instance

Section: [7.7.1](../07-declarations.md#771-kinds-of-classes).

```kotlin
class Outer(val x: Int) {
    class Nested {
        fun f(): Int = x               // error: there is no instance of Outer
    }
}
```

### classes-that-cannot-be-subclassed-or-instantiated

Section: [7.7.1](../07-declarations.md#771-kinds-of-classes), and [7.7.2](../07-declarations.md#772-constructors), rule 5.

```kotlin
class Final
abstract class Shape
interface I

class A : Final()                      // error: Final is final
fun f() {
    val s = Shape()                    // error: Shape is abstract
    val i = I()                        // error: an interface has no constructor
}
```

### secondary-constructors

Section: [7.7.2](../07-declarations.md#772-constructors), rules 1 and 2.

```kotlin
class Person(val name: String, var age: Int) {
    constructor(name: String) : this(name, 0)
    constructor(name: String, born: Int, now: Int) : this(name, now - born)
}

fun main() {
    val p = Person("a", 1990, 2026)
    println(p.age)                     // prints: 36
    println(Person("b").age)           // prints: 0
}
```

### secondary-constructors-without-a-primary-constructor

Section: [7.7.2](../07-declarations.md#772-constructors), rule 3, and [7.7.3](../07-declarations.md#773-initialization). Each constructor that calls `super(...)` assigns `v`. `Leaf` calls `super()` implicitly.

```kotlin
open class Base(val tag: String)

class Node : Base {
    val v: Int
    constructor(v: Int) : super("n") {
        this.v = v
    }
    constructor() : this(7)
}

open class Root

class Leaf : Root {
    constructor(x: Int) {
        println(x)                     // prints: 2
    }
}

fun main() {
    println(Node().v)                  // prints: 7
    println(Node(1).tag)               // prints: n
    Leaf(2)
}
```

### invalid-constructors

Section: [7.7.2](../07-declarations.md#772-constructors), rules 2, 3, and 6.

```kotlin
open class Base(val tag: String)

class A(val x: Int) : Base("a") {
    constructor() : super("b")         // error: a class with a primary constructor must use this(...)
}

class B : Base {
    constructor() { }                  // error: super() is implied, and Base has no such constructor
}

class C(val x: Int) {
    constructor(s: String) : this(s, 1)
    constructor(s: String, n: Int) : this(s)   // error: a cycle of this(...) calls
}
```

### order-of-initialization

Section: [7.7.3](../07-declarations.md#773-initialization). The output is, in order: `this argument`, `super argument`, `base init`, `property a`, `init`, `property b`, `secondary body`.

```kotlin
fun thisArg(): Int {
    println("this argument")           // prints: this argument
    return 0
}

fun superArg(): Int {
    println("super argument")          // prints: super argument
    return 0
}

fun prop(s: String): Int {
    println(s)                         // prints: property a | property b
    return 0
}

open class Base(x: Int) {
    init {
        println("base init")           // prints: base init
    }
}

class Derived(y: Int) : Base(superArg()) {
    val a = prop("property a")
    init {
        println("init")                // prints: init
    }
    val b = prop("property b")
    constructor() : this(thisArg()) {
        println("secondary body")      // prints: secondary body
    }
}

fun main() {
    Derived()
}
```

### open-function-called-during-construction

Section: [7.7.3](../07-declarations.md#773-initialization). `n` is read before it is initialized, and has the default value of `long`. An implementation should warn.

```kotlin
open class Base {
    init {
        println(describe())            // prints: n=0
    }
    open fun describe(): String = "base"
}

class Derived : Base() {
    val n = 5
    override fun describe(): String = "n=$n"
}

fun main() {
    Derived()
}
```

### definite-assignment-of-properties

Section: [7.7.3](../07-declarations.md#773-initialization).

```kotlin
class C(flag: Boolean) {
    val a: Int
    val b: Int
    val c: Int                         // error: not assigned on every path
    init {
        println(a)                     // error: a is not yet assigned
        if flag { a = 1 } else { a = 2 }
        b = 1
        b = 2                          // error: b is already assigned
        if flag { c = 1 }
    }
    fun reset() {
        a = 3                          // error: a val can be assigned only during construction
    }
}

class D(other: D?) {
    val a: Int
    init {
        a = 1
        if other != null {
            other.a = 2                // error: only through the simple name or this
        }
    }
}
```

### invalid-supertypes

Section: [7.7.4](../07-declarations.md#774-supertypes).

```kotlin
open class P(val x: Int)
open class Q
interface I

class A : P(1), Q()                    // error: two superclasses
class B : P                            // error: the superclass needs arguments
class C : String()                     // error: a built-in type is final
class D : I, I                         // error: I is written twice
class G : Ok<Int>(1)                   // error: Ok is final
interface J : Q()                      // error: an interface can only have interfaces as supertypes
open class E : F()                     // error: a cycle
open class F : E()                     // error: a cycle
```

### same-interface-through-two-supertypes

Section: [7.7.4](../07-declarations.md#774-supertypes), rule 3. `Base` is inherited twice, with the same type arguments.

```kotlin
interface Base<T> {
    fun id(x: T): T = x
}

interface Left : Base<Int>
interface Right : Base<Int>

class Both : Left, Right

fun main() {
    println(Both().id(3))              // prints: 3
}
```

### same-interface-with-different-type-arguments

Section: [7.7.4](../07-declarations.md#774-supertypes), rule 3.

```kotlin
interface ByInt : Comparable<Int>
interface ByString : Comparable<String>

abstract class Both : ByInt, ByString  // error: Comparable with different type arguments
```

### overriding-and-dispatch

Section: [7.7.5](../07-declarations.md#775-overriding). An override in an open class is open itself. A `var` can override a `val`, and the return type can be more specific.

```kotlin
open class Animal {
    open val legs: Int = 4
    open fun sound(): String = "..."
    open fun self(): Any = "animal"
    override fun toString(): String = "Animal"
}

open class Bird : Animal() {
    override var legs: Int = 2
    override fun sound(): String = "tweet"
    override fun self(): String = "bird"
}

class Parrot : Bird() {
    override fun sound(): String = "hello"
}

fun main() {
    val a: Animal = Parrot()
    println(a.sound())                 // prints: hello
    println(a.legs)                    // prints: 2
    println(Bird().self().length)      // prints: 4
    println(a)                         // prints: Animal
}
```

### invalid-overrides

Section: [7.7.5](../07-declarations.md#775-overriding), rules 1 to 3.

```kotlin
open class A {
    open fun f(): String = ""
    fun g() { }
    open var v: Int = 0
    open val w: Any = 0
    open val u: Int = 0
    open var t: Int = 0
}

class B : A() {
    fun f(): String = "x"              // error: override is missing
    override fun h() { }               // error: h overrides nothing
    override fun g() { }               // error: g is not open
    override val v: Int = 1            // error: a val cannot override a var
    override var w: Int = 1            // error: a var must have the type of the overridden val
    override val u: String = ""        // error: String is not a subtype of Int
    override var t: Any = 0            // error: a var must have the type of the overridden var
}
```

### overriding-a-function-with-a-different-return-type

Section: [7.7.5](../07-declarations.md#775-overriding), rule 1.

```kotlin
open class A {
    open fun f(): String = ""
}

class B : A() {
    override fun f(): Int = 0          // error: Int is not a subtype of String
}
```

### overriding-a-generic-function

Section: [7.7.5](../07-declarations.md#775-overriding), rule 1. The names of the type parameters can differ, but not their bounds.

```kotlin
open class A {
    open fun <T> f(x: T): T = x
    open fun <T> g(x: T) { }
}

class B : A() {
    override fun <U> f(x: U): U = x
    override fun <T : Any> g(x: T) { } // error: the bound is different
}
```

### private-member-of-a-superclass

Section: [7.7.5](../07-declarations.md#775-overriding). A function with the signature of a `private` member is a new member.

```kotlin
open class A {
    private fun f(): Int = 1
    fun callF(): Int = f()
}

class B : A() {
    fun f(): Int = 2
}

fun main() {
    println(B().callF())               // prints: 1
    println(B().f())                   // prints: 2
}
```

### visibility-of-overrides

Section: [7.7.5](../07-declarations.md#775-overriding), rule 4. Without a modifier, `B.f` is `protected`, like `A.f`.

```kotlin
open class A {
    protected open fun f(): Int = 1
    open fun g(): Int = 2
}

open class B : A() {
    override fun f(): Int = 10
    fun callF(): Int = f()
}

class C : A() {
    public override fun f(): Int = 20  // OK: more visible
}

fun main() {
    println(B().callF())               // prints: 10
    println(C().f())                   // prints: 20
}
```

### invalid-visibility-of-overrides

Section: [7.7.5](../07-declarations.md#775-overriding), rule 4.

```kotlin
open class A {
    open fun g(): Int = 2
    protected open fun h() { }
}

interface I {
    fun h()
}

class B : A() {
    private override fun g(): Int = 3  // error: less visible than A.g
}

class C : A(), I {
    override fun h() { }               // error: A.h and I.h have different visibilities
}
```

### default-values-of-overrides

Section: [7.7.5](../07-declarations.md#775-overriding), rule 5. The override uses the default value of the overridden function.

```kotlin
open class A {
    open fun f(x: Int = 1): Int = x
}

class B : A() {
    override fun f(x: Int): Int = x * 10
}

fun main() {
    println(B().f())                   // prints: 10
}
```

### invalid-parameters-of-overrides

Section: [7.7.5](../07-declarations.md#775-overriding), rule 5.

```kotlin
open class A {
    open fun f(x: Int = 1) { }
    open fun g(vararg xs: Int) { }
}

class B : A() {
    override fun f(x: Int = 2) { }     // error: an override cannot declare a default value
    override fun g(xs: Array<Int>) { } // error: the parameter must be vararg
}

interface X {
    fun k(a: Int = 1)
}

interface Y {
    fun k(a: Int = 2)
}

class Z : X, Y {
    override fun k(a: Int) { }         // error: two default values for a
}
```

### several-inherited-implementations

Section: [7.7.5](../07-declarations.md#775-overriding), rule 6.

```kotlin
open class A {
    open fun f(): String = "A"
}

interface I {
    fun f(): String = "I"
}

class B : A(), I                       // error: B must override f
```

### abstract-members-that-are-not-implemented

Section: [7.7.5](../07-declarations.md#775-overriding).

```kotlin
abstract class Shape {
    abstract fun area(): Int
}

interface Named {
    val name: String
}

class Sq : Shape()                     // error: area is not implemented
class Thing : Named                    // error: name is not implemented
```

### interface-members

Section: [7.7.6](../07-declarations.md#776-interfaces). A function with a body is open, and a property with a getter is not abstract.

```kotlin
interface Greeter {
    val name: String
    val greeting: String get() = "hello"
    fun greet(): String = "$greeting, $name"
}

class En(override val name: String) : Greeter

class Fr(override val name: String) : Greeter {
    override val greeting: String get() = "bonjour"
}

fun main() {
    println(En("a").greet())           // prints: hello, a
    println(Fr("b").greet())           // prints: bonjour, b
}
```

### invalid-interface-members

Section: [7.7.6](../07-declarations.md#776-interfaces).

```kotlin
interface I(val x: Int)                // error: an interface has no constructor

interface J {
    init { }                           // error: an interface has no init block
    var v: Int = 0                     // error: an interface has no backing fields
}
```

## 7.8 Data classes

### generated-members-of-a-data-class

Section: [7.8](../07-declarations.md#78-data-classes). `note` is not a component.

```kotlin
data class Point(val x: Int, val y: Int) {
    var note = ""
}

data class Named(val name: String, val tag: String?)

fun main() {
    val p = Point(1, 2)
    val q = p.copy(y = 5)
    q.note = "moved"
    println(p)                         // prints: Point(x=1, y=2)
    println(q)                         // prints: Point(x=1, y=5)
    println(p == Point(1, 2))          // prints: true
    println(q == Point(1, 5))          // prints: true
    println(p.hashCode() == Point(1, 2).hashCode())   // prints: true
    val (x, y) = q
    println(x + y)                     // prints: 6
    println(Named("a", null))          // prints: Named(name=a, tag=null)
}
```

### equality-of-floating-point-and-array-components

Section: [7.8](../07-declarations.md#78-data-classes), rule 2. An implementation should warn about the array component.

```kotlin
data class F(val d: Double)
data class A(val xs: Array<Int>)

fun main() {
    println(F(Double.NaN) == F(Double.NaN))    // prints: true
    println(F(0.0) == F(-0.0))                 // prints: false
    val xs = Array<Int>(1)
    println(A(xs) == A(xs))                    // prints: true
    println(A(xs) == A(Array<Int>(1)))         // prints: false
}
```

### members-declared-by-a-data-class

Section: [7.8](../07-declarations.md#78-data-classes). A declared `toString` replaces the generated one.

```kotlin
data class Money(val cents: Int) {
    override fun toString(): String = "$cents cents"
}

fun main() {
    println(Money(5))                  // prints: 5 cents
    println(Money(5) == Money(5))      // prints: true
}
```

### invalid-data-classes

Section: [7.8](../07-declarations.md#78-data-classes).

```kotlin
data class A()                         // error: no parameters
data class B(val x: Int, y: Int)       // error: y is not declared with val or var
data class C(vararg val xs: Int)       // error: a vararg parameter

data class D(val x: Int) {
    fun copy(x: Int): D = this         // error: copy cannot be declared
    operator fun component1(): Int = 0 // error: component1 cannot be declared
}
```

### copy-has-the-visibility-of-the-constructor

Section: [7.8](../07-declarations.md#78-data-classes).

```kotlin
data class Id private constructor(val n: Int)

fun f(id: Id) {
    val other = id.copy(n = 2)         // error: copy is private
}
```

## 7.9 Sealed classes and interfaces

### sealed-hierarchy

Section: [7.9](../07-declarations.md#79-sealed-classes-and-interfaces). A subclass of a direct subclass is not restricted.

```kotlin
sealed class ConfigError {
    data class NotFound(val path: String) : ConfigError()
    open class Invalid(val line: Int) : ConfigError()
}

sealed interface Shape
class Circle(val r: Int) : Shape

fun describe(e: ConfigError): String = when e {
    is ConfigError.NotFound -> "not found: ${e.path}"
    is ConfigError.Invalid -> "invalid: ${e.line}"
}

fun main() {
    class TooLong(line: Int) : ConfigError.Invalid(line)
    println(describe(ConfigError.NotFound("a.conf")))  // prints: not found: a.conf
    println(describe(TooLong(3)))                      // prints: invalid: 3
    val s: Shape = Circle(1)
    println(s is Circle)                               // prints: true
}
```

### invalid-sealed-classes

Section: [7.9](../07-declarations.md#79-sealed-classes-and-interfaces), and [7.7.2](../07-declarations.md#772-constructors).

```kotlin
sealed class Expr
sealed class Pub public constructor()  // error: a constructor of a sealed class cannot be public
sealed interface Shape

fun f() {
    val e = Expr()                     // error: Expr is abstract
    class Local : Expr()               // error: a local class cannot be a direct subclass
    class Square : Shape               // error: a local class cannot be a direct subtype
}
```

## 7.10 Enum classes

### members-of-enum-classes

Section: [7.10](../07-declarations.md#710-enum-classes). `MARS` uses the default value of the constructor.

```kotlin
enum class Planet(val mass: Int = 1) {
    EARTH(6), MARS
}

fun main() {
    println(Planet.EARTH.name)         // prints: EARTH
    println(Planet.MARS.ordinal)       // prints: 1
    println(Planet.MARS.mass)          // prints: 1
    println(Planet.entries)            // prints: [EARTH, MARS]
    println(Planet.valueOf("MARS"))    // prints: MARS
    println(Planet.valueOf("PLUTO"))   // prints: null
    println(Planet.EARTH < Planet.MARS)        // prints: true
    println(Planet.EARTH == Planet.EARTH)      // prints: true
}
```

### entries-with-class-bodies

Section: [7.10](../07-declarations.md#710-enum-classes), rules 3 and 4.

```kotlin
interface Labeled {
    fun label(): String
}

enum class Op(val sym: String) : Labeled {
    PLUS("+") {
        override fun apply(a: Int, b: Int): Int = a + b
    },
    TIMES("*") {
        override fun apply(a: Int, b: Int): Int = a * b
        override fun toString(): String = "times"
    }
    abstract fun apply(a: Int, b: Int): Int
    override fun label(): String = "<$sym>"
}

fun main() {
    println(Op.PLUS.apply(2, 3))       // prints: 5
    println(Op.TIMES.apply(2, 3))      // prints: 6
    println(Op.TIMES.label())          // prints: <*>
    println(Op.PLUS)                   // prints: PLUS
    println(Op.TIMES)                  // prints: times
}
```

### invalid-enum-classes

Section: [7.10](../07-declarations.md#710-enum-classes).

```kotlin
open class Base

enum class A : Base() { X }            // error: an enum class cannot have a superclass
enum class B { X }
class C : B()                          // error: an enum class cannot be a superclass

enum class D {
    X {
        override fun f(): Int = 1
    },
    Y                                  // error: Y does not override f
    abstract fun f(): Int
}

enum class E public constructor(val n: Int) { X(1) }   // error: the constructor of an enum class is private

enum class F {
    X;
    val ordinal: Int = 0               // error: the name ordinal is reserved
    override fun equals(other: Any?): Boolean = true   // error: equals cannot be overridden
    override fun hashCode(): Int32 = 0                 // error: hashCode cannot be overridden
    override fun compareTo(other: F): Int32 = 0        // error: compareTo cannot be overridden
}

enum class H {
    X;
    fun name(): String = ""            // error: the name name is reserved
}

enum class K protected constructor() { X }   // error: the constructor of an enum class is private

enum class G(val n: Int) { X }         // error: X needs an argument
```

## 7.11 Annotations

### annotations

Section: [7.11](../07-declarations.md#711-annotations). `java.lang.SuppressWarnings` is imported by default. One positional argument gives the array element `value`. `Deprecated` is written with its qualified name, so that the case does not depend on whether the standard library has an annotation with that name.

```kotlin
const val UNUSED = "unused"

@java.lang.Deprecated
fun old() { }

@java.lang.Deprecated(since = "1.0", forRemoval = false)
fun older() { }

@SuppressWarnings(UNUSED)
fun a() { }

@SuppressWarnings("unused", "rawtypes")
fun b() { }

fun main() {
    println("ok")                      // prints: ok
}
```

### invalid-annotations

Section: [7.11](../07-declarations.md#711-annotations), rules 1 to 3.

```kotlin
fun name(): String = "unused"

@NoSuchAnnotation                      // error: no such type
fun a() { }

@SuppressWarnings(name())              // error: not a constant expression
fun b() { }

@java.lang.Deprecated @java.lang.Deprecated    // error: Deprecated is not repeatable
fun c() { }
```

### suppress

Section: [7.11.1](../07-declarations.md#7111-suppress). A name that the implementation does not know is ignored, and an implementation should warn about it.

```kotlin
@file:Suppress("unused")

@Suppress("unused", "no-such-warning")
private fun helper(): Int = 1

fun main() {
    println("ok")                      // prints: ok
}
```

### suppress-does-not-affect-errors

Section: [7.11.1](../07-declarations.md#7111-suppress).

```kotlin
@Suppress("everything")
fun f(): Int {
}                                      // error: the end can be reached
```
