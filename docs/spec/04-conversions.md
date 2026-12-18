# 4. Conversions and arithmetic

This chapter specifies the types of numeric literals, the conversions between numeric types, and the meaning of the operators on the numeric types, `Char`, and `Boolean`.

The following related topics are specified elsewhere: the form of literals ([1.8](01-lexical-structure.md#18-literals)), the precedence of operators ([2.6.4](02-syntax.md#264-expressions-and-precedence)), the values and representation of the numeric types ([3.2.1](03-types.md#321-numeric-types)), the order of evaluation, overload resolution, operators on other types, and user-defined operators (chapter 5), assignment (chapter 6), constants declared with `const` (chapter 7), and panics (chapter 9).

## 4.1 Terms

- The *integer types* are `Byte`, `Short`, `Int32`, `Int`, and `BigInt`. All of them except `BigInt` are *fixed-width*.
- The *floating-point types* are `Float` and `Double`.
- The *numeric types* are the integer types and the floating-point types. `Char` and `Boolean` are not numeric types.
- A value *fits* in a type if it is one of the values of that type.
- The expected type of an expression is the type required by its context, such as the declared type of the variable that it initializes. It is defined in chapter 5, together with the contexts that provide one.

The operators in this chapter require operands of non-null types, except where [4.6](#46-comparison-and-equality) says otherwise. They are not available for a value whose static type is only `Number`, `Comparable<T>`, or a type parameter, except that `Comparable<T>` provides comparison (chapter 5).

## 4.2 Numeric literals

### 4.2.1 Literal expressions

An *integer literal expression* is one of the following:

1. an integer literal without the suffix `n`
2. an integer literal expression in parentheses
3. the prefix operator `-` or `+` applied to an integer literal expression
4. `+`, `-`, `*`, `/`, or `%` applied to two integer literal expressions

Its value is computed at compile time with exact integer arithmetic of unlimited size. `/` and `%` have the meaning given in [4.5.2](#452-integer-arithmetic), and dividing by zero is a compile-time error.

The rules in [4.2.2](#422-the-type-of-an-integer-literal-expression) apply to a *maximal* integer literal expression, that is, one that is not part of a larger one. Only its final value must fit in its type: `9223372036854775807 + 1 - 1` is permitted. Therefore the smallest `Int` can be written as an ordinary negative number:

```kotlin
val a = -9223372036854775808          // OK: the value is -2^63
val b = 9223372036854775807 + 1       // error: the value does not fit in Int
val c = -9223372036854775808.abs()    // error: "-" applies to the result of the call,
                                      // and 9223372036854775808 alone does not fit in Int
```

### 4.2.2 The type of an integer literal expression

The type is determined by the first of the following rules that applies:

1. If the expected type is an integer type `T`, or `T?` for an integer type `T`, the type is `T`.
2. If the expression is an operand of a binary operator of [4.5](#45-arithmetic), [4.6](#46-comparison-and-equality), or [4.7.1](#471-bitwise-operations), and the other operand is not an integer literal expression and has the type `T` or `T?`, where `T` is as follows:
   - if `T` is `BigInt`, the type is `BigInt`
   - if `T` is `Byte`, `Short`, or `Int32`, the type is `Int32` if the value fits in `Int32`, and `Int` otherwise
3. Otherwise, the type is `Int`.

If the value does not fit in the type so determined, it is a compile-time error.

The operators do not provide an expected type for their operands. If both operands are integer literal expressions, but the whole is not one, as in `1 == 2`, `1 &+ 2`, and `1 and 2`, both therefore have type `Int`.

**[Provisional]** Rules 1 and 2 for `Byte`, `Short`, and `Int32`.

An integer literal expression never has a floating-point type. `val x: Double = 1` is a compile-time error, as in Kotlin. Write `1.0`. This applies to hexadecimal and binary literals as well: `0xFFFF_FFFF_FFFF_FFFF` denotes 2^64 - 1, and does not fit in `Int`.

```kotlin
val n = 10_000_000_000          // Int
val x: Int32 = 5                // Int32
val y: Int32 = 10_000_000_000   // error: does not fit in Int32
val b: Byte = -128              // Byte
val s: Byte = 128               // error: does not fit in Byte
val big: BigInt = 10_000_000_000_000_000_000   // BigInt
val bad = 10_000_000_000_000_000_000           // error: does not fit in Int

val p = x + 1                   // Int32: the literal is an Int32
val q = x + 10_000_000_000      // Int: the literal does not fit in Int32
val any: Any = 1                // Int
```

### 4.2.3 Other numeric literals

A literal with the suffix `n` has type `BigInt`. A floating-point literal has type `Double`, or `Float` if it has the suffix `f` or `F`. The expected type has no effect on these types: `val x: Int = 1n` and `val y: Float = 1.5` are compile-time errors.

An implementation MUST NOT create a new object each time a `BigInt` literal, or an integer literal expression of type `BigInt` ([4.2.2](#422-the-type-of-an-integer-literal-expression)), is evaluated. It creates the object at most once for each occurrence in the source code. This applies, for example, to the `1` in `big + 1`.

## 4.3 Implicit conversions

Apart from the conversions that are part of the operators in this chapter, and subject to rule 7 below, Garlic has one implicit conversion between numeric types:

> **Widening.** If the expected type of an expression is `Int` or `Int?`, and the type of the expression is `Int32`, its value is converted to `Int`. The numeric value does not change.

Rules:

1. Widening applies wherever there is an expected type: initializers, assignments, arguments, return values, and the branches of an `if` or `when`, for example. It also applies to the branches of an expression without an expected type, if step 2 of [3.13](03-types.md#313-common-supertype) determines that their common supertype is `Int` or `Int?`.
2. Widening applies to a value, not to a type that contains `Int32`. `List<Int32>` is not converted to `List<Int>`, `Array<Int32>` is not converted to `Array<Int>`, and `() -> Int32` is not converted to `() -> Int`.
3. **[Provisional]** `Int32?` is not converted to `Int?`. Write `x?.toInt()`.
4. Widening applies only if the expected type is `Int` or `Int?` itself. If the expected type is a supertype such as `Any` or `Number`, the value remains an `Int32` ([3.11.2](03-types.md#3112-boxed-values)).
5. `Int` is not implicitly converted to `Int32`, and `Byte` and `Short` are not implicitly converted to any other type. Write `x.toInt32()` or `x.toInt()`.
6. **[Provisional]** Apart from rule 7, no other conversion between numeric types is implicit. In particular, `Int` is not converted to `Double`, and `Float` is not converted to `Double`.
7. **[Open]** Whether `Int32` and `Int` are implicitly converted to `BigInt` where a `BigInt` is expected is not yet decided. Integer literal expressions ([4.2.2](#422-the-type-of-an-integer-literal-expression)) and the operands of operators ([4.5.1](#451-operand-types-and-result-types)) are not affected.

How widening affects the choice between overloads, and the inference of type arguments, is specified in chapter 5.

```kotlin
val list: java.util.List<String> = ...
val a = list.size()            // Int32: there is no expected type
val m: Int = list.size()       // Int: widened
val o: Int? = list.size()      // Int?: widened
val any: Any = list.size()     // an Int32
val t: Int32 = m               // error: write m.toInt32()
val d: Double = m              // error: write m.toDouble()
```

## 4.4 Explicit conversions

### 4.4.1 Conversions between numeric types

Every numeric type has the member functions `toByte()`, `toShort()`, `toInt32()`, `toInt()`, `toBigInt()`, `toFloat()`, and `toDouble()`. The return type is the type in the name. Their results are as follows:

| From | To | Result |
| --- | --- | --- |
| integer type | integer type | the same value. If it does not fit, the conversion panics |
| integer type | floating-point type | the nearest value of the type, ties to even |
| floating-point type | integer type | the value rounded toward zero. If the operand is NaN or infinite, or the rounded value does not fit, the conversion panics |
| `Float` | `Float`, `Double` | the same value |
| `Double` | `Double` | the same value |
| `Double` | `Float` | the nearest value of the type, ties to even |

**[Provisional]** The conversions from or to `Byte`, `Short`, `Float`, and `Double`.

For conversions to a floating-point type, "nearest" is the IEEE 754 rounding to nearest. The result is an infinity if the operand is too large, which is possible from `BigInt` and from `Double`. Conversions to a floating-point type never panic.

A conversion that can never fail, such as `toInt32()` on an `Int32`, is permitted. An implementation MAY warn about it.

```kotlin
3_000_000_000.toInt32()      // panics
200.toByte()                 // panics
3.99.toInt()                 // 3
(-3.99).toInt()              // -3
(0.0 / 0.0).toInt()          // panics
1e30.toInt()                 // panics
1e30.toBigInt()              // 1000000000000000019884624838656
```

### 4.4.2 Wrapping conversions

`Short`, `Int32`, `Int`, and `BigInt` have conversions to the narrower fixed-width types that keep only the low-order bits, and never panic. `T` can be `Byte`, `Short`, `Int32`, or `Int`, and the function `toTWrapping()` is a member of each integer type that is wider than `T`: for example, `Int` has `toByteWrapping()`, `toShortWrapping()`, and `toInt32Wrapping()`.

The result is the value of `T` that is congruent to the operand modulo 2^w, where w is the width of `T` in bits.

```kotlin
200.toByteWrapping()                        // -56
(h xor (h ushr 32)).toInt32Wrapping()       // a typical hashCode() for an Int h
```

### 4.4.3 Conversions of `Char`

**[Provisional]** `Char` is not converted implicitly to or from any type.

- The property `code` of `Char` is the value of the code unit, from 0 to 65535, as an `Int`.
- `Int32` and `Int` have the member function `toChar()`. It panics if the value is not from 0 to 65535.

`'7'.code` is 55. The conversion of a digit character to its numeric value is part of the standard library.

### 4.4.4 Other conversions

- `as` and `as?` never convert a numeric value. They only test its type ([3.11.2](03-types.md#3112-boxed-values), chapter 5).
- There are no conversions between `Boolean` and the numeric types. Write `if b { 1 } else { 0 }` or `n != 0`.
- The conversions from `String` to numeric types can fail because of their input, so they return a `Result`. They are specified in the standard library specification.

## 4.5 Arithmetic

### 4.5.1 Operand types and result types

For the binary operators `+`, `-`, `*`, `/`, and `%` on numeric types, both operands are first converted to a common type, the *operation type*. The operation is performed in that type, and the result has that type. The operation type is determined by the first of the following rules that applies:

1. If one operand is a `BigInt`, the other MUST be of an integer type, and the operation type is `BigInt`. `BigInt` combined with `Float` or `Double` is a compile-time error.
2. If one operand is a `Double`, the operation type is `Double`.
3. If one operand is a `Float`, the operation type is `Float`.
4. If one operand is an `Int`, the operation type is `Int`.
5. Otherwise, both operands are `Byte`, `Short`, or `Int32`, and the operation type is `Int32`.

| | `Byte`, `Short`, `Int32` | `Int` | `BigInt` | `Float` | `Double` |
| --- | --- | --- | --- | --- | --- |
| **`Byte`, `Short`, `Int32`** | `Int32` | `Int` | `BigInt` | `Float` | `Double` |
| **`Int`** | `Int` | `Int` | `BigInt` | `Float` | `Double` |
| **`BigInt`** | `BigInt` | `BigInt` | `BigInt` | error | error |
| **`Float`** | `Float` | `Float` | error | `Float` | `Double` |
| **`Double`** | `Double` | `Double` | error | `Double` | `Double` |

**[Provisional]** The operation types for `Int32` with `Int32` or `Int`, for combinations that include `Float`, and for combinations of an integer type with `Double`. That `Int` with `Int` gives `Int`, that `Byte` and `Short` with each other or with `Int32` give `Int32`, and that `BigInt` can be combined with `Int32` and `Int`, is decided.

The operands are converted as by the functions in [4.4.1](#441-conversions-between-numeric-types). These conversions never panic, but converting an `Int` or `Int32` to a floating-point type can round it.

The expected type of the result has no effect on the operation type, except for integer literal expressions. In the following example the multiplication is performed in `Int32`, and panics, although an `Int` is expected:

```kotlin
val a: Int32 = 100_000
val b: Int = a * a             // panics: 10^10 does not fit in Int32
val c: Int = a.toInt() * a     // OK: 10_000_000_000
```

### 4.5.2 Integer arithmetic

In the fixed-width types, the result of every operation is the exact mathematical result. If that does not fit in the operation type, the operation *overflows*, and panics. `BigInt` operations do not overflow.

| Operation | Exact result | Panics |
| --- | --- | --- |
| `a + b`, `a - b`, `a * b` | the sum, difference, or product | on overflow |
| `a / b` | the quotient, rounded toward zero | if `b` is 0; on overflow, which happens only for the smallest value of the type divided by -1 |
| `a % b` | `a - b * q`, where `q` is the exact quotient rounded toward zero | if `b` is 0 |
| `-a` | the negated value | on overflow, which happens only for the smallest value of the type |
| `+a` | the value of `a` | never |

The result of `%` is zero or has the sign of `a`. The smallest value of a type `% -1` is 0, and does not panic.

The type of `-a` and `+a` is the type of `a`, except that it is `Int32` if `a` is a `Byte` or `Short`.

The following rules do not apply within an integer literal expression, which is computed as specified in [4.2.1](#421-literal-expressions).

1. The checks apply to every form of the operation, including compound assignment and `++` ([4.5.5](#455-increment-decrement-and-compound-assignment)), and wherever the operation occurs.
2. Each operation is checked separately. `a + b - b` panics if `a + b` overflows, even if the final result would fit. An implementation MAY combine or omit checks only if the program's observable behavior does not change.
3. There is no option that turns the checks off for a whole program. Use the wrapping operators ([4.5.4](#454-wrapping-arithmetic)) where wrapping is intended.
4. If an implementation can determine at compile time that an operation always panics, it SHOULD warn.
5. A `BigInt` operation whose result exceeds the limits of `java.math.BigInteger` panics.

```kotlin
Int.MAX_VALUE + 1      // panics
7 / 2                  // 3
-7 / 2                 // -3
-7 % 3                 // -1
7 % -3                 // 1
```

### 4.5.3 Floating-point arithmetic

The operations on `Float` and `Double` are those of IEEE 754 for binary32 and binary64, rounding to nearest with ties to even. They never panic. Dividing by zero gives an infinity or NaN.

`a % b` is not the IEEE 754 remainder. Its result is the exact value of `a - b * q`, where `q` is the exact quotient `a / b` rounded toward zero, as in Java and Kotlin. The result has the sign of `a`. If `a` or `b` is NaN, `a` is infinite, or `b` is zero, the result is NaN. If `a` is finite and `b` is infinite, the result is `a`.

`-a` reverses the sign, including the sign of zero: `-0.0` is negative zero. `+a` is `a`.

An implementation MUST NOT use a higher precision for intermediate results, and MUST NOT fuse a multiplication and an addition into one operation.

### 4.5.4 Wrapping arithmetic

The operators `&+`, `&-`, and `&*` are defined for the fixed-width integer types. The operation type is determined as in [4.5.1](#451-operand-types-and-result-types), so it is always `Int32` or `Int`. The result is the value of the operation type that is congruent to the exact result modulo 2^32 or 2^64. These operators never panic.

Using them with a `BigInt` or floating-point operand is a compile-time error. There are no wrapping forms of `/`, `%`, unary `-`, `++`, and `--`. `0 &- a` is the wrapping negation of `a`.

```kotlin
val h = hash &* 31 &+ c
Int.MAX_VALUE &+ 1     // Int.MIN_VALUE
```

### 4.5.5 Increment, decrement, and compound assignment

For a variable `x` of the numeric type `T`, `++` and `--` add and subtract 1, and the result has type `T`. For an integer type, they panic if the exact result does not fit in `T`. For `Float` and `Double`, the operation is the addition or subtraction of the value 1 of type `T`: for a `Float`, `x + 1.0f` and `x - 1.0f`. It never panics. `++` and `--` are also defined for `Char`, as `x + 1` and `x - 1` ([4.5.6](#456-arithmetic-on-char)). **[Provisional]** `++` and `--` on `Char`. The value of the expressions `x++` and `++x` is specified in chapter 5.

The compound assignment `a op= b`, where `op` is `+`, `-`, `*`, `/`, `%`, `&+`, `&-`, or `&*`, means `a = a op b` for the types in this chapter, except that the parts of `a` are evaluated only once (chapter 6). No conversion is added: the type of `a op b` MUST be assignable to `a`, taking into account the implicit conversion in [4.3](#43-implicit-conversions).

```kotlin
var i: Int = 0
var s: Int32 = 0
var b: Byte = 0
i += s           // OK: Int + Int32 is an Int
s += 1           // OK: the literal is an Int32
s += i           // error: Int32 + Int is an Int
b++              // OK: panics if b is 127
b += 1           // error: Byte + Int32 is an Int32
i += 0.5         // error: Int + Double is a Double
```

### 4.5.6 Arithmetic on `Char`

The following operations are defined, where `c` and `d` are of type `Char`, and `n` is of type `Int32` or `Int`:

| Operation | Type | Result |
| --- | --- | --- |
| `c + n`, `c - n` | `Char` | the code unit with the value `c.code + n` or `c.code - n`. Panics if that is not from 0 to 65535 |
| `c - d` | `Int` | `c.code - d.code` |

Other arithmetic operations on `Char`, such as `n + c` and `c + d`, are compile-time errors.

```kotlin
val digit = '7' - '0'       // 7, an Int
val next = 'a' + 1          // 'b'
```

## 4.6 Comparison and equality

### 4.6.1 Ordering

`<`, `<=`, `>`, and `>=` are defined for every combination of numeric types that has an operation type in [4.5.1](#451-operand-types-and-result-types). The operands are converted to the operation type and compared. For floating-point types, the comparison is that of IEEE 754: every ordering comparison with NaN is `false`, and `-0.0` and `0.0` are equal.

Two `Char` values are compared by the values of their code units. `Char` cannot be compared with a numeric type.

### 4.6.2 Equality

Rules 1 to 3 apply if the static types of both operands of `==` are numeric types, or nullable numeric types. `a != b` is `!(a == b)`.

1. If both types are integer types, even different ones, the operands are converted to the operation type and compared by value.
2. If both are `Float`, or both are `Double`, they are compared as in IEEE 754: NaN is not equal to anything, including itself, and `-0.0 == 0.0` is `true`.
3. Every other combination, such as `Int` with `Double`, or `Float` with `Double`, is a compile-time error, even if the types are nullable. Convert one operand explicitly.

If a type is nullable, `null` is equal only to `null`, and the rules above apply to values other than `null`.

`Char` can be compared with `Char`, and `Boolean` with `Boolean`, by value. Comparing `Char` or `Boolean` with a numeric type is a compile-time error. Both rules also apply if either type is nullable, with `null` equal only to `null`.

```kotlin
val n: Int = 3
val s: Int32 = 3
val big = 3n
n == s            // true
big == n          // true
big == 3          // true
n == 3.0          // error
n < 3.5           // true
0.0 / 0.0 == 0.0 / 0.0    // false
```

### 4.6.3 `equals` and `compareTo`

If [4.6.2](#462-equality) does not apply to the operands of `==`, for example because the static type of one of them is `Any` or a type parameter, the meaning of `==` is specified in chapter 5, and is based on `equals`. `equals` and `compareTo` differ from the operators in the following ways, as in Kotlin:

1. `equals` is `false` for values of different numeric types. An `Int32` 1 and an `Int` 1 that are both held as `Any` are not equal.
2. For `Float` and `Double`, `equals` treats NaN as equal to itself, and `-0.0` as different from `0.0`.
3. For `Float` and `Double`, `compareTo` orders `-0.0` before `0.0`, and NaN after every other value.

This makes these values usable as keys in hash tables and in sorted collections.

## 4.7 Bit operations

### 4.7.1 Bitwise operations

`and`, `or`, and `xor` are infix functions, and `inv()` is a function without arguments. They operate on the two's complement representation of the integers. For `BigInt`, the representation is regarded as extended with an unlimited number of sign bits.

The operation type of `and`, `or`, and `xor` is determined as in [4.5.1](#451-operand-types-and-result-types), including for integer literal expressions. The type of `x.inv()` is that of `-x`. Floating-point operands are compile-time errors. Bitwise operations on fixed-width types never panic. For `BigInt`, rule 5 of [4.5.2](#452-integer-arithmetic) applies.

Converting a negative `Int32` to `Int` fills the upper 32 bits with ones. A mask removes them:

```kotlin
val b: Byte = -1
b and 0xFF                   // 255, an Int32
val h: Int32 = -1
h and 0xFFFF_FFFF            // 4294967295, an Int: the literal does not fit in Int32
```

`Boolean` also has `and`, `or`, and `xor`. Unlike `&&` and `||`, they always evaluate both operands. The negation of a `Boolean` is `!`.

### 4.7.2 Shifts

`shl`, `shr`, and `ushr` are infix functions. In `x shl n`:

1. `x` is of an integer type. The type of the result is that of `-x`: the type of `x`, or `Int32` if `x` is a `Byte` or `Short`. It does not depend on the type of `n`. A `Byte` or `Short` is converted to `Int32`, which preserves its value, before it is shifted.
2. `n` is of type `Int`, and an `Int32` is widened.
3. Rule 2 of [4.2.2](#422-the-type-of-an-integer-literal-expression) does not apply to `x` or `n`. Therefore `1 shl k` is an `Int`, even if `k` is an `Int32`.

| Operation | Result |
| --- | --- |
| `x shl n` | the bits of `x` moved `n` positions toward the high-order end. Zeros are filled in. Bits moved out are discarded |
| `x shr n` | the bits moved toward the low-order end. Copies of the sign bit are filled in |
| `x ushr n` | the bits moved toward the low-order end. Zeros are filled in |

Shifts of fixed-width types never panic, even if `shl` discards bits that change the value.

For a fixed-width type, only the low-order bits of `n` are used, as in Java and Kotlin: 5 bits if the result is an `Int32`, and 6 bits if it is an `Int`. `1 shl 64` is therefore 1. An implementation SHOULD warn if `n` is an integer literal expression that is negative, or not less than the width of the result type.

For `BigInt`, `x shl n` is `x` multiplied by 2^n, and `x shr n` is `x` divided by 2^n and rounded toward negative infinity. If `n` is negative, the operation shifts by `-n` in the other direction. If `n` itself does not fit in `Int32`, the operation panics; `-n` need not fit. Rule 5 of [4.5.2](#452-integer-arithmetic) also applies. `BigInt` has no `ushr`.

```kotlin
1 shl 40              // 1099511627776
-8 shr 1              // -4
-1 ushr 60            // 15
(-8).shr(1)           // -4
```

## 4.8 Indices and array sizes

The index of an array or a `String`, and the size of an array, have type `Int`, although the JVM uses 32-bit values for them.

1. An `Int32` is widened to `Int`, by [4.3](#43-implicit-conversions). Other numeric types are compile-time errors.
2. Indexing panics if the index is not from 0 to the length minus 1. The check applies to the full 64-bit value. An implementation MUST NOT discard the upper bits of an index before checking it.
3. The size of a new array is specified in [3.4.4](03-types.md#344-creation).

An argument for a parameter of a Java method is not an index. If the parameter has the Java type `int`, its type is `Int32`, and an `Int` must be converted explicitly:

```kotlin
xs[i]                        // OK: i is an Int
xs[4_294_967_296]            // panics: not treated as xs[0]
list.get(i)                  // error, unless an overload that accepts an Int is available
list.get(i.toInt32())        // OK
list.get(list.size() - 1)    // OK: Int32 - Int32 is an Int32
```

## 4.9 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| `Int` | 32 bits | 64 bits. The 32-bit type is `Int32` |
| integer overflow | wraps | panics. `&+`, `&-`, `&*` wrap |
| `Long.toInt()` and similar | discards the upper bits | panics if the value does not fit. `toInt32Wrapping()` discards the bits |
| `Double.toInt()` | NaN gives 0, and values out of range give the nearest bound | panics |
| `Int` to `Long` where a `Long` is expected | explicit | `Int32` to `Int` is implicit |
| `==` on different integer types | compile-time error | compares the values |
| `Char` arithmetic out of range | wraps | panics |
| type of `Char - Char`, `Char.code` | 32 bits | `Int`, 64 bits |
