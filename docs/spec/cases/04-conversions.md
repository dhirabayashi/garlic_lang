# Cases for chapter 4: Conversions and arithmetic

These cases check the rules of [chapter 4](../04-conversions.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format.

The implicit conversion of `Int32` and `Int` to `BigInt` is not yet decided (rule 7 of [4.3](../04-conversions.md#43-implicit-conversions)), and no case depends on it.

## 4.1 Terms

### no-operators-on-number

Section: [4.1](../04-conversions.md#41-terms).

```kotlin
fun f(n: Number) {
    val a = n + 1                      // error: Number has no arithmetic
}
```

### no-operators-on-type-parameters

Section: [4.1](../04-conversions.md#41-terms).

```kotlin
fun <T : Comparable<T>> less(a: T, b: T): Boolean {
    return a < b                       // OK: Comparable<T> provides comparison
}

fun <T : Number> twice(a: T): T {
    return a + a                       // error
}
```

### no-arithmetic-on-nullable

Section: [4.1](../04-conversions.md#41-terms).

```kotlin
fun f(a: Int?) {
    val b = a + 1                      // error: the operand is nullable
    val c = (a ?: 0) + 1               // OK
}
```

## 4.2 Numeric literals

### smallest-int-literal

Section: [4.2.1](../04-conversions.md#421-literal-expressions).

```kotlin
fun main() {
    val a = -9223372036854775808
    println(a)                         // prints: -9223372036854775808
    val b = 9223372036854775807 + 1 - 1
    println(b)                         // prints: 9223372036854775807
    val c = 10_000_000_000_000_000_000 / 10
    println(c)                         // prints: 1000000000000000000
}
```

### literal-value-does-not-fit

Section: [4.2.1](../04-conversions.md#421-literal-expressions), and [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression).

```kotlin
val b = 9223372036854775807 + 1        // error: the value does not fit in Int
val c = 10_000_000_000_000_000_000     // error
```

### minus-applies-to-the-call

Section: [4.2.1](../04-conversions.md#421-literal-expressions). The prefix `-` has a lower precedence than the call ([2.6.4](../02-syntax.md#264-expressions-and-precedence)).

```kotlin
val a = -9223372036854775808.toString()     // error: 9223372036854775808 does not fit in Int
val b = (-9223372036854775808).toString()   // OK
```

### literal-division-by-zero

Section: [4.2.1](../04-conversions.md#421-literal-expressions).

```kotlin
val a = 1 / 0                          // error
val b = 1 % (2 - 2)                    // error
```

### literal-arithmetic-rounds-toward-zero

Section: [4.2.1](../04-conversions.md#421-literal-expressions), and [4.5.2](../04-conversions.md#452-integer-arithmetic).

```kotlin
fun main() {
    println(7 / 2)                     // prints: 3
    println(-7 / 2)                    // prints: -3
    println(-7 % 3)                    // prints: -1
    println(7 % -3)                    // prints: 1
}
```

### literal-takes-the-expected-type

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression), rule 1.

```kotlin
fun take(x: Int32) { }

fun five(): Int32 = 5

fun main() {
    val a: Int32 = 5
    val b: Byte = -128
    val c: Short = 32767
    val d: Int32? = 5
    val e: BigInt = 10_000_000_000_000_000_000
    val f: Int32 = 1 + 2
    val g: Int32 = -2147483648
    val h: Byte = (100 + 27)
    take(7)
    println(e)                         // prints: 10000000000000000000
}
```

### literal-does-not-fit-the-expected-type

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression), rule 1.

```kotlin
fun take(x: Int32) { }

fun f(n: Int): Int32 {
    val a: Int32 = 10_000_000_000      // error
    val b: Byte = 128                  // error
    val c: Byte = (100 + 28)           // error
    val d: Int32 = 2147483648          // error
    take(3 * 1_000_000_000)            // error
    return when n {
        0 -> 1
        else -> 3_000_000_000          // error
    }
}

fun g(x: Int32 = 3_000_000_000) { }    // error
```

### literal-takes-the-type-of-the-other-operand

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression), rule 2.

```kotlin
fun main() {
    val x: Int32 = 5
    val b: Byte = 1
    val s: Short = 2
    val big: BigInt = 7n
    val p: Int32 = x + 1               // the literal is an Int32
    val q: Int32 = b + 1
    val r: Int32 = s * 3
    val t: Int32 = 1 - x
    val u: BigInt = big + 10_000_000_000_000_000_000
    val v: Int = x + 10_000_000_000    // the literal does not fit in Int32, so it is an Int
    println(v)                         // prints: 10000000005
}
```

### literal-other-operand-of-type-int32-still-gives-int

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression), rule 2.

```kotlin
fun f(x: Int32) {
    val q: Int32 = x + 10_000_000_000  // error: the literal and the sum are Int
}
```

### literal-and-nullable-operand

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression), rule 2, and [4.6.2](../04-conversions.md#462-equality).

```kotlin
fun some(): Int32? = 3

fun none(): Int32? = null

fun main() {
    val x = some()
    println(x == 3)                    // prints: true
    val y = none()
    println(y == 3)                    // prints: false
}
```

### operators-give-no-expected-type

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression). `&+` and `and` are not part of an integer literal expression, so both operands are `Int`.

```kotlin
val a: Int32 = 1 + 2                   // OK: one integer literal expression
val b: Int32 = 1 &+ 2                  // error: Int &+ Int is an Int
val c: Int32 = 1 and 2                 // error: an Int
```

### literal-is-never-floating-point

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression), and [4.2.3](../04-conversions.md#423-other-numeric-literals).

```kotlin
val a: Double = 1                      // error: write 1.0
val b: Float = 1.5                     // error: write 1.5f
val c: Int = 1n                        // error
val d: Double = 1.0                    // OK
val e: Float = 1.5f                    // OK
```

### hex-literal-is-a-value

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression).

```kotlin
val a = 0xFFFF_FFFF_FFFF_FFFF          // error: 2^64 - 1 does not fit in Int
val b: BigInt = 0xFFFF_FFFF_FFFF_FFFF  // OK
val c = 0x7FFF_FFFF_FFFF_FFFF          // OK
val d: Int32 = 0xFFFF_FFFF             // error: 2^32 - 1 does not fit in Int32
```

### literal-without-expected-type-is-int

Section: [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression), rule 3.

```kotlin
fun main() {
    val a: Any = 1
    println(a is Int)                  // prints: true
    println(a is Int32)                // prints: false
    val n: Number = 1
    println(n is Int)                  // prints: true
}
```

### bigint-literal-is-created-once

Section: [4.2.3](../04-conversions.md#423-other-numeric-literals).

```kotlin
fun one(): BigInt {
    return 1n
}

fun main() {
    println(one() === one())           // prints: true
}
```

## 4.3 Implicit conversions

### widening-where-int-is-expected

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 1.

```kotlin
fun small(): Int32 = 5

fun takeInt(n: Int): Int = n * 2

fun back(): Int {
    return small()
}

fun main() {
    val a: Int = small()
    val b: Int? = small()
    var c: Int = 0
    c = small()
    println(takeInt(small()))          // prints: 10
    println(back())                    // prints: 5
    val d: Int = if a > 0 { small() } else { 0 }
    println(d)                         // prints: 5
}
```

### widening-in-branches-without-expected-type

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 1, and step 2 of [3.13](../03-types.md#313-common-supertype).

```kotlin
fun small(): Int32 = 5

fun main() {
    val big = 3_000_000_000
    val n = if big > 0 { small() } else { big }
    val m: Int = n                     // n is an Int
    println(m * 1_000_000_000)         // prints: 5000000000
}
```

### widening-in-lambda-body

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 1, and [5.14.2](../05-expressions.md#5142-the-body).

```kotlin
fun small(): Int32 = 5

fun main() {
    val f: () -> Int = { small() }     // OK: the value of the body is widened
    println(f() * 1_000_000_000)       // prints: 5000000000
}
```

### widening-in-index-and-map-key

Section: [4.3](../04-conversions.md#43-implicit-conversions), and [4.8](../04-conversions.md#48-indices-and-array-sizes).

```kotlin
fun main() {
    val i: Int32 = 1
    val xs = Array<Int>(3)
    xs[i] = 7
    println(xs[i])                     // prints: 7
    val m = MutableMap<Int, String>()
    m[i] = "a"
    println(m[1])                      // prints: a
}
```

### no-widening-of-types

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 2.

```kotlin
fun f(xs: Array<Int32>, g: () -> Int32) {
    val ys: Array<Int> = xs            // error
    val h: () -> Int = g               // error
}
```

### no-widening-of-nullable-int32

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 3.

```kotlin
fun f(a: Int32?) {
    val b: Int? = a                    // error
    val c: Int? = a?.toInt()           // OK
    val d: Int = a ?: 0                // OK: the value is widened after the test for null
}
```

### no-widening-to-supertypes

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 4.

```kotlin
fun small(): Int32 = 5

fun main() {
    val a: Any = small()
    println(a is Int32)                // prints: true
    println(a is Int)                  // prints: false
    val n: Number = small()
    println(n is Int32)                // prints: true
}
```

### no-narrowing-and-no-byte-widening

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 5.

```kotlin
fun f(m: Int, b: Byte, s: Short) {
    val a: Int32 = m                   // error: write m.toInt32()
    val c: Int32 = b                   // error: write b.toInt32()
    val d: Int = s                     // error: write s.toInt()
    val e: Int32 = m.toInt32()         // OK
    val g: Int = b.toInt()             // OK
}
```

### no-conversion-to-floating-point

Section: [4.3](../04-conversions.md#43-implicit-conversions), rule 6.

```kotlin
fun root(x: Double): Double = x

fun f(m: Int, x: Float) {
    val d: Double = m                  // error: write m.toDouble()
    val e: Double = x                  // error: write x.toDouble()
    root(2)                            // error: write 2.0
    root(m.toDouble())                 // OK
}
```

## 4.4 Explicit conversions

### integer-conversions

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    println((-2147483648).toInt32())   // prints: -2147483648
    println((-128).toByte())           // prints: -128
    val b: Byte = -1
    println(b.toInt())                 // prints: -1
    println(b.toBigInt())              // prints: -1
    println((1n shl 62).toInt())       // prints: 4611686018427387904
}
```

### integer-conversion-does-not-fit

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    println((-2147483648).toInt32())   // prints: -2147483648
    val a = (-2147483649).toInt32()    // panics
}
```

### integer-conversion-to-byte-does-not-fit

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    val a = 200.toByte()               // panics
}
```

### bigint-conversion-does-not-fit

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    val a = (1n shl 63).toInt()        // panics
}
```

### floating-point-to-integer-rounds-toward-zero

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    println(3.99.toInt())              // prints: 3
    println((-3.99).toInt())           // prints: -3
    println((-9.223372036854775808e18).toInt())   // prints: -9223372036854775808
    println(1e30.toBigInt())           // prints: 1000000000000000019884624838656
    println(2.5f.toInt32())            // prints: 2
}
```

### floating-point-to-integer-does-not-fit

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types). The `Double` value of the literal is 2^63.

```kotlin
fun main() {
    val a = 9.223372036854775807e18.toInt()   // panics
}
```

### nan-to-integer

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    val a = (0.0 / 0.0).toInt()        // panics
}
```

### infinity-to-integer

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    val a = (1.0 / 0.0).toBigInt()     // panics
}
```

### integer-to-floating-point-rounds-to-even

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types). 2^53 + 1 lies halfway between two values of `Double`, and 2^24 + 1 between two values of `Float`.

```kotlin
fun main() {
    println(9_007_199_254_740_993.toDouble().toInt())   // prints: 9007199254740992
    println(16_777_217.toFloat().toInt())              // prints: 16777216
    println(0.1.toFloat().toDouble() == 0.1)           // prints: false
}
```

### conversion-to-infinity

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types).

```kotlin
fun main() {
    println(1e300.toFloat() == 1.0f / 0.0f)            // prints: true
    println((1n shl 2000).toDouble() == 1.0 / 0.0)     // prints: true
    println((-(1n shl 2000)).toFloat() == -1.0f / 0.0f) // prints: true
}
```

### conversion-to-the-same-type

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types). An implementation may warn.

```kotlin
fun main() {
    val a: Int32 = 5
    println(a.toInt32())               // prints: 5
    println(1.5.toDouble())            // prints: 1.5
}
```

### conversion-is-not-a-statement

Section: [4.4.1](../04-conversions.md#441-conversions-between-numeric-types), and rule 1 of [6.3.1](../06-statements.md#631-permitted-expressions).

```kotlin
fun f(n: Int) {
    n.toInt32()                        // error: the result is not used
}
```

### wrapping-conversions

Section: [4.4.2](../04-conversions.md#442-wrapping-conversions).

```kotlin
fun main() {
    println(200.toByteWrapping())               // prints: -56
    println(70000.toShortWrapping())            // prints: 4464
    println(3_000_000_000.toInt32Wrapping())    // prints: -1294967296
    val s: Short = 300
    println(s.toByteWrapping())                 // prints: 44
    println((1n shl 63).toIntWrapping())        // prints: -9223372036854775808
    println((1n shl 64).toIntWrapping())        // prints: 0
    println((-1n).toByteWrapping())             // prints: -1
}
```

### wrapping-conversion-only-to-narrower-types

Section: [4.4.2](../04-conversions.md#442-wrapping-conversions).

```kotlin
fun f(n: Int, i: Int32, b: Byte, d: Double) {
    val a = n.toIntWrapping()          // error: Int is not wider than Int
    val c = i.toInt32Wrapping()        // error
    val e = b.toByteWrapping()         // error: Byte has no wrapping conversions
    val g = d.toInt32Wrapping()        // error: Double has no wrapping conversions
    val h = i.toShortWrapping()        // OK
}
```

### char-conversions

Section: [4.4.3](../04-conversions.md#443-conversions-of-char).

```kotlin
fun main() {
    println('7'.code)                  // prints: 55
    val c: Int = 'A'.code
    println(65.toChar())               // prints: A
    val i: Int32 = 97
    println(i.toChar())                // prints: a
    println(65535.toChar() == '\uFFFF') // prints: true
}
```

### char-conversion-out-of-range

Section: [4.4.3](../04-conversions.md#443-conversions-of-char).

```kotlin
fun main() {
    val c = 65536.toChar()             // panics
}
```

### char-conversion-of-negative-value

Section: [4.4.3](../04-conversions.md#443-conversions-of-char).

```kotlin
fun main() {
    val c = (-1).toChar()              // panics
}
```

### char-code-is-int

Section: [4.4.3](../04-conversions.md#443-conversions-of-char).

```kotlin
fun f(b: Byte) {
    val a: Int32 = 'a'.code            // error: code is an Int
    val c = b.toChar()                 // error: only Int32 and Int have toChar()
    val d: Char = 'a'.code             // error
}
```

### as-does-not-convert

Section: [4.4.4](../04-conversions.md#444-other-conversions), and [5.9](../05-expressions.md#59-type-tests-and-casts). After `b as Int32`, `b` is an `Int32` by rule 1 of [5.10.4](../05-expressions.md#5104-facts-from-other-constructs), so `b as Int` would be a compile-time error. `a` is therefore used for that cast.

```kotlin
fun small(): Int32 = 5

fun main() {
    val a: Any = small()
    val b: Any = small()
    println(a as? Int)                 // prints: null
    println((b as Int32).toInt())      // prints: 5
    val n = a as Int                   // panics
}
```

### no-boolean-conversions

Section: [4.4.4](../04-conversions.md#444-other-conversions).

```kotlin
fun f(b: Boolean, n: Int) {
    val a: Boolean = 1                 // error
    val c = b.toInt()                  // error
    val d = if b { 1 } else { 0 }      // OK
    val e = n != 0                     // OK
}
```

## 4.5 Arithmetic

### operation-types

Section: [4.5.1](../04-conversions.md#451-operand-types-and-result-types).

```kotlin
fun main() {
    val b: Byte = 1
    val s: Short = 2
    val i: Int32 = 3
    val n: Int = 4
    val big: BigInt = 5n
    val f: Float = 0.5f
    val d: Double = 0.25
    val r1: Int32 = b + s
    val r2: Int32 = b * i
    val r3: Int = i + n
    val r4: BigInt = n + big
    val r5: BigInt = big * b
    val r6: Float = n + f
    val r7: Double = f + d
    val r8: Double = i * d
    println(r3)                        // prints: 7
    println(r4)                        // prints: 9
    println(r8)                        // prints: 0.75
}
```

### operation-type-errors

Section: [4.5.1](../04-conversions.md#451-operand-types-and-result-types).

```kotlin
fun f(b: Byte, i: Int32, n: Int, big: BigInt, x: Float, d: Double) {
    val r1: Byte = b + b               // error: an Int32
    val r2: Int32 = i + n              // error: an Int
    val r3 = big + d                   // error: BigInt with Double
    val r4 = big + x                   // error: BigInt with Float
    val r5 = 1n + 0.5                  // error
    val r6: Int = n + big              // error: a BigInt
    val r7: Float = x + d              // error: a Double
}
```

### integer-operand-with-floating-point

Section: [4.5.1](../04-conversions.md#451-operand-types-and-result-types). The literal `1` is an `Int`, and the sum is a `Double`. The literal `16_777_217` is converted to `Float` and rounded.

```kotlin
fun main() {
    val a: Double = 1 + 0.5
    println(a)                         // prints: 1.5
    val b = 0.0f + 16_777_217
    println(b.toInt())                 // prints: 16777216
}
```

### expected-type-does-not-change-the-operation-type

Section: [4.5.1](../04-conversions.md#451-operand-types-and-result-types).

```kotlin
fun main() {
    val a: Int32 = 100_000
    val c: Int = a.toInt() * a
    println(c)                         // prints: 10000000000
    val b: Int = a * a                 // panics: 10^10 does not fit in Int32
}
```

### literal-makes-an-int32-operation

Section: [4.5.1](../04-conversions.md#451-operand-types-and-result-types), and rule 2 of [4.2.2](../04-conversions.md#422-the-type-of-an-integer-literal-expression). With an `Int` variable, the sum is an `Int` and fits. With the literal, the operation type is `Int32`.

```kotlin
fun main() {
    val a = Int32.MAX_VALUE
    val one: Int = 1
    println(a + one)                   // prints: 2147483648
    val b = a + 1                      // panics
}
```

### runtime-division

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic).

```kotlin
fun main() {
    val a = 7
    val b = -3
    val c: Int32 = -7
    println(a / b)                     // prints: -2
    println(a % b)                     // prints: 1
    println(c / 2)                     // prints: -3
    println(c % 2)                     // prints: -1
    println(Int.MIN_VALUE % -1)        // prints: 0
    println(Int32.MIN_VALUE % -1)      // prints: 0
}
```

### division-by-zero-at-run-time

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic).

```kotlin
fun main() {
    val z = 0
    println(1 % 2)                     // prints: 1
    val a = 1 / z                      // panics
}
```

### remainder-by-zero-at-run-time

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic).

```kotlin
fun main() {
    val z: Int32 = 0
    val a = 1 % z                      // panics
}
```

### smallest-int-divided-by-minus-one

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic).

```kotlin
fun main() {
    val m = Int.MIN_VALUE
    val a = m / -1                     // panics
}
```

### smallest-int32-divided-by-minus-one

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic). The literal `-1` is an `Int32`, so the operation type is `Int32`.

```kotlin
fun main() {
    val m = Int32.MIN_VALUE
    val a = m / -1                     // panics
}
```

### negation-overflows

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic).

```kotlin
fun main() {
    val m = Int.MIN_VALUE
    val a = -m                         // panics
}
```

### negation-of-byte-is-int32

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic). `-b` is an `Int32`, so the negation of -128 fits.

```kotlin
fun main() {
    val b: Byte = -128
    val n: Int32 = -b
    println(n)                         // prints: 128
    val p: Int32 = +b
    println(p)                         // prints: -128
}
```

### negation-of-byte-is-not-a-byte

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic).

```kotlin
fun f(b: Byte, s: Short) {
    val a: Byte = -b                   // error: an Int32
    val c: Short = +s                  // error: an Int32
}
```

### overflow-at-run-time

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic). `Int.MAX_VALUE` is not an integer literal expression, so the sum is computed at run time. An implementation should warn.

```kotlin
fun main() {
    val a = Int.MAX_VALUE + 1          // panics
}
```

### each-operation-is-checked

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 2.

```kotlin
fun main() {
    val a = Int.MAX_VALUE
    val b = 1
    val c = a + b - b                  // panics: a + b overflows
}
```

### overflow-in-compound-assignment

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1, and [4.5.5](../04-conversions.md#455-increment-decrement-and-compound-assignment).

```kotlin
fun main() {
    var a = Int.MAX_VALUE - 1
    a += 1
    println(a == Int.MAX_VALUE)        // prints: true
    a += 1                             // panics
}
```

### overflow-in-increment-of-array-element

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1.

```kotlin
fun main() {
    val xs = Array<Int32>(2)
    xs[1] = Int32.MAX_VALUE
    xs[1]++                            // panics
}
```

### overflow-in-map-increment

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1. A missing key counts as the zero value of `Byte`.

```kotlin
fun main() {
    val count = MutableMap<String, Byte>()
    for i in 0 ..< 127 {
        count["a"]++
    }
    println(count["a"])                // prints: 127
    count["a"]++                       // panics
}
```

### overflow-in-map-compound-assignment

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1.

```kotlin
fun main() {
    val count = MutableMap<String, Int32>()
    count["a"] += 2_000_000_000
    println(count["a"])                // prints: 2000000000
    count["a"] += 2_000_000_000        // panics
}
```

### overflow-in-lambda

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1.

```kotlin
fun main() {
    val square = { x: Int32 -> x * x }
    println(square(46_340))            // prints: 2147395600
    println(square(46_341))            // panics
}
```

### overflow-after-destructuring

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1, and [6.2.4](../06-statements.md#624-destructuring).

```kotlin
data class P(val a: Int32, val b: Int32)

fun main() {
    val (x: Int, y) = P(Int32.MAX_VALUE, 1)    // x is widened to Int
    println(x + 1)                             // prints: 2147483648
    println(x + y)                             // prints: 2147483648
    val (a, b) = P(Int32.MAX_VALUE, 1)
    println(a + b)                             // panics: a and b are Int32
}
```

### overflow-in-destructuring-for

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1, and [6.2.4](../06-statements.md#624-destructuring).

```kotlin
data class P(val a: Int32, val b: Int32)

fun main() {
    var total: Int32 = 0
    for (a, b) in listOf(P(1, 2), P(Int32.MAX_VALUE, 2)) {
        total += a * b                 // panics: a * b overflows
    }
}
```

### overflow-in-string-template

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1.

```kotlin
fun main() {
    val a = Int.MAX_VALUE
    println("${a - 1}")                // prints: 9223372036854775806
    println("${a + 1}")                // panics
}
```

### overflow-in-default-value

Section: [4.5.2](../04-conversions.md#452-integer-arithmetic), rule 1.

```kotlin
fun next(n: Int, step: Int = n + 1): Int = step

fun main() {
    println(next(1))                   // prints: 2
    println(next(Int.MAX_VALUE))       // panics
}
```

### floating-point-arithmetic

Section: [4.5.3](../04-conversions.md#453-floating-point-arithmetic).

```kotlin
fun main() {
    println(0.1 + 0.2)                         // prints: 0.30000000000000004
    println(1.0 / 0.0 > 1e308)                 // prints: true
    println(1.0 / -0.0 < 0.0)                  // prints: true
    val nan = 0.0 / 0.0
    println(nan == nan)                        // prints: false
    println(-7.5 % 2.0)                        // prints: -1.5
    println(5.0 % (1.0 / 0.0))                 // prints: 5.0
    println(1.0 % 0.0 == 1.0 % 0.0)            // prints: false
}
```

### wrapping-arithmetic

Section: [4.5.4](../04-conversions.md#454-wrapping-arithmetic).

```kotlin
fun main() {
    println(Int.MAX_VALUE &+ 1 == Int.MIN_VALUE)   // prints: true
    val x = Int32.MAX_VALUE
    println(x &+ 1)                                 // prints: -2147483648
    val b: Byte = 127
    println(b &+ b)                                 // prints: 254
    println(0x7FFF_FFFF_FFFF_FFFF &* 2)             // prints: -2
    println(0 &- Int.MIN_VALUE == Int.MIN_VALUE)    // prints: true
    var h = 17
    h &*= 31
    h &+= 7
    println(h)                                      // prints: 534
    var h32: Int32 = 1
    h32 &*= 31
    println(h32)                                    // prints: 31
}
```

### wrapping-result-is-int32

Section: [4.5.4](../04-conversions.md#454-wrapping-arithmetic).

```kotlin
fun f(x: Int32, n: Int, b: Byte) {
    val a: Int32 = x &+ 1              // OK: the literal is an Int32
    val c: Int32 = x &* n              // error: an Int
    val d: Byte = b &+ b               // error: an Int32
    var h: Int32 = 1
    h &*= n                            // error: Int32 &* Int is an Int
}
```

### wrapping-only-for-fixed-width

Section: [4.5.4](../04-conversions.md#454-wrapping-arithmetic).

```kotlin
fun f(big: BigInt, d: Double) {
    val a = big &+ 1                   // error
    val b = d &* 2.0                   // error
}
```

### no-other-wrapping-operators

Section: [4.5.4](../04-conversions.md#454-wrapping-arithmetic), and [1.7](../01-lexical-structure.md#17-operators-and-punctuation).

```kotlin
fun f(a: Int, b: Int) {
    val c = a &/ b                     // error: & alone is not a token
}
```

### compound-assignment-types

Section: [4.5.5](../04-conversions.md#455-increment-decrement-and-compound-assignment).

```kotlin
fun main() {
    var i: Int = 0
    var s: Int32 = 0
    var b: Byte = 0
    var d: Double = 0.0
    var f: Float = 1.0f
    i += s
    s += 1
    b++
    d += 1                             // Double + Int is a Double
    f += i                             // Float + Int is a Float
    println(b)                         // prints: 1
    println(d)                         // prints: 1.0
    println(f)                         // prints: 1.0
}
```

### compound-assignment-type-errors

Section: [4.5.5](../04-conversions.md#455-increment-decrement-and-compound-assignment).

```kotlin
fun f(n: Int) {
    var i: Int = 0
    var s: Int32 = 0
    var b: Byte = 0
    var x: Float = 1.0f
    s += i                             // error: Int32 + Int is an Int
    b += 1                             // error: Byte + Int32 is an Int32
    i += 0.5                           // error: Int + Double is a Double
    x += 1.0                           // error: Float + Double is a Double
    val xs = Array<Int32>(1)
    xs[0] += n                         // error: an Int
    val m = MutableMap<String, Int32>()
    m["a"] += n                        // error: an Int
}
```

### compound-assignment-to-nullable

Section: [4.5.5](../04-conversions.md#455-increment-decrement-and-compound-assignment), and [4.1](../04-conversions.md#41-terms).

```kotlin
fun maybe(): Int? = null

fun f() {
    var x: Int? = maybe()
    x += 1                             // error: the operand is nullable
    x++                                // error
}
```

### compound-assignment-in-lambda

Section: [4.5.5](../04-conversions.md#455-increment-decrement-and-compound-assignment), and [4.3](../04-conversions.md#43-implicit-conversions).

```kotlin
fun main() {
    var total: Int = 0
    val add = { x: Int32 -> total += x }
    add(5)
    add(3_000_000_000.toInt32Wrapping())
    println(total)                     // prints: -1294967291
}
```

### increment-of-floating-point-and-char

Section: [4.5.5](../04-conversions.md#455-increment-decrement-and-compound-assignment).

```kotlin
fun main() {
    var d = 0.5
    d++
    println(d)                         // prints: 1.5
    var f = 0.5f
    f--
    println(f)                         // prints: -0.5
    var c = 'a'
    c++
    println(c)                         // prints: b
}
```

### increment-of-char-out-of-range

Section: [4.5.5](../04-conversions.md#455-increment-decrement-and-compound-assignment), and [4.5.6](../04-conversions.md#456-arithmetic-on-char).

```kotlin
fun main() {
    var c = '\uFFFF'
    c++                                // panics
}
```

### char-arithmetic

Section: [4.5.6](../04-conversions.md#456-arithmetic-on-char).

```kotlin
fun main() {
    val digit: Int = '7' - '0'
    println(digit)                     // prints: 7
    println('a' + 1)                   // prints: b
    val i: Int32 = 2
    println('c' - i)                   // prints: a
    var c = 'a'
    c += 2
    println(c)                         // prints: c
}
```

### char-arithmetic-errors

Section: [4.5.6](../04-conversions.md#456-arithmetic-on-char).

```kotlin
fun f(c: Char, d: Char, b: Byte) {
    val a = 1 + c                      // error
    val e = c + d                      // error
    val g = c * 2                      // error
    val h = c + b                      // error: n must be an Int32 or an Int
    val k = c + 1.0                    // error
    val m: Int32 = c - d               // error: an Int
    var v = c
    v -= d                             // error: Char - Char is an Int
}
```

### char-arithmetic-out-of-range

Section: [4.5.6](../04-conversions.md#456-arithmetic-on-char).

```kotlin
fun main() {
    val c = '\u0000' - 1               // panics
}
```

## 4.6 Comparison and equality

### ordering-across-types

Section: [4.6.1](../04-conversions.md#461-ordering). In `16_777_217 > 16_777_216.0f`, both operands are 16777216 as a `Float`.

```kotlin
fun main() {
    val i: Int32 = 5
    println(i < 3_000_000_000)         // prints: true
    println(1 < 1.5)                   // prints: true
    println(1n < 2)                    // prints: true
    println(16_777_217 > 16_777_216.0f)   // prints: false
    val nan = 0.0 / 0.0
    println(nan < 1.0)                 // prints: false
    println(nan >= 1.0)                // prints: false
    println(-0.0 < 0.0)                // prints: false
    println('a' < 'b')                 // prints: true
}
```

### ordering-errors

Section: [4.6.1](../04-conversions.md#461-ordering).

```kotlin
fun f(a: Int?, c: Char, big: BigInt) {
    val b = a < 3                      // error: the operand is nullable
    val d = c < 98                     // error: Char with a numeric type
    val e = big < 1.5                  // error: BigInt with Double
}
```

### equality-of-integer-types

Section: [4.6.2](../04-conversions.md#462-equality), rule 1.

```kotlin
fun main() {
    val n: Int = 3
    val s: Int32 = 3
    val big = 3n
    val b: Byte = 3
    println(n == s)                    // prints: true
    println(big == n)                  // prints: true
    println(big == 3)                  // prints: true
    println(b == s)                    // prints: true
    println(s == 3_000_000_003)        // prints: false
}
```

### equality-of-nullable-numbers

Section: [4.6.2](../04-conversions.md#462-equality). The values come from functions, so that the static types stay nullable ([5.10.4](../05-expressions.md#5104-facts-from-other-constructs)).

```kotlin
fun some32(): Int32? = 3

fun some(): Int? = 3

fun main() {
    val a = some32()
    val b = some()
    println(a == b)                    // prints: true
    val c: Int32? = null
    val d: Int? = null
    println(c == d)                    // prints: true
    println(c == b)                    // prints: false
    println(c != 3)                    // prints: true
}
```

### equality-of-floating-point

Section: [4.6.2](../04-conversions.md#462-equality), rule 2.

```kotlin
fun main() {
    val nan = 0.0 / 0.0
    println(nan == nan)                // prints: false
    println(nan != nan)                // prints: true
    println(-0.0 == 0.0)               // prints: true
    println(0.5f == 0.5f)              // prints: true
}
```

### equality-errors

Section: [4.6.2](../04-conversions.md#462-equality), rule 3.

```kotlin
fun f(n: Int, x: Float, d: Double?, c: Char, b: Boolean) {
    val a = n == 3.0                   // error
    val e = x == 1.0                   // error: Float with Double
    val g = d == 1                     // error, although d is nullable
    val h = c == 97                    // error
    val k = b == 1                     // error
    val m = n.toDouble() == 3.0        // OK
}
```

### equality-of-char-and-boolean

Section: [4.6.2](../04-conversions.md#462-equality).

```kotlin
fun yes(): Boolean? = true

fun main() {
    val c: Char? = null
    println(c == 'a')                  // prints: false
    println('a' == 'a')                // prints: true
    val b = yes()
    println(b == true)                 // prints: true
}
```

### equality-after-smart-cast

Section: [4.6.2](../04-conversions.md#462-equality), [4.6.3](../04-conversions.md#463-equals-and-compareto), and [5.8.1](../05-expressions.md#581--and-). After the smart cast, the static type of `x` is `Int32`, and rule 1 of 4.6.2 applies. Before it, `==` uses `equals`, and an `Int32` is not equal to an `Int`.

```kotlin
fun small(): Int32 = 1

fun main() {
    val x: Any = small()
    println(x == 1)                    // prints: false
    if x is Int32 {
        println(x == 1)                // prints: true
    }
}
```

### equals-and-compareto

Section: [4.6.3](../04-conversions.md#463-equals-and-compareto).

```kotlin
fun small(): Int32 = 1

fun main() {
    val a: Any = 1
    val b: Any = small()
    println(a == b)                                    // prints: false
    val nan: Any = 0.0 / 0.0
    println(nan == nan)                                // prints: true
    println((0.0 / 0.0).equals(0.0 / 0.0))             // prints: true
    println((-0.0).equals(0.0))                        // prints: false
    println((-0.0).compareTo(0.0) < 0)                 // prints: true
    println((0.0 / 0.0).compareTo(1.0 / 0.0) > 0)      // prints: true
}
```

## 4.7 Bit operations

### bitwise-operations

Section: [4.7.1](../04-conversions.md#471-bitwise-operations).

```kotlin
fun main() {
    val b: Byte = -1
    val r: Int32 = b and 0xFF
    println(r)                         // prints: 255
    val h: Int32 = -1
    println(h and 0xFFFF_FFFF)         // prints: 4294967295
    println(0.inv())                   // prints: -1
    val i: Int32 = b.inv()
    println(i)                         // prints: 0
    println(6 xor 3)                   // prints: 5
    println((-1n) and 255)             // prints: 255
    println(5n.inv())                  // prints: -6
}
```

### bitwise-types

Section: [4.7.1](../04-conversions.md#471-bitwise-operations).

```kotlin
fun f(h: Int32, n: Int, b: Byte) {
    val a: Int32 = h and 0xFFFF_FFFF   // error: the literal does not fit in Int32, so the result is an Int
    val c: Int32 = h or n              // error: an Int
    val d: Byte = b and b              // error: an Int32
    val e = 1.0 and 1                  // error
    val g = true and 1                 // error
}
```

### boolean-operations-evaluate-both-operands

Section: [4.7.1](../04-conversions.md#471-bitwise-operations).

```kotlin
fun touch(): Boolean {
    println("touched")
    return true
}

fun main() {
    println(false and touch())         // prints: touched | false
    println(false && touch())          // prints: false
    println(true xor true)             // prints: false
}
```

### bitwise-precedence

Section: [4.7.1](../04-conversions.md#471-bitwise-operations), and [2.6.4](../02-syntax.md#264-expressions-and-precedence). An infix function binds more tightly than `==`, and less tightly than `+`.

```kotlin
fun main() {
    val x = 6
    println(x and 1 == 0)              // prints: true
    println(x and 3 + 4)               // prints: 6
}
```

### bitwise-is-not-a-statement

Section: [4.7.1](../04-conversions.md#471-bitwise-operations), and rule 1 of [6.3.1](../06-statements.md#631-permitted-expressions).

```kotlin
fun f(x: Int) {
    x and 1                            // error
    x shl 2                            // error
    x.inv()                            // error
}
```

### shifts

Section: [4.7.2](../04-conversions.md#472-shifts).

```kotlin
fun main() {
    println(1 shl 40)                  // prints: 1099511627776
    println(-8 shr 1)                  // prints: -4
    println(-1 ushr 60)                // prints: 15
    println((-8).shr(1))               // prints: -4
    val x: Int32 = 1
    println(x shl 31)                  // prints: -2147483648
    println(x shl 32)                  // prints: 1
    println(1 shl 64)                  // prints: 1
    val b: Byte = -1
    println(b ushr 28)                 // prints: 15
    val k: Int32 = 3
    println(1 shl k)                   // prints: 8
}
```

### shift-types

Section: [4.7.2](../04-conversions.md#472-shifts).

```kotlin
fun f(b: Byte, s: Short, k: Int32, d: Double) {
    val a: Int32 = s shl 1             // OK: the result is an Int32
    val c: Byte = b shl 1              // error: an Int32
    val e: Int32 = 1 shl k             // error: 1 is an Int, whatever the type of k
    val g: Int32 = 1 shl 3             // error: 1 is an Int
    val h = 1 shl b                    // error: the count must be an Int or an Int32
    val m = 1 shl 1.0                  // error
    val n = 1.0 shl 1                  // error
}
```

### bigint-shifts

Section: [4.7.2](../04-conversions.md#472-shifts).

```kotlin
fun main() {
    println(1n shl 100)                // prints: 1267650600228229401496703205376
    println((-7n) shr 1)               // prints: -4
    println(1n shl -1)                 // prints: 0
    println(8n shr -2)                 // prints: 32
    println(1n shl Int32.MIN_VALUE)    // prints: 0
    println((-1n) shl Int32.MIN_VALUE) // prints: -1
}
```

### bigint-shift-count-does-not-fit

Section: [4.7.2](../04-conversions.md#472-shifts).

```kotlin
fun main() {
    val a = 1n shl 3_000_000_000       // panics
}
```

### bigint-has-no-ushr

Section: [4.7.2](../04-conversions.md#472-shifts).

```kotlin
val a = 1n ushr 1                      // error
```

## 4.8 Indices and array sizes

### index-types

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 1.

```kotlin
fun f(xs: Array<Int>, i: Int32, b: Byte, d: Double) {
    val a = xs[i]                      // OK: widened
    val c = xs[b]                      // error
    val e = xs[d]                      // error
    val g = "abc"[b]                   // error
    val h = Array<Int>(i)              // OK: widened
}
```

### index-is-checked-in-64-bits

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 2. The lower 32 bits of 2^32 are zero.

```kotlin
fun main() {
    val xs = Array<Int>(3)
    println(xs[0])                     // prints: 0
    val a = xs[4_294_967_296]          // panics
}
```

### string-index-is-checked-in-64-bits

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 2.

```kotlin
fun main() {
    val c = "abc"[4_294_967_297]       // panics
}
```

### negative-index

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 2.

```kotlin
fun main() {
    val xs = Array<Int>(3)
    val a = xs[-1]                     // panics
}
```

### index-check-in-assignment

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 2, and [6.4.2](../06-statements.md#642-simple-assignment).

```kotlin
fun main() {
    val xs = Array<Int>(3)
    xs[4_294_967_296] = 1              // panics
}
```

### index-check-in-compound-assignment

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 2, and [6.4.4](../06-statements.md#644-compound-assignment).

```kotlin
fun main() {
    val xs = Array<Int>(3)
    xs[4_294_967_296] += 1             // panics
}
```

### index-check-in-increment

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 2.

```kotlin
fun main() {
    val xs = Array<Int>(3)
    val i = 4_294_967_298
    xs[i]++                            // panics
}
```

### index-check-in-lambda

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), rule 2.

```kotlin
fun main() {
    val xs = Array<Int>(3) { i -> i * 10 }
    val get = { i: Int -> xs[i] }
    println(get(2))                    // prints: 20
    println(get(4_294_967_298))        // panics
}
```

### java-int-parameter-is-not-an-index

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes).

```kotlin
fun f(list: java.util.List<String>, i: Int) {
    val a = list.get(i)                // error: the parameter is an Int32
    val b = list.get(i.toInt32())      // OK
    val c = list.get(list.size() - 1)  // OK: Int32 - Int32 is an Int32
    val d = list.get(0)                // OK: the literal is an Int32
}
```

### map-key-of-type-int32

Section: [4.8](../04-conversions.md#48-indices-and-array-sizes), and [5.4.5](../05-expressions.md#545-index-expressions). The expected type of a map key is the key type, so an `Int` is not converted.

```kotlin
fun f(m: MutableMap<Int32, String>, n: Int) {
    val a = m[1]                       // OK: the literal is an Int32
    val b = m[n]                       // error
}
```

## Constants

### constant-arithmetic

Section: [4.5](../04-conversions.md#45-arithmetic), and [7.6.3](../07-declarations.md#763-constants).

```kotlin
const val Q = -7 / 2
const val W = Int.MAX_VALUE &+ 1
const val C = 'a' + 1
const val M: Int32 = 1 + 2

fun main() {
    println(Q)                         // prints: -3
    println(W == Int.MIN_VALUE)        // prints: true
    println(C)                         // prints: b
    println(M)                         // prints: 3
}
```

### constant-errors

Section: [4.5](../04-conversions.md#45-arithmetic), and [7.6.3](../07-declarations.md#763-constants).

```kotlin
const val A = Int.MAX_VALUE + 1        // error: overflows
const val B = 1 / 0                    // error
const val C = 5.toInt32()              // error: a call is not a constant expression
const val D: Int32 = 1 shl 3           // error: 1 shl 3 is an Int
```
