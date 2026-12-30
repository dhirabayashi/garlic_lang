# 3. Types

This chapter specifies the types of Garlic, the subtype relation between them, and how each type is represented on the JVM. The syntax of types is specified in [2.5](02-syntax.md#25-types).

The following related topics are specified elsewhere: implicit and explicit conversions and arithmetic (chapter 4), smart casts and the types of expressions (chapter 5), class declarations (chapter 7), the types given to Java declarations (chapter 8), and the members of the built-in types (the standard library specification).

## 3.1 Overview

Garlic is statically typed. Every expression has a type that is known at compile time.

The types are:

- class and interface types, including the built-in types ([3.2](#32-built-in-types)) and array types ([3.4](#34-array-types))
- function types ([3.6](#36-function-types))
- type parameters ([3.8](#38-type-parameters-and-generics))
- nullable types `T?` ([3.3](#33-nullable-types))
- intersection types, which cannot be written in source code ([3.10](#310-intersection-types))

### 3.1.1 Primitive and reference types

The types `Byte`, `Short`, `Int32`, `Int`, `Float`, `Double`, `Boolean`, and `Char` are *primitive types*. Every other type, except a type parameter, is a *reference type*. In particular, `Int?`, `String`, `BigInt`, and `Array<Int>` are reference types.

A type parameter is neither a primitive type nor a reference type until it is substituted. A type parameter is *possibly primitive* if at least one primitive type satisfies all of its bounds. For example, `T` and `T : Comparable<T>` are possibly primitive, and `T : CharSequence` is not.

The distinction affects only representation, and the array rules in [3.4](#34-array-types). In all other respects primitive types behave as ordinary class types: they have members, they are subtypes of `Any`, and they can be type arguments.

### 3.1.2 Type names

The built-in types in this chapter can be used without an import. The rules for resolving a type name to a declaration are specified in chapter 7.

The number of type arguments MUST equal the number of type parameters of the class, except where [3.8.5](#385-omitted-type-arguments) permits omitting them. Garlic has no raw types: `List` alone is not a type.

## 3.2 Built-in types

### 3.2.1 Numeric types

| Type | Values | JVM type | JVM type when boxed |
| --- | --- | --- | --- |
| `Byte` | integers from -2^7 to 2^7 - 1 | `byte` | `java.lang.Byte` |
| `Short` | integers from -2^15 to 2^15 - 1 | `short` | `java.lang.Short` |
| `Int32` | integers from -2^31 to 2^31 - 1 | `int` | `java.lang.Integer` |
| `Int` | integers from -2^63 to 2^63 - 1 | `long` | `java.lang.Long` |
| `Float` | IEEE 754 binary32 | `float` | `java.lang.Float` |
| `Double` | IEEE 754 binary64 | `double` | `java.lang.Double` |
| `BigInt` | all integers, limited only by the implementation of `java.math.BigInteger` | `java.math.BigInteger` | (reference type) |

Rules:

1. `Int` is the default integer type, and is 64 bits wide. There are no unsigned integer types.
2. No numeric type is a subtype of another. That an `Int32` can be used where an `Int` is required is a conversion (chapter 4), not subtyping. Therefore `List<Int32>` is not a subtype of `List<Int>`.
3. `BigInt` is the same type as `java.math.BigInteger`. No wrapper object is created.
4. The compiler provides the following names for the numeric types other than `BigInt`, and for `Char` ([5.4.1](05-expressions.md#541-)), as in Kotlin. They are constants ([7.6.3](07-declarations.md#763-constants)):
   - `Byte`, `Short`, `Int32`, `Int`, and `Char`: `MIN_VALUE` and `MAX_VALUE`, the smallest and the largest value of the type, for example `Int32.MIN_VALUE` and `Char.MAX_VALUE`
   - `Char` also: `MIN_HIGH_SURROGATE`, `MAX_HIGH_SURROGATE`, `MIN_LOW_SURROGATE`, `MAX_LOW_SURROGATE`, `MIN_SURROGATE`, and `MAX_SURROGATE`, the bounds of the ranges of surrogate code units
   - `Float` and `Double`: `MIN_VALUE`, the smallest positive value; `MAX_VALUE`, the largest finite value; `POSITIVE_INFINITY`; `NEGATIVE_INFINITY`; and `NaN`
   - each of these types: `SIZE_BITS` and `SIZE_BYTES`, the width of its JVM type in bits and in bytes, as an `Int`

   `BigInt` has no such names. Its static members are those of `java.math.BigInteger`.

**[Provisional]** The set of basic types other than `Int`, `Int32`, `BigInt`, and `String`, that is, `Byte`, `Short`, `Float`, `Double`, `Boolean`, and `Char`, and their properties in this chapter, are expected to be reviewed. That a `Char` is one UTF-16 code unit is decided.

### 3.2.2 `Boolean`

`Boolean` has exactly two values, `true` and `false`. Its JVM type is `boolean` (boxed: `java.lang.Boolean`). There is no conversion between `Boolean` and the numeric types.

### 3.2.3 `Char`

A `Char` is one UTF-16 code unit, from U+0000 to U+FFFF, including surrogates. Its JVM type is `char` (boxed: `java.lang.Character`). `Char` is not a numeric type. A code point outside the Basic Multilingual Plane is represented by two `Char` values.

### 3.2.4 `String`

`String` is the same type as `java.lang.String`: an immutable sequence of UTF-16 code units. Indexing a string yields a `Char`, that is, a code unit and not a code point.

### 3.2.5 `Any`

`Any` is the supertype of every non-null type. It is the same type as `java.lang.Object`. Its members are:

```kotlin
open fun equals(other: Any?): Boolean
open fun hashCode(): Int32
open fun toString(): String
```

`hashCode` returns `Int32`, not `Int`, because it is the Java method `int hashCode()`, and Java `int` always corresponds to `Int32`. For the same reason, `compareTo` of `Comparable` returns `Int32`.

The other members of `java.lang.Object`, such as `wait` and `getClass`, are not members of `Any`. Which of them can be accessed is specified in [8.2.1](08-java-interop.md#821-access).

### 3.2.6 `Unit`

`Unit` has exactly one value, also written `Unit`. It is the type of functions that return no useful value. A function whose return type is `Unit` is compiled to a JVM method that returns `void`. Where `Unit` is used as a value, for example as a type argument, it is represented by a reference to the single `Unit` object.

A function that returns `Unit` can override a function whose return type is, for example, a type parameter. A call through the overridden function then yields the `Unit` object, not `null`.

### 3.2.7 `Nothing`

`Nothing` has no values. It is a subtype of every type. An expression of type `Nothing`, such as `return` or a call of `panic`, never completes normally.

`Nothing?` has exactly one value, `null`, and is the type of the literal `null`.

The JVM type of `Nothing` and `Nothing?` is `java.lang.Void`. This includes the return type of a function that returns `Nothing`.

### 3.2.8 Supertypes of the built-in types

In addition to `Any`, the built-in types have the following supertypes.

| Type | Supertypes |
| --- | --- |
| `Byte`, `Short`, `Int32`, `Int`, `Float`, `Double`, `BigInt` | `Number`, `Comparable<Self>` |
| `Boolean`, `Char` | `Comparable<Self>` |
| `String` | `CharSequence`, `Comparable<String>` |

Here `Self` stands for the type itself: `Int` is a subtype of `Comparable<Int>`. `Number`, `Comparable<in T>`, and `CharSequence` are the same types as `java.lang.Number`, `java.lang.Comparable`, and `java.lang.CharSequence`. All the types in the left column except `BigInt` are final. `BigInt` is treated as final: a class that extends it is a compile-time error.

These are the only supertypes that this chapter takes into account. Passing a built-in type where Java expects `java.io.Serializable` is specified in [8.1.2](08-java-interop.md#812-mapping-of-types).

## 3.3 Nullable types

For every type `T`, `T?` is the type whose values are the values of `T` and `null`.

Rules:

1. If `T` is already nullable, `T?` is the same type as `T`.
2. `null` is not a value of any non-null type. The type system guarantees this for values that originate in Garlic code. Values that come from Java are checked as specified in [8.2.6](08-java-interop.md#826-null-checks) and [8.4.9](08-java-interop.md#849-null-checks-of-arguments). Some are not checked, and can be `null` in spite of their type, for example the elements of arrays, values that Java code returns from an override of a Garlic function or from a function value, and values that Java code passes for a type parameter. A property that is read before it is initialized can be `null` too ([7.6.2](07-declarations.md#762-top-level-properties), [7.7.3](07-declarations.md#773-initialization)).
3. There are no platform types. The type of every expression, including a call of a Java method, is either nullable or not.
4. A member of `T` cannot be accessed directly through an expression of type `T?`. Use `?.`, `?:`, `!!`, or a smart cast (chapter 5). Members of `T?` itself, such as extension functions with a nullable receiver, can be accessed.

For a primitive type `P`, `P?` is represented by a reference to the boxed type, or `null`. `Int?` is represented as `java.lang.Long`.

A type is *nullable* if `null` can be one of its values: `T?` for any `T`. A type is *non-null* if `null` is never one of its values. Every type that is not nullable is non-null, except a type parameter `T` without a non-null bound: such a `T` is neither known to be nullable nor known to be non-null. A type parameter with a non-null bound, such as `T : Any`, is non-null, and so is an intersection type ([3.10](#310-intersection-types)) of which one part is non-null. Inside the scope of a type parameter that is neither, `null` cannot be assigned to a variable of type `T`, and members cannot be accessed through a value of type `T` without handling `null`.

The *non-null part* of a type `S` is the type of its values other than `null`:

- for `T?`, the non-null part of `T`
- for a type parameter `T` that is not non-null, the intersection type `T & Any`
- for a non-null type, `S` itself

For example, the non-null part of `String?` is `String`, and that of `Nothing?` is `Nothing`. It is the type of `x` after `x != null` (chapter 5).

```kotlin
val a: String = null      // error: null is not a String
val b: String? = null     // OK
println(b.length)         // error: b may be null
println(b?.length ?: 0)   // OK
```

## 3.4 Array types

`Array<T>` is the type of fixed-length, mutable sequences of elements of type `T`. There are no separate types such as Kotlin's `IntArray`.

### 3.4.1 Representation

The JVM type of an array is determined by its element type:

| Garlic type | JVM type |
| --- | --- |
| `Array<P>` for a primitive type `P` | the JVM array of the JVM type of `P`: `Array<Int>` is `long[]`, `Array<Int32>` is `int[]` |
| `Array<P?>` for a primitive type `P` | the array of the boxed type: `Array<Int?>` is `Long[]` |
| `Array<R>` for any other reference type `R` | the array of the erased type of `R` ([3.11](#311-erasure-and-runtime-types)): `Array<String>` is `String[]`, `Array<Array<Int>>` is `long[][]` |
| `Array<out R>` for a reference type `R` | the same as `Array<R>` |
| `Array<*>`, `Array<in R>` | `Object[]` |

`Array<Nothing>` and `Array<Nothing?>` are compile-time errors.

### 3.4.2 Subtyping of arrays

Array types are invariant: `Array<String>` is not a subtype of `Array<Any>`. Use-site projections ([3.8.3](#383-projections)) are permitted: `Array<String>` is a subtype of `Array<out Any>`.

Because `long[]` is not an array of references, the following additional rules apply for a primitive type `P`:

1. `Array<P>` is not a subtype of any projected array type. In particular, `Array<Int>` is not a subtype of `Array<out Any>`, `Array<out Number>`, or `Array<*>`.
2. `Array<in P>` and `Array<out P>` written in source code are compile-time errors. Write `Array<P>`. If such a type arises from substituting `P` for a type parameter of an `inline` function, it is the type `Array<P>`.

`Array<P>` is a subtype of `Any`, as every non-null type is.

### 3.4.3 Arrays and type parameters

Let `T` be a type parameter that is possibly primitive ([3.1.1](#311-primitive-and-reference-types)). JVM code that handles `Array<T>` for an unknown `T` can handle only arrays of references. Therefore:

1. If a function or extension property that is not `inline` has a type parameter `T`, and `Array<T>` occurs in the type of its receiver, a parameter, or its value or return value, or in a bound of one of its type parameters, then a use that substitutes a primitive type for `T` is a compile-time error.
2. If a class or interface has a type parameter `T`, and `Array<T>` occurs in the type of one of its constructors, functions, or properties, then using that member through a type in which a primitive type, or a projection of one, is substituted for `T` is a compile-time error. Overriding or implementing that member in a class that has such a type as a supertype is also an error. The other members can be used.
3. In an `inline` function, `T` MAY be substituted by a primitive type. The substitution takes place at each call site, so `Array<T>` is then, for example, `long[]`. The inline expansion is part of the meaning of the program, and an implementation MUST NOT omit it.
4. Inside an `inline` function, the type parameter `T` of that function is treated as a primitive type for the purposes of rules 1 and 2 above and of rule 1 of [3.4.2](#342-subtyping-of-arrays), with one exception: `Array<out T>` and `Array<in T>` can be written, and `Array<T>` is a subtype of both. None of these three types is a subtype of any other projected array type, such as `Array<out Any>` or `Array<*>`. An `Array<T>` can therefore be passed to the `Array<out U>` parameter of another `inline` function, with `U` = `T`. On the other hand, an `Array<T>` cannot be passed to the `Array<U>` parameter of a function that is not `inline`. The error is reported at the declaration of the `inline` function, not at its call sites.
5. If a class or interface has a type parameter `T`, and `Array<T>` occurs in one of its supertypes or in a bound of one of its type parameters, then a type in which a primitive type, or a projection of one, is substituted for `T` is a compile-time error, whether it is written or inferred.

Together, these rules ensure that code that handles `Array<T>` for an unknown `T` never receives an array such as `long[]`. A function that is not `inline` can therefore use members such as the `toArray` below through its own type parameter without a check at its call sites.

If `T` is not possibly primitive, these rules do not apply.

In these rules, `Array<T>` includes the projections `Array<out T>` and `Array<in T>`, and `Array<T & Any>`, which arises from Java declarations ([8.1.3](08-java-interop.md#813-nullness)), but not `Array<T?>`, whose elements are always references. For `Array<T & Any>`, the rules also apply when the nullable form of a primitive type is substituted for `T`: with `T` = `Int?`, `T & Any` is `Int`, but the array that Java code returns is a `Long[]`, not a `long[]`. `Array<T>` occurs in a type if it is that type, or is contained in it at any depth, as in `List<Array<T>>` or `(Array<T>) -> Unit`. A `vararg` parameter declared with type `T` has type `Array<T>` ([3.4.5](#345-vararg-parameters)).

```kotlin
inline fun <T> Array<T>.swap(i: Int, j: Int) { ... }
fun <T> printAll(a: Array<T>) { ... }

val xs = Array<Int>(5)
xs.swap(0, 1)                     // OK: swap is inline
printAll(xs)                      // error: T = Int, and printAll is not inline
printAll(Array<String>(5))        // OK: T = String
printAll(Array<Array<Int>>(5) { Array<Int>(3) })   // OK: T = Array<Int>, a reference type

interface Source<T> { fun toArray(): Array<T> }
class Names : Source<String> {
    override fun toArray(): Array<String> = Array<String>(3)   // OK
}
class Numbers : Source<Int> {
    override fun toArray(): Array<Int> = Array<Int>(3)         // error: rule 2
}
interface Sink<A> { fun put(a: A) }
interface ArraySink<T> : Sink<Array<T>>
fun f(s: ArraySink<Int>) { ... }                               // error: rule 5
```

### 3.4.4 Creation

`Array<T>(n)` creates an array of `n` elements, each initialized to the zero value of `T` ([3.9](#39-zero-values)). If `T` has no zero value, it is a compile-time error. `Array<T>(n) { i -> ... }` creates an array whose elements are computed by the function. The function has the type `(Int) -> T`, and is called once for each index, from 0 upwards, as in Kotlin. `n` has type `Int`. If `n` is negative or greater than 2^31 - 1, the creation panics. If the JVM cannot allocate the array for another reason, its `OutOfMemoryError` is not changed into a different error.

If `T` is or contains a type parameter that would be needed at run time to choose the JVM array type, that type parameter MUST be `reified`. For example, `Array<T>(n) { ... }` requires a reified `T`, and `Array<List<T>>(n) { ... }` does not.

For a reference type with a zero value other than `null`, such as `String` and `BigInt`, every element refers to that zero value. The elements are never `null`.

### 3.4.5 Vararg parameters

A parameter `vararg xs: T` has type `Array<T>` inside the function. The rules of [3.4.3](#343-arrays-and-type-parameters) apply to it, so a generic function such as `listOf` must be `inline`, or be provided in versions for each primitive type, in order to accept primitive arguments.

**[Open]** If the element type of the new array contains a type parameter of the calling function that is not `reified`, and the parameter would be needed to choose the JVM array type ([3.4.4](#344-creation)), the new array can have a more general JVM type than its Garlic type requires, for example `Object[]` instead of `String[]` when `String` is substituted for that type parameter. Such a call is permitted: `listOf(x)` can be written in any generic function. How the array is kept from being used as an `Array<String>` afterwards, for example by the called function returning it, is not yet decided.

### 3.4.6 The number of elements

An array has the member `val size: Int`, which is the number of its elements. Its type is `Int`, like that of an index ([4.8](04-conversions.md#48-indices-and-array-sizes)), although the JVM uses a 32-bit value for it. The other members of arrays are specified in the standard library specification.

```kotlin
var n = xs.size        // n is an Int
xs.size = 3            // error: size is a val
```

## 3.5 Class and interface types

Each class or interface declaration `C` with type parameters `T1, …, Tn` introduces the types `C<A1, …, An>`, where each `Ai` is a type argument: a type or a projection ([3.8.3](#383-projections)). If `C` has no type parameters, its type is `C`.

A type argument that is a type `U`, or a projection `out U` or `in U`, MUST be such that `U` satisfies the bounds of the corresponding type parameter ([3.8.1](#381-type-parameters-and-bounds)).

The direct supertypes of `C<A1, …, An>` are the types in the supertype list of its declaration, with `A1, …, An` substituted for `T1, …, Tn`. If the list contains no class, `Any` is also a direct supertype.

A nested class is an independent class. It has no access to the type parameters of the class in which it is declared.

A `sealed` class or interface has a set of direct subtypes that is fully known at compile time. This is used to check `when` expressions for exhaustiveness (chapter 5). Where the direct subtypes may be declared is specified in chapter 7.

## 3.6 Function types

The type `(P1, …, Pn) -> R` is the type of functions that take parameters of types `P1, …, Pn` and return `R`. The return type MUST be written, even if it is `Unit`.

Rules:

1. `(P1, …, Pn) -> R` is a subtype of `(Q1, …, Qn) -> S` if each `Qi` is a subtype of `Pi`, and `R` is a subtype of `S`. Function types with different numbers of parameters are unrelated.
2. Parameter names in a function type are documentation only. `(x: Int) -> Int` and `(Int) -> Int` are the same type.
3. A function type with a receiver, `A.(P1, …, Pn) -> R`, and the function type `(A, P1, …, Pn) -> R` are subtypes of each other, so a value of one can be used where the other is required. They differ in how they can be called, and in whether a lambda literal with that expected type has a `this` (chapter 5).
4. Every function type is a subtype of `Any`.

Calling a value of a function type whose parameter or return types are primitive can cause boxing. Whether it does is unspecified, except that a lambda literal passed directly to an `inline` function and called there MUST NOT cause boxing. The JVM representation of function types, as seen from Java, is specified in [8.4.7](08-java-interop.md#847-types-in-java).

## 3.7 `Result`

`Result<T, E>` represents either a success with a value of type `T` or a failure with a value of type `E`. It behaves as if it were declared as follows:

```kotlin
sealed class Result<out T, out E>
data class Ok<out T>(val value: T) : Result<T, Nothing>()
data class Err<out E>(val error: E) : Result<Nothing, E>()
```

Rules:

1. Because of variance, `Ok<T>` is a subtype of `Result<T, E>` for every `E`, and `Err<E>` is a subtype of `Result<T, E>` for every `T`.
2. `Ok` and `Err` are the only direct subtypes of `Result`, so a `when` with entries for both is exhaustive.
3. `T` and `E` can be any types, including nullable types. `Result<String?, E>` distinguishes a success with the value `null` from a failure.
4. `Result<T, E>?` is permitted as a type, but the operators `?` and `?.` cannot be applied to it ([9.1](09-error-handling.md#91-operators-on-result)).
5. A *`Result` type* is a non-null type other than `Nothing` that is a subtype of `Result<T, E>` for some `T` and `E`, such as `Result<Int, String>`, `Ok<Int>`, and a type parameter bounded by a `Result` type. The rules for `Result` in this specification apply to all of them.

The representation of `Result` is unspecified. An implementation MAY avoid creating an object if this cannot be observed.

`Result` is unrelated to Kotlin's `kotlin.Result`. The operators on `Result` are specified in [9.1](09-error-handling.md#91-operators-on-result).

## 3.8 Type parameters and generics

### 3.8.1 Type parameters and bounds

A type parameter is declared by a class, interface, function, or extension property. Its *upper bounds* are the type after `:` in its declaration, and the types given for it in the `where` clause. If it has none, its upper bound is `Any?`.

Rules:

1. A type argument MUST be a subtype of each upper bound, after the type arguments have been substituted in the bounds. Otherwise it is a compile-time error.
2. An upper bound may refer to the type parameter itself and to other type parameters of the same declaration, as in `T : Comparable<T>`. A type parameter MUST NOT be its own upper bound, directly or through other type parameters.
3. At most one of the upper bounds of a type parameter may be a class. The others MUST be interfaces. If a bound is another type parameter, it MUST be the only bound.
4. Because the default bound is `Any?`, an unbounded type parameter accepts nullable types. To accept only non-null types, write `T : Any`.

A value of a type parameter `T` has the members of all its upper bounds.

### 3.8.2 Declaration-site variance

A type parameter of a class or interface is *invariant* by default, *covariant* if declared with `out`, and *contravariant* if declared with `in`. Type parameters of functions and properties MUST NOT be declared with `in` or `out`.

A covariant type parameter may occur only in *out* positions, and a contravariant one only in *in* positions, in the types of the members of the class. The position of an occurrence is determined as follows:

- The return type of a function and the type of a `val` property are out positions.
- The type of a function parameter, and the receiver type of a member extension, are in positions.
- The type of a `var` property is both, so only an invariant type parameter may occur there.
- The upper bounds of the type parameters of a member function or member extension property are in positions.
- The supertypes of the class are out positions.
- In a type argument, the position is unchanged if the corresponding parameter is covariant or the argument is an `out` projection, reversed if the parameter is contravariant or the argument is an `in` projection, and both if it is invariant.
- In a function type, the parameter types reverse the position, and the return type keeps it.

```kotlin
interface Sink<out T> {
    fun <U : T> put(x: U)     // error: T occurs in an in position
}
```

Constructor parameters are not checked. A `private` member may violate these rules, but it can then be accessed only through `this`, as in Kotlin. Any other violation is a compile-time error.

### 3.8.3 Projections

A type argument can be a *projection*, which restricts how the type can be used:

| Projection | Meaning |
| --- | --- |
| `C<out U>` | a `C<S>` for some unknown `S` that is a subtype of `U` |
| `C<in U>` | a `C<S>` for some unknown `S` that is a supertype of `U` |
| `C<*>` | a `C<S>` for some unknown `S` |

When a member of a projected type is accessed, its type is determined by *capture*:

1. Each projected argument is replaced by a new type, the *captured type* `K`, that is different from every other type. `K` stands for the unknown type `S`. Its upper bounds are the bounds of the type parameter, with the arguments substituted, and also `U` for `out U`. For `in U`, `U` is a subtype of `K`. Each access creates new captured types.
2. `K` is substituted for the type parameter in the types of the member. Arguments are checked against the resulting parameter types.
3. Captured types are then removed from the type of the result, by replacing it with a supertype: in an out position ([3.8.2](#382-declaration-site-variance)), `K` is replaced by its upper bound, or by the intersection of its upper bounds if there are several. In an in position, it is replaced by `U` for `in U`, and by `Nothing` otherwise. As an invariant type argument, it is replaced by the original projection. If an upper bound of `K` refers to `K` itself, that reference is replaced by `*`.

For a member whose type is the type parameter itself, the effect is:

| Argument | Reading a `T` | Passing a `T` |
| --- | --- | --- |
| `out U` | gives `U`, and the other upper bounds of `T` | only `Nothing` is accepted |
| `in U` | gives the upper bounds of `T` | `U` is accepted |
| `*` | gives the upper bounds of `T` | only `Nothing` is accepted |

An upper bound that is a supertype of another one adds nothing to the result.

The projection MUST NOT simply be copied into the type of a parameter. In the following example, that would allow a `String` to be added to a list of `Int`:

```kotlin
class Writer<T>(val value: T) {
    fun writeTo(dst: MutableList<T>) { dst.add(value) }
    fun toList(): MutableList<T> { ... }
}

fun f(w: Writer<out Any>, xs: MutableList<Int>) {
    val v = w.value        // Any
    val l = w.toList()     // MutableList<out Any>
    w.writeTo(xs)          // error: the parameter type is MutableList<K>
}
```

A projection that contradicts the declared variance, such as `out` for a parameter declared `in`, is a compile-time error. A projection that repeats it is permitted and has no effect. An implementation SHOULD warn about it.

### 3.8.4 Reified type parameters

A type parameter of an `inline` function may be declared `reified`. Within the function, a reified type parameter can be used where a runtime-available or testable type is required ([3.11](#311-erasure-and-runtime-types)): in `is` and `as`, in `T::class`, and to create arrays.

`reified` on a type parameter of a class, or of a function that is not `inline`, is a compile-time error.

The type argument for a reified type parameter can be a type that is not runtime-available, such as `List<String>` or a function type. The following type arguments are compile-time errors:

- `Nothing` and `Nothing?`
- an intersection type
- `T` or `T?`, where `T` is a type parameter that is not reified
- an array type whose element type is one of the types in this list

If an `inline` function uses a reified type parameter `T` after `is`, `!is`, `as`, or `as?`, directly or by passing it to another such function, the type argument for `T` MUST be testable ([3.11.1](#3111-type-tests)). The error is reported at the call.

For example, if `arrayOf` is declared as `inline fun <reified T> arrayOf(vararg xs: T): Array<T>`, then `arrayOf(names)` is permitted for a `names` of type `List<String>`, because `arrayOf` uses `T` only to create an array. A function that tests `x is T` cannot be called with `T` = `List<String>`.

A type parameter does not need to be `reified` merely to be substituted by a primitive type ([3.4.3](#343-arrays-and-type-parameters)).

### 3.8.5 Omitted type arguments

In a type after `is`, `!is`, `as`, or `as?`, including the conditions of `when`, the type arguments of a class may all be omitted if they are determined by the static type of the operand. Otherwise omitting them is a compile-time error.

The type arguments are determined as follows. Let `S` be the static type of the operand without its nullability, and let `C` be the class with type parameters `T1, …, Tn`. If there are unique types for `T1, …, Tn` such that the supertype of `C<T1, …, Tn>` that has the same class as `S` is the same type as `S`, those are the type arguments. A type parameter of the class of `S` for which that supertype has the argument `Nothing` in a covariant position is ignored in this comparison.

```kotlin
val r: Result<Config, ConfigError> = loadConfig("app.conf")
if r is Err { ... }       // Err<ConfigError>
if r is Ok { ... }        // Ok<Config>

val x: Any = load()
if x is List { ... }      // error: the type argument is not determined
if x is List<*> { ... }   // OK
```

### 3.8.6 Generics and boxing

When a primitive type is used as a type argument, its values are boxed wherever they are represented as a type parameter, except in the following cases:

1. In the expansion of an `inline` function, a type parameter of that function is replaced by the actual type.
2. `Array<P>` is always represented as in [3.4.1](#341-representation).
3. The standard collections guarantee a representation without boxing for the combinations listed in the standard library specification.

Boxing does not change the type of a value. It can be observed only through `===` (chapter 5) and through Java code.

## 3.9 Zero values

Some types have a *zero value*. It is used to initialize arrays ([3.4.4](#344-creation)) and as the result of reading a missing key from a map with an index expression (see the standard library specification).

| Type | Zero value |
| --- | --- |
| `Byte`, `Short`, `Int32`, `Int`, `BigInt` | `0` |
| `Float`, `Double` | positive zero, `0.0` |
| `Boolean` | `false` |
| `Char` | the character U+0000 |
| `String` | `""` |
| `T?` for any `T` | `null` |
| any other type | none |

Rules:

1. A type parameter has no zero value, even if it is `reified` or has bounds. `T?` has the zero value `null`.
2. There is no expression that denotes the zero value of an arbitrary type.
3. Zero values do not initialize variables. A variable MUST be assigned before it is used (chapter 6).
4. **[Open]** Whether a user-defined class can declare a zero value is not yet decided.

## 3.10 Intersection types

An *intersection type*, written `A & B` in this specification, is the type of the values that belong to both `A` and `B`. Intersection types cannot be written in source code. They arise only from common supertypes ([3.13](#313-common-supertype)), from smart casts (chapter 5), and as the non-null part `T & Any` of a type parameter ([3.3](#33-nullable-types)), which also arises from Java declarations ([8.1.3](08-java-interop.md#813-nullness)).

A value of type `A & B` has the members of both `A` and `B`. If both have a function with the same name and the same parameter types, or a property with the same name, they are treated as one member, whose type is that of the one with the more specific return or property type. If neither type is a subtype of the other, using the member is a compile-time error. Functions with different parameter types are overloads.

An intersection type is not runtime-available ([3.11](#311-erasure-and-runtime-types)), and cannot be the type argument for a reified type parameter ([3.8.4](#384-reified-type-parameters)). Its JVM representation is unspecified, and cannot be observed.

If the inferred type of a declaration that is not local ([3.14](#314-omitted-types-in-declarations)) is or contains an intersection type, it is a compile-time error, and the type must be written explicitly.

## 3.11 Erasure and runtime types

Type arguments are not available at run time, except for the element types of arrays. The *erased type* of a type is:

- for `C<A1, …, An>` other than an array type: the class `C`
- for an array type: the JVM array type of [3.4.1](#341-representation)
- for a type parameter: the erased type of its first upper bound, boxed if that bound is a primitive type
- for `T?`: the erased type of `T`, boxed if `T` is primitive
- for a function type: the interface for its number of parameters, such as `Function1`, of [8.4.7](08-java-interop.md#847-types-in-java)

The *JVM signature* of a method consists of its name on the JVM, the erased types of its parameters, and that of its return type. Two declarations that have the same JVM signature after erasure conflict, even if their Garlic types differ (chapter 7).

A type is *runtime-available* if it is one of the following:

1. a class or interface type without type parameters, other than `Nothing`
2. a class or interface type whose type arguments are all `*`, including `Array<*>`
3. `Array<T>` or `Array<out T>`, where `T` is runtime-available
4. a reified type parameter
5. `T?`, where `T` is runtime-available

`Nothing?` is not runtime-available.

### 3.11.1 Type tests

An array does not record at run time whether its elements can be `null`, and a JVM `String[]` is also an instance of `Object[]`. A test for `Array<String>` could therefore succeed for an `Array<String?>`, and a test for `Array<Any>` for an `Array<String>`. For this reason, not every runtime-available type can be tested.

A type is *testable* if it is one of the following:

1. a runtime-available class or interface type other than an array type
2. `Array<P>` or `Array<P?>` for a primitive type `P`
3. `Array<*>`
4. `Array<out T?>`, where `T` is testable
5. a reified type parameter
6. `T?`, where `T` is testable

The type after `is` and `!is` MUST be testable, or the part of it that is not testable MUST follow from the static type of the operand. For example, a `Collection<String>` can be tested for `List<String>`, and an `Array<String>?` for `Array<String>`. Otherwise it is a compile-time error. The rules for `as` and `as?` are specified in chapter 5.

A test for `Array<*>` or `Array<out T?>` is false for an array of a primitive type, in accordance with [3.4.2](#342-subtyping-of-arrays).

```kotlin
val x: Any = Array<String?>(1)
if x is Array<String> { ... }          // error: not testable
if x is Array<String?> { ... }         // error: it could be an Array<String>
if x is Array<out String?> { ... }     // OK: true. The elements can only be read
if x is Array<*> { ... }               // OK: true
if x is Array<Int> { ... }             // OK: false
```

### 3.11.2 Boxed values

A boxed value keeps its exact numeric type. A boxed `Int` is not an `Int32`, and a `java.lang.Integer` obtained from Java is an `Int32` and not an `Int`:

```kotlin
val x: Any = 1
println(x is Int)       // true
println(x is Int32)     // false
```

## 3.12 Subtyping

`S <: T` means that `S` is a subtype of `T`. A value of type `S` can be used wherever a `T` is required. The relation is the smallest one that satisfies the following rules:

1. `T <: T`. If `S <: T` and `T <: U`, then `S <: U`.
2. `Nothing <: T` for every type `T`.
3. `T <: Any?` for every type `T`. `T <: Any` for every non-null type `T`.
4. `T <: T?`. If `S <: T`, then `S? <: T?`.
5. `C<A1, …, An>` is a subtype of each of its direct supertypes ([3.5](#35-class-and-interface-types)). For a type with projections, the supertypes are determined by capture, and by removing the captured types, as in [3.8.3](#383-projections).
6. `C<A1, …, An> <: C<B1, …, Bn>` if each `Ai` is *contained* in `Bi`, as defined below, subject to the array rules in [3.4.2](#342-subtyping-of-arrays).
7. Function types are related by the rules in [3.6](#36-function-types).
8. A type parameter is a subtype of each of its upper bounds.
9. `A & B <: A` and `A & B <: B`. If `S <: A` and `S <: B`, then `S <: A & B`.

A type parameter with the bound `Any` or another non-null bound is a non-null type ([3.3](#33-nullable-types)), so rule 3 applies to it.

**Containment.** Combine the declared variance of the type parameter with the projection of `Bi`: `out` if either is `out`, `in` if either is `in`, and invariant if neither is. Then `Ai` is contained in `Bi` if:

- `Bi` is `*`; or
- the combination is `out`, with `Bi` being `U` or `out U`, and `Ai` is `S` or `out S` with `S <: U`; or
- the combination is `in`, with `Bi` being `U` or `in U`, and `Ai` is `S` or `in S` with `U <: S`; or
- the combination is invariant, and `Ai` and `Bi` are the same type.

For the `out` case, if `Ai` is `*` or an `in` projection, `S` is the upper bound of the type parameter.

```kotlin
List<String>        <: List<Any>                // List is declared with "out"
MutableList<String> <: MutableList<out Any>
Comparable<Any>     <: Comparable<String>       // Comparable is declared with "in"
```

Two types are the same type if each is a subtype of the other, except that a function type with a receiver and the corresponding function type without one remain distinct types.

## 3.13 Common supertype

The *common supertype* of types `T1, …, Tn` is the type of an expression whose value comes from one of several branches, such as `if`, `when`, and `?:`, when there is no expected type (chapter 5). It is determined as follows:

1. Types that are `Nothing` are ignored. If all are `Nothing`, the result is `Nothing`.
2. If, apart from `Nothing?`, each type is `Int32`, `Int`, or `Int?`, and both `Int32` and one of `Int` and `Int?` occur, the result is `Int`, or `Int?` if any of the types is nullable. The `Int32` values are widened in their branches (chapter 4). This rule does not apply if one of the types is `Int32?`. It applies only to the types of the branches themselves, not to the common supertypes determined in steps 3, 5, and 6.
3. If any of the remaining types is nullable, remove the nullability of all of them, determine the common supertype of the results, and make it nullable. If only `Nothing?` remains, the result is `Nothing?`.
4. If one of the types is a supertype of all the others, the result is that type. If this holds for several different types, they differ only in whether function types have a receiver ([3.6](#36-function-types)). The result is then that type with `A.(P1, …, Pn) -> R` replaced by `(A, P1, …, Pn) -> R` wherever they differ.
5. Otherwise, if one of the types is a type parameter that is not a non-null type ([3.12](#312-subtyping)), replace each such type parameter by its upper bounds with their nullability removed, determine the common supertype of the results, and make it nullable. For example, for an unbounded `T` and `String`, the result is `Any?`.
6. Otherwise, determine a set of candidates:
   1. Take every class and interface declaration, including `Any`, of which each of the types has a supertype, whatever its type arguments. The supertypes that rule 7 of [8.1.2](08-java-interop.md#812-mapping-of-types) gives to the built-in types are not taken into account.
   2. For each declaration, determine each type argument from the corresponding arguments in those supertypes: the common argument if it is the same for all; otherwise, for a covariant parameter, the common supertype of the arguments, where an argument `out U` counts as `U`, and `*` or `in U` gives `*`; otherwise `*`. If determining an argument would require the same common supertype again, the argument is `*`.
   3. Discard each candidate that is not a supertype of all the types. For example, `Array<*>` is discarded for `Array<Int>` and `Array<String>`.
   4. Discard each candidate that is a supertype of another remaining candidate.
7. If exactly one candidate remains, it is the result. Otherwise the result is the intersection of those that remain.

```kotlin
val a = if c { 1 } else { null }            // Int?
val b = if c { Ok(1) } else { Err("x") }    // Result<Int, String>
val d = if c { list.size() } else { 0 }     // Int (list is a java.util.List)
val e = if c { 1 } else { "x" }             // Comparable<*>
val f = x ?: return                         // the type of x without "?"
val g = if c { Array<Int>(1) } else { Array<String>(1) }     // Any
val h = if c { Ok(list.size()) } else { Ok(0) }              // Ok<Number & Comparable<*>>: no widening inside Ok
```

There is no such rule for other combinations of numeric types: the common supertype of `Int` and `Double` is `Number & Comparable<*>`. An implementation SHOULD warn when such a type is inferred for a variable.

## 3.14 Omitted types in declarations

Garlic infers types within a declaration. The types in the following table can be omitted.

| Omitted type | Inferred as |
| --- | --- |
| type of a variable or property with an initializer | the type of the initializer |
| type of a property without an initializer, whose getter has an expression body | the type of that expression |
| return type of a function with an expression body | the type of the expression |
| return type of a function with a block body, or without a body | `Unit` |
| type of a lambda parameter | taken from the expected function type |
| type of a `for` variable or a destructuring entry | the type of the element or component |
| type of a setter parameter | the type of the property |
| type arguments of a call | inferred from the arguments and the expected type (chapter 5) |

Rules:

1. The types of function and constructor parameters MUST always be written.
2. A function with a block body that returns a value other than `Unit` MUST have an explicit return type.
3. If the inferred type depends on itself, as in a recursive function with an expression body, it is a compile-time error, and the type must be written explicitly.
4. A lambda parameter without a type, for which there is no expected function type, is a compile-time error.
5. A type that cannot be determined is a compile-time error. Garlic never substitutes `Any` for a type that it fails to infer.

```kotlin
val n = 10                        // Int
fun twice(x: Int) = x * 2         // Int
fun f(x: Int) { return x }        // error: the return type is Unit
fun fact(n: Int) = if n <= 1 { 1 } else { n * fact(n - 1) }   // error: write the return type
```
