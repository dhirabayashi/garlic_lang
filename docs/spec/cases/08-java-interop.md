# Cases for chapter 8: Null safety and Java interoperability

These cases check the rules of [chapter 8](../08-java-interop.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format, including the Java files of a case.

No case depends on chapter 9, except that a panic ends the program, and that Java code can catch it as a `Throwable`.

## 8.1 Java types in Garlic

### primitive-types

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 1. `int` is `Int32`, which is widened to `Int`.

```java
// file: p/Prims.java
package p;

public class Prims {
    public static int count() { return 3; }
    public static long big() { return 5000000000L; }
    public static boolean flag() { return true; }
    public static char letter() { return 'a'; }
    public static void nothing() { }
}
```

```kotlin
import p.Prims

fun main() {
    val a: Int32 = Prims.count()
    val b: Int = Prims.count()
    val c: Int = Prims.big()
    val d: Boolean = Prims.flag()
    val e: Char = Prims.letter()
    val u: Unit = Prims.nothing()
    println(a)                         // prints: 3
    println(b)                         // prints: 3
    println(c)                         // prints: 5000000000
    println(d)                         // prints: true
    println(e)                         // prints: a
}
```

### long-is-not-int32

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 1.

```java
// file: p/Prims.java
package p;

public class Prims {
    public static long big() { return 5000000000L; }
}
```

```kotlin
import p.Prims

fun f() {
    val a: Int32 = Prims.big()         // error: long is Int, which is not converted to Int32 implicitly
}
```

### boxed-types

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types). A `java.lang.Integer` is a nullable `Int32`, and its value is an `Int32` at run time.

```java
// file: p/Boxes.java
package p;

public class Boxes {
    public static Integer seven() { return 7; }
    public static Long none() { return null; }
}
```

```kotlin
import p.Boxes

fun main() {
    val a: Int32? = Boxes.seven()
    val b: Int? = Boxes.none()
    val x: Any? = Boxes.seven()
    println(a)                         // prints: 7
    println(b)                         // prints: null
    println(x is Int32)                // prints: true
    println(x is Int)                  // prints: false
}
```

### boxed-types-are-nullable

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), and [8.1.3](../08-java-interop.md#813-nullness), rule 5.

```java
// file: p/Boxes.java
package p;

public class Boxes {
    public static Integer seven() { return 7; }
}
```

```kotlin
import p.Boxes

fun f() {
    val a: Int32 = Boxes.seven()       // error: Int32? is not assignable to Int32
    val b: Int? = Boxes.seven()        // error: Int32? is not converted to Int?
}
```

### classes-that-are-built-in-types

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types).

```java
// file: p/Same.java
package p;

import java.math.BigInteger;

public class Same {
    public static Object obj() { return "o"; }
    public static String str() { return "s"; }
    public static BigInteger ten() { return BigInteger.TEN; }
    public static CharSequence chars() { return "abc"; }
}
```

```kotlin
import p.Same

fun main() {
    val o: Any? = Same.obj()
    val s: String? = Same.str()
    val b: BigInt? = Same.ten()
    val c: CharSequence? = Same.chars()
    println(o)                         // prints: o
    println(s?.length)                 // prints: 1
    println((b ?: 0n) + 1n)            // prints: 11
    println(c)                         // prints: abc
}
```

### unannotated-types-are-nullable

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 5.

```java
// file: p/Same.java
package p;

public class Same {
    public static String str() { return "s"; }
    public static void take(String s) { }
}
```

```kotlin
import p.Same

fun f() {
    val s: String = Same.str()         // error: String? is not assignable to String
    println(Same.str().length)         // error: Same.str() may be null
    Same.take(null)                    // OK: the parameter is nullable
}
```

### java-collections-are-not-garlic-collections

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 2.

```java
// file: p/Names.java
package p;

import java.util.List;

public class Names {
    public static List<String> names() { return List.of("a", "b"); }
}
```

```kotlin
import p.Names

fun main() {
    val xs: java.util.List<String?>? = Names.names()
    println(xs?.size())                // prints: 2
}
```

### java-list-is-not-a-list

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 2, and [8.1.3](../08-java-interop.md#813-nullness), rule 5.

```java
// file: p/Names.java
package p;

import java.util.List;

public class Names {
    public static List<String> names() { return List.of("a", "b"); }
}
```

```kotlin
import p.Names

fun f() {
    val a: List<String?>? = Names.names()              // error: java.util.List is not the List of Garlic
    val b: java.util.List<String>? = Names.names()     // error: the type argument is String?
}
```

### raw-types

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 3.

```java
// file: p/Raw.java
package p;

import java.util.ArrayList;
import java.util.List;

public class Raw {
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List raw() {
        List xs = new ArrayList();
        xs.add(1);
        return xs;
    }
}
```

```kotlin
import p.Raw

fun main() {
    val r: java.util.List<*>? = Raw.raw()
    println(r?.size())                 // prints: 1
}
```

### raw-type-cannot-be-added-to

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 3.

```java
// file: p/Raw.java
package p;

import java.util.ArrayList;
import java.util.List;

public class Raw {
    @SuppressWarnings("rawtypes")
    public static List raw() { return new ArrayList(); }
}
```

```kotlin
import p.Raw

fun f() {
    val r = Raw.raw()
    if r != null {
        r.add(2)                       // error: the element type is a star projection
    }
}
```

### wildcards-and-supertypes

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), and [8.1.3](../08-java-interop.md#813-nullness). `java.util.ArrayList<Int32?>` is a `java.util.List<Int32?>`, because the type argument of its supertype is not made nullable.

```java
// file: p/Wild.java
package p;

import java.util.List;

public class Wild {
    public static void fill(List<? super Integer> xs) { xs.add(1); xs.add(2); }
    public static double sum(List<? extends Number> xs) {
        double s = 0;
        for (Number n : xs) s += n.doubleValue();
        return s;
    }
    public static int count(List<?> xs) { return xs.size(); }
}
```

```kotlin
import p.Wild

fun main() {
    val xs: java.util.List<Int32?> = java.util.ArrayList<Int32?>()
    Wild.fill(xs)
    println(Wild.sum(xs))              // prints: 3.0
    val names = java.util.ArrayList<String>()
    println(Wild.count(names))         // prints: 0
}
```

### bounds-of-java-type-parameters

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 6, and [8.1.3](../08-java-interop.md#813-nullness). The bounds are `Number?` and `Comparable<T>?`, which `Int` satisfies. The result is `T?`.

```java
// file: p/Bounds.java
package p;

public class Bounds {
    public static <T extends Number & Comparable<T>> T max(T a, T b) {
        return a.compareTo(b) >= 0 ? a : b;
    }
}
```

```kotlin
import p.Bounds

fun main() {
    val m: Int? = Bounds.max(1, 2)
    println(m)                         // prints: 2
}
```

### arrays

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 4. An `Array<String>` and an `Array<Array<String>>` can be passed to the parameters.

```java
// file: p/Arrays2.java
package p;

public class Arrays2 {
    public static int[] ints() { return new int[] {1, 2}; }
    public static String[] strs() { return new String[] {"a", null}; }
    public static int length(Object[] xs) { return xs.length; }
    public static int rows(String[][] m) { return m.length; }
}
```

```kotlin
import p.Arrays2

fun main() {
    val a: Array<Int32>? = Arrays2.ints()
    val s: Array<String?>? = Arrays2.strs()
    val names = Array<String>(2) { "x" }
    val grid = Array<Array<String>>(3) { Array<String>(1) }
    println(a?.size)                   // prints: 2
    println(s?.size)                   // prints: 2
    println(Arrays2.length(names))     // prints: 2
    println(Arrays2.rows(grid))        // prints: 3
}
```

### arrays-that-are-not-projected

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 4.

```java
// file: p/Arrays2.java
package p;

import java.util.List;

public class Arrays2 {
    public static int[] ints() { return new int[] {1}; }
    public static String[] strs() { return new String[] {"a"}; }
    public static void takeList(List<String[]> xs) { }
}
```

```kotlin
import p.Arrays2

fun f() {
    val a: Array<Int>? = Arrays2.ints()                // error: int[] is Array<Int32>
    val b: Array<out String>? = Arrays2.strs()         // error: the elements are String?
    val xs = java.util.ArrayList<Array<String>>()
    Arrays2.takeList(xs)                               // error: the array inside the type argument is not projected
}
```

### type-variables

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), and [8.1.3](../08-java-interop.md#813-nullness), rule 5. A use of `T` becomes `T?`.

```java
// file: p/Gen.java
package p;

import java.util.List;

public class Gen {
    public static <T> T first(List<T> xs) { return xs.get(0); }
}
```

```kotlin
import p.Gen

fun main() {
    val xs = java.util.ArrayList<String?>()
    xs.add("a")
    val f: String? = Gen.first(xs)
    println(f)                         // prints: a
}
```

### use-of-a-type-variable-is-nullable

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 5.

```java
// file: p/Gen.java
package p;

import java.util.List;

public class Gen {
    public static <T> T first(List<T> xs) { return xs.get(0); }
}
```

```kotlin
import p.Gen

fun f(xs: java.util.List<String?>) {
    val s: String = Gen.first(xs)      // error: the result is nullable
}
```

### supertypes-enums-and-class-literals

Section: [8.1.3](../08-java-interop.md#813-nullness). A supertype and its type arguments are not made nullable, nor are the type arguments in bounds and that of `java.lang.Class`. `Names` is therefore a `java.util.List<String>`, `Level` satisfies the bound `Enum<E>`, and a class literal can be passed.

```java
// file: p/Level.java
package p;

public enum Level { LOW, HIGH }
```

```java
// file: p/Names.java
package p;

public class Names extends java.util.ArrayList<String> { }
```

```java
// file: p/Kinds.java
package p;

public class Kinds {
    public static <E extends Enum<E>> int count(Class<E> c) { return c.getEnumConstants().length; }
    public static <T> String nameOf(Class<T> c) { return c.getSimpleName(); }
}
```

```kotlin
import p.Kinds
import p.Level
import p.Names

fun main() {
    val xs: java.util.ArrayList<String> = Names()
    val ys: java.util.List<String> = xs
    println(ys.size())                     // prints: 0
    println(Kinds.count(Level::class))     // prints: 2
    println(Kinds.nameOf(String::class))   // prints: String
}
```

### type-arguments-that-would-break-bounds

Section: [8.1.3](../08-java-interop.md#813-nullness). A type argument is not made nullable if the nullable type would not satisfy the bound. `EnumSet.noneOf` returns `java.util.EnumSet<Level>?`, and `Box<String>` remains `Box<String>?`, because `T` is non-null in null-marked code.

```java
// file: p/Level.java
package p;

public enum Level { LOW, HIGH }
```

```java
// file: p/Box.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Box<T> { }
```

```java
// file: p/User.java
package p;

public class User {
    public static Box<String> box() { return new Box<>(); }
}
```

```kotlin
import p.Box
import p.Level
import p.User

fun main() {
    val s: java.util.EnumSet<Level>? = java.util.EnumSet.noneOf(Level::class)
    val b: Box<String>? = User.box()
    println(s?.size())                 // prints: 0
    println(b == null)                 // prints: false
}
```

### arrays-of-boxed-classes

Section: [8.1.3](../08-java-interop.md#813-nullness). In null-marked code, the elements of `Integer[]` are still nullable, because `Array<Int32>` would be `int[]`.

```java
// file: p/Boxed.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Boxed {
    public static Integer[] values() { return new Integer[] {1, null}; }
}
```

```kotlin
import p.Boxed

fun main() {
    val v: Array<Int32?> = Boxed.values()
    println(v[0])                      // prints: 1
    println(v[1])                      // prints: null
}
```

### arrays-of-boxed-classes-are-not-primitive-arrays

Section: [8.1.3](../08-java-interop.md#813-nullness).

```java
// file: p/Boxed.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Boxed {
    public static Integer[] values() { return new Integer[] {1}; }
}
```

```kotlin
import p.Boxed

fun f() {
    val v: Array<Int32> = Boxed.values()       // error: the elements are Int32?
}
```

### wildcard-for-a-contravariant-parameter

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 5. `Comparable<? extends String>` is `Comparable<*>`, because the parameter of `Comparable` is declared `in`.

```java
// file: p/Cmp.java
package p;

public class Cmp {
    public static int zero(Comparable<? extends String> c) { return 0; }
}
```

```kotlin
import p.Cmp

fun main() {
    println(Cmp.zero("a"))             // prints: 0
}
```

### nested-java-classes

Section: [8.1.1](../08-java-interop.md#811-java-declarations).

```java
// file: p/Outer.java
package p;

public class Outer {
    public static class Nested {
        public static int one() { return 1; }
    }
}
```

```kotlin
import p.Outer

fun main() {
    println(Outer.Nested.one())        // prints: 1
    println(p.Outer.Nested.one())      // prints: 1
}
```

### nullness-annotations

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 1, and [8.1.4](../08-java-interop.md#814-nullness-annotations).

```java
// file: p/Ann.java
package p;

import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public class Ann {
    public static @NotNull String name() { return "n"; }
    public static @Nullable String maybe() { return null; }
    public static @NonNull List<@NonNull String> names() { return List.of("a"); }
    public static int size(@NotNull String s) { return s.length(); }
}
```

```kotlin
import p.Ann

fun main() {
    val n: String = Ann.name()
    val m: String? = Ann.maybe()
    val xs: java.util.List<String> = Ann.names()
    println(n.length)                  // prints: 1
    println(m)                         // prints: null
    println(xs.size())                 // prints: 1
    println(Ann.size("abc"))           // prints: 3
}
```

### nullness-annotations-are-checked

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 1.

```java
// file: p/Ann.java
package p;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class Ann {
    public static @Nullable String maybe() { return null; }
    public static int size(@NotNull String s) { return s.length(); }
}
```

```kotlin
import p.Ann

fun f() {
    val m: String = Ann.maybe()        // error: the result is nullable
    Ann.size(null)                     // error: the parameter is non-null
}
```

### annotations-from-other-packages

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations). `javax.annotation.CheckForNull` is nullable, and `javax.annotation.Nonnull` is non-null.

```java
// file: p/Jsr.java
package p;

import javax.annotation.CheckForNull;
import javax.annotation.Nonnull;

public class Jsr {
    public static @Nonnull String sure() { return "s"; }
    public static @CheckForNull String unsure() { return null; }
}
```

```kotlin
import p.Jsr

fun main() {
    val a: String = Jsr.sure()
    val b: String? = Jsr.unsure()
    println(a)                         // prints: s
    println(b)                         // prints: null
}
```

### annotations-on-arrays

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 1. A type-use annotation before `String[]` applies to the elements, and one before `[]` to the array.

```java
// file: p/Arr.java
package p;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public class Arr {
    public static @Nullable String[] elements() { return new String[] {null}; }
    public static String @NonNull [] array() { return new String[] {"a"}; }
    public static @NonNull String @NonNull [] both() { return new String[] {"b"}; }
}
```

```kotlin
import p.Arr

fun main() {
    val a: Array<String?>? = Arr.elements()
    val b: Array<String?> = Arr.array()
    val c: Array<String> = Arr.both()
    println(a?.size)                   // prints: 1
    println(b.size)                    // prints: 1
    println(c[0])                      // prints: b
}
```

### wrong-positions-on-arrays

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 1.

```java
// file: p/Arr.java
package p;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public class Arr {
    public static @Nullable String[] elements() { return new String[] {null}; }
    public static String @NonNull [] array() { return new String[] {"a"}; }
}
```

```kotlin
import p.Arr

fun f() {
    val a: Array<String?> = Arr.elements()     // error: the array itself is nullable
    val b: Array<String> = Arr.array()         // error: the elements are nullable
}
```

### declaration-annotation-on-an-array

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 1. `javax.annotation.Nonnull` cannot be applied to type uses, so it applies to the return type as a whole: the array.

```java
// file: p/Decl.java
package p;

import javax.annotation.Nonnull;

public class Decl {
    public static @Nonnull String[] names() { return new String[] {"a"}; }
}
```

```kotlin
import p.Decl

fun main() {
    val a: Array<String?> = Decl.names()
    println(a.size)                    // prints: 1
}
```

### declaration-annotation-does-not-apply-to-the-elements

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 1.

```java
// file: p/Decl.java
package p;

import javax.annotation.Nonnull;

public class Decl {
    public static @Nonnull String[] names() { return new String[] {"a"}; }
}
```

```kotlin
import p.Decl

fun f() {
    val a: Array<String> = Decl.names()        // error: the elements are nullable
}
```

### annotation-recorded-both-ways

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 1. The annotation of JetBrains is recorded on the method and on the element type. Only the element type counts, so the array itself is nullable.

```java
// file: p/Jb.java
package p;

import org.jetbrains.annotations.NotNull;

public class Jb {
    public static @NotNull String[] names() { return new String[] {"a"}; }
}
```

```kotlin
import p.Jb

fun main() {
    val a: Array<String>? = Jb.names()
    println(a?.size)                   // prints: 1
}
```

### annotation-recorded-both-ways-does-not-apply-to-the-array

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 1.

```java
// file: p/Jb.java
package p;

import org.jetbrains.annotations.NotNull;

public class Jb {
    public static @NotNull String[] names() { return new String[] {"a"}; }
}
```

```kotlin
import p.Jb

fun f() {
    val a: Array<String> = Jb.names()          // error: the array itself is nullable
}
```

### nonnull-with-when-maybe

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 2.

```java
// file: p/When2.java
package p;

import javax.annotation.Nonnull;
import javax.annotation.meta.When;

public class When2 {
    public static @Nonnull(when = When.MAYBE) String maybe() { return null; }
}
```

```kotlin
import p.When2

fun main() {
    val s: String? = When2.maybe()
    println(s)                         // prints: null
}
```

### nonnull-with-when-maybe-is-nullable

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 2.

```java
// file: p/When2.java
package p;

import javax.annotation.Nonnull;
import javax.annotation.meta.When;

public class When2 {
    public static @Nonnull(when = When.MAYBE) String maybe() { return null; }
}
```

```kotlin
import p.When2

fun f() {
    val s: String = When2.maybe()      // error: the result is nullable
}
```

### both-kinds-of-annotations

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 1. The position is nullable, and an implementation should warn.

```java
// file: p/Both.java
package p;

public class Both {
    public static @org.jetbrains.annotations.NotNull @org.jspecify.annotations.Nullable String s() {
        return "s";
    }
}
```

```kotlin
import p.Both

fun main() {
    val s: String? = Both.s()
    println(s)                         // prints: s
}
```

### both-kinds-of-annotations-give-a-nullable-type

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 1.

```java
// file: p/Both.java
package p;

public class Both {
    public static @org.jetbrains.annotations.NotNull @org.jspecify.annotations.Nullable String s() {
        return "s";
    }
}
```

```kotlin
import p.Both

fun f() {
    val s: String = Both.s()           // error: the result is nullable
}
```

### non-null-use-of-a-type-variable

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 1. `@NonNull T` is `T & Any`, so the result is a `String` even though `T` can be `String?`.

```java
// file: p/Or.java
package p;

import org.jspecify.annotations.NonNull;

public class Or {
    public static <T> @NonNull T orElse(T x, @NonNull T y) { return x != null ? x : y; }
}
```

```kotlin
import p.Or

fun maybe(): String? = null

fun main() {
    val s: String = Or.orElse(maybe(), "d")
    println(s)                         // prints: d
}
```

### non-null-elements-in-an-array-of-a-type-variable

Section: [8.1.3](../08-java-interop.md#813-nullness), rule 1, and [3.4.3](../03-types.md#343-arrays-and-type-parameters), rule 2. The return type of `values` is `Array<T & Any>`.

```java
// file: p/Box.java
package p;

import org.jspecify.annotations.NonNull;

public class Box<T> {
    private final T[] xs;
    public Box(T[] xs) { this.xs = xs; }
    public @NonNull T @NonNull [] values() { return xs; }
    public int size() { return xs.length; }
}
```

```kotlin
import p.Box

fun main() {
    val a = Box<String?>(Array<String?>(1) { "a" })
    val s: Array<String> = a.values()  // OK: T = String?, and T & Any is String
    val b = Box<Int?>(Array<Int?>(1) { 1 })
    println(b.size())                  // OK: size does not mention an array of T
    val n = b.values()                 // error: T = Int?, and the array is a Long[]
}
```

### default-annotations-have-no-effect

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 3. The parameter and the result remain nullable.

```java
// file: p/Defaults.java
package p;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
public class Defaults {
    public static String id(String s) { return s; }
}
```

```kotlin
import p.Defaults

fun main() {
    val s: String? = Defaults.id(null)
    println(s)                         // prints: null
}
```

### annotation-on-a-primitive-type

Section: [8.1.4](../08-java-interop.md#814-nullness-annotations), rule 4. The annotation has no effect, and an implementation should warn.

```java
// file: p/Prim.java
package p;

import org.jspecify.annotations.Nullable;

public class Prim {
    public static @Nullable int n() { return 1; }
}
```

```kotlin
import p.Prim

fun main() {
    val n: Int32 = Prim.n()
    println(n)                         // prints: 1
}
```

### null-marked-class

Section: [8.1.6](../08-java-interop.md#816-null-marked-code), rules 1 to 3.

```java
// file: p/Marked.java
package p;

import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class Marked {
    public static String name() { return "m"; }
    public static List<String> names() { return List.of("a"); }
    public static @Nullable String maybe() { return null; }
    public static <T> T id(T x) { return x; }
    public static <T extends @Nullable Object> T pass(T x) { return x; }

    public static class Inner {
        public static String s() { return "i"; }
    }
}
```

```kotlin
import p.Marked

fun main() {
    val n: String = Marked.name()
    val xs: java.util.List<String> = Marked.names()
    val m: String? = Marked.maybe()
    val i: String = Marked.id("x")
    val q: String? = Marked.pass(null)
    val r: String = Marked.pass("r")
    val s: String = Marked.Inner.s()
    println(n)                         // prints: m
    println(xs.size())                 // prints: 1
    println(m)                         // prints: null
    println(i)                         // prints: x
    println(q)                         // prints: null
    println(r)                         // prints: r
    println(s)                         // prints: i
}
```

### null-marked-class-is-checked

Section: [8.1.6](../08-java-interop.md#816-null-marked-code), rules 1 and 3.

```java
// file: p/Marked.java
package p;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class Marked {
    public static @Nullable String maybe() { return null; }
    public static <T> T id(T x) { return x; }
    public static int size(String s) { return s.length(); }
}
```

```kotlin
import p.Marked

fun f() {
    val m: String = Marked.maybe()     // error: the result is nullable
    Marked.id(null)                    // error: the bound of T is non-null
    Marked.size(null)                  // error: the parameter is non-null
}
```

### null-unmarked-method

Section: [8.1.6](../08-java-interop.md#816-null-marked-code). The innermost annotation applies.

```java
// file: p/Mixed.java
package p;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.NullUnmarked;

@NullMarked
public class Mixed {
    public static String a() { return "a"; }
    @NullUnmarked
    public static String b() { return "b"; }
}
```

```kotlin
import p.Mixed

fun main() {
    val a: String = Mixed.a()
    val b: String? = Mixed.b()
    println(a)                         // prints: a
    println(b)                         // prints: b
}
```

### null-unmarked-method-is-nullable

Section: [8.1.6](../08-java-interop.md#816-null-marked-code).

```java
// file: p/Mixed.java
package p;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.NullUnmarked;

@NullMarked
public class Mixed {
    @NullUnmarked
    public static String b() { return "b"; }
}
```

```kotlin
import p.Mixed

fun f() {
    val b: String = Mixed.b()          // error: b is not in null-marked code
}
```

### null-marked-constructor

Section: [8.1.6](../08-java-interop.md#816-null-marked-code). Only the constructor with one parameter is null-marked.

```java
// file: p/Ctor.java
package p;

import org.jspecify.annotations.NullMarked;

public class Ctor {
    @NullMarked
    public Ctor(String s) { }
    public Ctor(String a, String b) { }
}
```

```kotlin
import p.Ctor

fun f() {
    Ctor("a")
    Ctor(null, null)
}
```

### null-marked-constructor-is-checked

Section: [8.1.6](../08-java-interop.md#816-null-marked-code).

```java
// file: p/Ctor.java
package p;

import org.jspecify.annotations.NullMarked;

public class Ctor {
    @NullMarked
    public Ctor(String s) { }
}
```

```kotlin
import p.Ctor

fun f() {
    Ctor(null)                         // error: the parameter is non-null
}
```

### null-marked-and-null-unmarked

Section: [8.1.6](../08-java-interop.md#816-null-marked-code). If a class has both annotations, neither applies, and an implementation should warn.

```java
// file: p/Twice.java
package p;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.NullUnmarked;

@NullMarked
@NullUnmarked
public class Twice {
    public static String s() { return "s"; }
}
```

```kotlin
import p.Twice

fun f() {
    val s: String = Twice.s()          // error: the class is not null-marked
}
```

### null-marked-package

Section: [8.1.6](../08-java-interop.md#816-null-marked-code). The package `p` is null-marked.

```java
// file: p/package-info.java
@NullMarked
package p;

import org.jspecify.annotations.NullMarked;
```

```java
// file: p/A.java
package p;

public class A {
    public static String s() { return "a"; }
}
```

```kotlin
import p.A

fun main() {
    val s: String = A.s()
    println(s)                         // prints: a
}
```

### packages-are-not-nested

Section: [8.1.6](../08-java-interop.md#816-null-marked-code). Marking `p` does not mark `p.sub`.

```java
// file: p/package-info.java
@NullMarked
package p;

import org.jspecify.annotations.NullMarked;
```

```java
// file: p/sub/B.java
package p.sub;

public class B {
    public static String s() { return "b"; }
}
```

```kotlin
import p.sub.B

fun f() {
    val s: String = B.s()              // error: p.sub is not null-marked
}
```

### built-in-types-are-serializable

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 7. Arrays, including those of primitive types, are also `Cloneable`.

```kotlin
fun ser(x: java.io.Serializable) { println("ok") }
fun cl(x: Cloneable) { println("ok") }

fun main() {
    ser("a")                           // prints: ok
    ser(1)                             // prints: ok
    ser('a')                           // prints: ok
    ser(true)                          // prints: ok
    ser(Array<Int>(1))                 // prints: ok
    cl(Array<String>(1))               // prints: ok
}
```

### built-in-types-have-no-other-java-supertypes

Section: [8.1.2](../08-java-interop.md#812-mapping-of-types), rule 7. The supertypes of the rule are not candidates for a common supertype.

```kotlin
class S : java.io.Serializable

fun f(x: java.lang.constant.Constable) { }

fun g(c: Boolean) {
    f("a")                             // error: String is not a Constable in Garlic
    val x = if c { 1 } else { S() }
    val y: java.io.Serializable = x    // error: the type of x is Any
}
```

### to-string-of-java-classes

Section: [8.1.3](../08-java-interop.md#813-nullness), the list of positions that are non-null.

```java
// file: p/Named.java
package p;

public class Named {
    @Override public String toString() { return "named"; }
}
```

```kotlin
import p.Named

fun main() {
    val s: String = Named().toString()
    println(s.length)                  // prints: 5
}
```

## 8.2 Java members in Garlic

### static-and-instance-members

Section: [8.2.1](../08-java-interop.md#821-access), rule 1. A static method is inherited by a subclass.

```java
// file: p/Base.java
package p;

public class Base {
    public static int twice(int n) { return n * 2; }
    public int id() { return 7; }
}
```

```java
// file: p/Sub.java
package p;

public class Sub extends Base { }
```

```kotlin
import p.Sub

fun main() {
    println(Sub.twice(4))              // prints: 8
    println(Sub().id())                // prints: 7
}
```

### static-members-need-the-class-name

Section: [8.2.1](../08-java-interop.md#821-access), rule 1. The static method of an interface is not inherited.

```java
// file: p/Base.java
package p;

public class Base {
    public static int twice(int n) { return n * 2; }
    public int id() { return 7; }
}
```

```java
// file: p/Sub.java
package p;

public class Sub extends Base { }
```

```java
// file: p/Maker.java
package p;

public interface Maker {
    static int make() { return 1; }
}
```

```java
// file: p/Impl.java
package p;

public class Impl implements Maker { }
```

```kotlin
import p.Impl
import p.Sub

fun f() {
    Sub().twice(4)                     // error: twice is static
    Sub.id()                           // error: id is an instance member
    Impl.make()                        // error: not inherited from the interface
    p.Maker.make()                     // OK
}
```

### visibility-in-the-same-package

Section: [8.2.1](../08-java-interop.md#821-access), rule 2. The Garlic file is in the package of the Java class.

```java
// file: p/Vis.java
package p;

public class Vis {
    public int a() { return 1; }
    protected int b() { return 2; }
    int c() { return 3; }
    private int d() { return 4; }
}
```

```kotlin
package p

fun main() {
    val v = Vis()
    println(v.a())                     // prints: 1
    println(v.b())                     // prints: 2
    println(v.c())                     // prints: 3
}
```

### private-java-members

Section: [8.2.1](../08-java-interop.md#821-access), rule 2.

```java
// file: p/Vis.java
package p;

public class Vis {
    public int a() { return 1; }
    protected int b() { return 2; }
    int c() { return 3; }
    private int d() { return 4; }
}
```

```kotlin
package p

fun f(v: Vis) {
    v.d()                              // error: d is private
}
```

### visibility-in-another-package

Section: [8.2.1](../08-java-interop.md#821-access), rule 2.

```java
// file: p/Vis.java
package p;

public class Vis {
    public int a() { return 1; }
    protected int b() { return 2; }
    int c() { return 3; }
    private int d() { return 4; }
}
```

```kotlin
import p.Vis

fun f(v: Vis) {
    v.a()                              // OK
    v.b()                              // error: b is protected
    v.c()                              // error: c is visible only in its package
}
```

### java-class

Section: [8.2.1](../08-java-interop.md#821-access), rule 3.

```kotlin
fun main() {
    val s = "a"
    println(s.javaClass)               // prints: class java.lang.String
    println(s.javaClass == s::class)   // prints: true
}
```

### members-of-object

Section: [8.2.1](../08-java-interop.md#821-access), rule 3.

```kotlin
fun f(t: Thread) {
    t.getClass()                       // error: use t.javaClass
    t.wait()                           // error: not available
    t.notifyAll()                      // error: not available
    println(t.hashCode())              // OK: a member of Any
}
```

### static-members-of-mapped-classes

Section: [8.2.1](../08-java-interop.md#821-access), rule 4.

```kotlin
fun main() {
    println(java.lang.Integer.bitCount(5))    // prints: 2
    println(Integer.MAX_VALUE)                // prints: 2147483647
}
```

### java-enum-class

Section: [8.2.1](../08-java-interop.md#821-access), rule 5, and [8.1.3](../08-java-interop.md#813-nullness). The `when` is exhaustive, and an entry is not nullable.

```java
// file: p/Level.java
package p;

public enum Level { LOW, HIGH }
```

```kotlin
import p.Level

fun text(x: Level): String = when x {
    Level.LOW -> "low"
    Level.HIGH -> "high"
}

fun main() {
    val x: Level = Level.HIGH
    println(text(x))                   // prints: high
    println(x.name)                    // prints: HIGH
    val i: Int = x.ordinal
    println(i)                         // prints: 1
    println(Level.entries.size)        // prints: 2
    println(Level.valueOf("LOW"))      // prints: LOW
    println(Level.valueOf("MID"))      // prints: null
}
```

### java-enum-methods-are-replaced

Section: [8.2.1](../08-java-interop.md#821-access), rule 5.

```java
// file: p/Level.java
package p;

public enum Level { LOW, HIGH }
```

```kotlin
import p.Level

fun f(x: Level) {
    x.name()                           // error: name is a property
    Level.values()                     // error: use Level.entries
    val y: Level = Level.valueOf("LOW")    // error: the result is nullable
}
```

### java-sealed-interface

Section: [8.2.1](../08-java-interop.md#821-access), rule 6.

```java
// file: p/Shape.java
package p;

public sealed interface Shape {
    record Dot() implements Shape { }
    record Line(int length) implements Shape { }
}
```

```kotlin
import p.Shape

fun size(s: Shape): Int32 = when s {
    is Shape.Dot -> 0
    is Shape.Line -> s.length
}

fun main() {
    println(size(Shape.Dot()))         // prints: 0
    println(size(Shape.Line(3)))       // prints: 3
}
```

### java-sealed-class-that-is-not-abstract

Section: [8.2.1](../08-java-interop.md#821-access), rule 6. A `Node` need not be a `Leaf`.

```java
// file: p/Node.java
package p;

public sealed class Node permits Leaf { }
```

```java
// file: p/Leaf.java
package p;

public final class Leaf extends Node { }
```

```kotlin
import p.Leaf
import p.Node

fun f(n: Node): Int {
    return when n {                    // error: not exhaustive
        is Leaf -> 1
    }
}
```

### java-fields

Section: [8.2.2](../08-java-interop.md#822-fields).

```java
// file: p/Fields.java
package p;

public class Fields {
    public int count = 1;
    public final String label = "x";
    public static int total = 10;
    public static final int LIMIT = 3;
    public static final String TAG = "t";
    public static final Object KEY = "k";
}
```

```kotlin
import p.Fields

fun main() {
    val f = Fields()
    f.count = 5
    f.count += 1
    println(f.count)                   // prints: 6
    println(f.label?.length)           // prints: 1
    Fields.total++
    println(Fields.total)              // prints: 11
}
```

### final-fields-and-smart-casts

Section: [8.2.2](../08-java-interop.md#822-fields).

```java
// file: p/Fields.java
package p;

public class Fields {
    public int count = 1;
    public final String label = "x";
    public static int total = 10;
    public static final int LIMIT = 3;
    public static final String TAG = "t";
    public static final Object KEY = "k";
}
```

```kotlin
import p.Fields

fun f(x: Fields) {
    x.label = "y"                      // error: the field is final
    if x.label != null {
        println(x.label.length)        // error: a field is not stable
    }
    if val s = x.label; s != null {
        println(s.length)              // OK
    }
}
```

### java-constants

Section: [8.2.2](../08-java-interop.md#822-fields), and [8.1.3](../08-java-interop.md#813-nullness). The type of `TAG` is `String`, not `String?`.

```java
// file: p/Fields.java
package p;

public class Fields {
    public int count = 1;
    public final String label = "x";
    public static int total = 10;
    public static final int LIMIT = 3;
    public static final String TAG = "t";
    public static final Object KEY = "k";
}
```

```kotlin
import p.Fields

const val DOUBLE_LIMIT: Int32 = Fields.LIMIT * 2
const val TAG_2 = Fields.TAG + "2"

fun main() {
    val t: String = Fields.TAG
    println(DOUBLE_LIMIT)              // prints: 6
    println(TAG_2)                     // prints: t2
    println(t)                         // prints: t
}
```

### final-field-that-is-not-a-constant

Section: [8.2.2](../08-java-interop.md#822-fields), and [8.1.3](../08-java-interop.md#813-nullness).

```java
// file: p/Fields.java
package p;

public class Fields {
    public int count = 1;
    public final String label = "x";
    public static int total = 10;
    public static final int LIMIT = 3;
    public static final String TAG = "t";
    public static final Object KEY = "k";
}
```

```kotlin
import p.Fields

const val T: Int32 = Fields.total      // error: total is not a constant

fun f() {
    val k: Any = Fields.KEY            // error: KEY is an Any?
}
```

### java-overloads

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rule 1.

```java
// file: p/Over.java
package p;

public class Over {
    public static String f(int x) { return "int"; }
    public static String f(long x) { return "long"; }
    public static String f(Object x) { return "Object"; }
    public static int count(String... xs) { return xs.length; }
}
```

```kotlin
import p.Over

fun main() {
    val i: Int32 = 1
    println(Over.f(1))                 // prints: long
    println(Over.f(i))                 // prints: int
    println(Over.f("a"))               // prints: Object
}
```

### constructor-calls-are-not-nullable

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rule 1.

```kotlin
fun main() {
    val sb: StringBuilder = StringBuilder("a")
    sb.append("b")
    println(sb)                        // prints: ab
}
```

### java-varargs

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rule 2. The elements are `String?`.

```java
// file: p/Over.java
package p;

public class Over {
    public static String f(int x) { return "int"; }
    public static String f(long x) { return "long"; }
    public static String f(Object x) { return "Object"; }
    public static int count(String... xs) { return xs.length; }
}
```

```kotlin
import p.Over

fun main() {
    val xs: Array<String> = arrayOf("a", "b")
    println(Over.count())              // prints: 0
    println(Over.count("a", null))     // prints: 2
    println(Over.count(*xs, "c"))      // prints: 3
}
```

### java-varargs-need-a-spread

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rules 2 and 3.

```java
// file: p/Over.java
package p;

public class Over {
    public static String f(int x) { return "int"; }
    public static String f(long x) { return "long"; }
    public static String f(Object x) { return "Object"; }
    public static int count(String... xs) { return xs.length; }
}
```

```kotlin
import p.Over

fun f(xs: Array<String>) {
    Over.count(xs)                     // error: an array is passed as *xs
    Over.f(x = 1)                      // error: Java arguments cannot be named
}
```

### java-methods-as-operators

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rule 4, and [8.1.3](../08-java-interop.md#813-nullness) for `iterator()`.

```kotlin
fun main() {
    val xs = java.util.ArrayList<String>()
    xs.add("a")
    xs.add("b")
    xs[0] = "c"
    println(xs[0])                     // prints: c
    println("b" in xs)                 // prints: true
    for x in xs {
        println(x?.length)             // prints: 1 | 1
    }
}
```

### java-operator-by-name

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rule 4.

```java
// file: p/Vec.java
package p;

public class Vec {
    public final int x;
    public Vec(int x) { this.x = x; }
    public Vec plus(Vec o) { return new Vec(x + o.x); }
    public int contains(int n) { return 0; }
}
```

```kotlin
import p.Vec

fun main() {
    val v = Vec(1) + Vec(2)
    println(v?.x)                      // prints: 3
}
```

### java-methods-that-are-not-operators

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rules 4 and 5.

```java
// file: p/Vec.java
package p;

public class Vec {
    public final int x;
    public Vec(int x) { this.x = x; }
    public Vec plus(Vec o) { return new Vec(x + o.x); }
    public int contains(int n) { return 0; }
}
```

```kotlin
import p.Vec

fun f(a: Vec, b: Vec, xs: java.util.List<String>, i: Int) {
    println(1 in a)                    // error: contains does not return a boolean
    println(a plus b)                  // error: Java methods are not infix
    println(xs[i])                     // error: the index is an Int32
    println(xs[i.toInt32()])           // OK
}
```

### non-null-type-arguments-for-java-parameters

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rule 6. `java.util.List<String>` and `java.util.List<String?>` are both accepted, also inside other type arguments and in inference.

```java
// file: p/Lists.java
package p;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public class Lists {
    public static int size(List<String> xs) { return xs.size(); }
    public static int deep(Map<String, List<String>> m) { return m.size(); }
    public static <T> T first(List<T> xs) { return xs.get(0); }
    public static int compare(Comparator<? super String> c) { return c.compare("a", "bb"); }
    public static void addNull(List<String> xs) { xs.add(null); }
    public static int nullable(List<@Nullable String> xs) { return xs.size(); }
}
```

```kotlin
import p.Lists

fun main() {
    val xs = java.util.ArrayList<String>()
    xs.add("a")
    val ys = java.util.ArrayList<String?>()
    println(Lists.size(xs))            // prints: 1
    println(Lists.size(ys))            // prints: 0
    val m = java.util.HashMap<String, java.util.List<String>>()
    println(Lists.deep(m))             // prints: 0
    val s: String? = Lists.first(xs)
    println(s)                         // prints: a
    val c = java.util.Comparator<String> { a: String, b: String -> b.length.compareTo(a.length) }
    println(Lists.compare(c))          // prints: 1
    Lists.addNull(xs)
    println(xs.get(1))                 // prints: null
}
```

### type-arguments-that-java-parameters-do-not-accept

Section: [8.2.3](../08-java-interop.md#823-methods-and-constructors), rule 6.

```java
// file: p/Lists.java
package p;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public class Lists {
    public static int size(List<String> xs) { return xs.size(); }
    public static int deep(Map<String, List<String>> m) { return m.size(); }
    public static <T> T first(List<T> xs) { return xs.get(0); }
    public static int compare(Comparator<? super String> c) { return c.compare("a", "bb"); }
    public static void addNull(List<String> xs) { xs.add(null); }
    public static int nullable(List<@Nullable String> xs) { return xs.size(); }
}
```

```kotlin
import p.Lists

fun f(xs: java.util.List<String>, ys: java.util.List<Int>) {
    Lists.nullable(xs)                 // error: the annotation requires a List<String?>
    Lists.size(ys)                     // error: Int is not String
    val zs: java.util.List<String?> = xs    // error: not an argument of a Java method
}
```

### getters-and-setters

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rules 1 to 4.

```java
// file: p/User.java
package p;

public class User {
    private String name = "none";
    private boolean active;
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public boolean isActive() { return active; }
    public User setActive(boolean active) { this.active = active; return this; }
    public String getURL() { return "u"; }
    public String getURLName() { return "n"; }
    public static int getCount() { return 1; }
    public String getPart(int i) { return "p"; }
    public String getaway() { return "g"; }
    public String get1() { return "1"; }
    public void getNothing() { }
    public void setOnly(int x) { }
}
```

```kotlin
import p.User

fun main() {
    val u = User()
    u.name = "Ann"
    println(u.name)                    // prints: Ann
    println(u.getName())               // prints: Ann
    println(u.isActive)                // prints: false
    u.isActive = true
    println(u.isActive)                // prints: true
    println(u.url)                     // prints: u
    println(u.urlName)                 // prints: n
}
```

### methods-that-are-not-getters

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rules 1, 2, 4, and 6.

```java
// file: p/User.java
package p;

public class User {
    private String name = "none";
    private boolean active;
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public boolean isActive() { return active; }
    public User setActive(boolean active) { this.active = active; return this; }
    public String getURL() { return "u"; }
    public String getURLName() { return "n"; }
    public static int getCount() { return 1; }
    public String getPart(int i) { return "p"; }
    public String getaway() { return "g"; }
    public String get1() { return "1"; }
    public void getNothing() { }
    public void setOnly(int x) { }
}
```

```kotlin
import p.User

fun f(u: User) {
    u.url = "x"                        // error: there is no setter
    println(User.count)                // error: getCount is static
    println(u.part)                    // error: getPart has a parameter
    println(u.away)                    // error: getaway is not a getter
    println(u.`1`)                     // error: 1 is not an identifier
    println(u.nothing)                 // error: getNothing returns void
    u.only = 1                         // error: there is no getter
}
```

### setter-that-accepts-more

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 4. The property `b` is a `String`, and its setter accepts a `String?`.

```java
// file: p/Conf.java
package p;

import org.jetbrains.annotations.NotNull;

public class Conf {
    private String a = "a", b = "b";
    public String getA() { return a; }
    public void setA(@NotNull String a) { this.a = a; }
    public @NotNull String getB() { return b; }
    public void setB(String b) { this.b = b; }
}
```

```kotlin
import p.Conf

fun main() {
    val c = Conf()
    c.b = "x"
    val s: String = c.b
    println(s)                         // prints: x
    c.setA("y")
    println(c.a)                       // prints: y
}
```

### setter-that-accepts-less

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 4.

```java
// file: p/Conf.java
package p;

import org.jetbrains.annotations.NotNull;

public class Conf {
    private String a = "a", b = "b";
    public String getA() { return a; }
    public void setA(@NotNull String a) { this.a = a; }
    public @NotNull String getB() { return b; }
    public void setB(String b) { this.b = b; }
}
```

```kotlin
import p.Conf

fun f(c: Conf) {
    c.a = "x"                          // error: a is a val, because setA requires a String
    c.b = null                         // error: b is a String
}
```

### record-components

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 5.

```java
// file: p/Point.java
package p;

public record Point(int x, int y) { }
```

```kotlin
import p.Point

fun main() {
    val q = Point(1, 2)
    println(q.x)                       // prints: 1
    println(q.y())                     // prints: 2
}
```

### getters-with-the-same-name

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 6.

```java
// file: p/Twice.java
package p;

public class Twice {
    public int getUrl() { return 1; }
    public int getURL() { return 2; }
}
```

```kotlin
import p.Twice

fun f(t: Twice) {
    println(t.url)                     // error: getUrl or getURL
    println(t.getUrl())                // OK
}
```

### field-before-getter

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 7.

```java
// file: p/Both.java
package p;

public class Both {
    public int size = 1;
    public int getSize() { return 2; }
}
```

```kotlin
import p.Both

fun main() {
    println(Both().size)               // prints: 1
    println(Both().getSize())          // prints: 2
}
```

### synthetic-properties-are-not-stable

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 8.

```java
// file: p/User.java
package p;

public class User {
    private String name = "none";
    private boolean active;
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public boolean isActive() { return active; }
    public User setActive(boolean active) { this.active = active; return this; }
    public String getURL() { return "u"; }
    public String getURLName() { return "n"; }
    public static int getCount() { return 1; }
    public String getPart(int i) { return "p"; }
    public String getaway() { return "g"; }
    public String get1() { return "1"; }
    public void getNothing() { }
    public void setOnly(int x) { }
}
```

```kotlin
import p.User

fun f(u: User) {
    if u.name != null {
        println(u.name.length)         // error: u.name is a call
    }
}
```

### getter-overridden-in-garlic

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 9. The type of the property is that of the override.

```java
// file: p/User.java
package p;

public class User {
    public String getName() { return null; }
}
```

```kotlin
import p.User

class Ann : User() {
    override fun getName(): String = "Ann"
    fun getAge(): Int = 3
}

fun main() {
    val n: String = Ann().name
    println(n)                         // prints: Ann
}
```

### garlic-functions-are-not-getters

Section: [8.2.4](../08-java-interop.md#824-getters-and-setters), rule 9.

```kotlin
class A {
    fun getAge(): Int = 3
}

fun f() {
    println(A().age)                   // error: getAge does not override a Java getter
}
```

### keys-and-elements-of-java-collections

Section: [8.2.5](../08-java-interop.md#825-members-of-the-java-collections). The literals are `Int32` values, because the key type and the element type are `Int32`.

```kotlin
fun main() {
    val m = java.util.HashMap<Int32, String>()
    m.put(1, "a")
    println(m.get(1))                  // prints: a
    println(m[1])                      // prints: a
    println(m.containsKey(1))          // prints: true
    println(m.getOrDefault(2, "z"))    // prints: z
    println(m.remove(1, "a"))          // prints: true
    val xs = java.util.ArrayList<Int32>()
    xs.add(5)
    xs.add(6)
    println(xs.indexOf(6))             // prints: 1
    println(xs.contains(5))            // prints: true
    println(xs.remove(5))              // prints: true
    println(xs.removeAt(0))            // prints: 6
    println(xs.size())                 // prints: 0
}
```

### wrong-keys-and-elements

Section: [8.2.5](../08-java-interop.md#825-members-of-the-java-collections), and rules 1 and 3.

```kotlin
fun f(m: java.util.HashMap<Int32, String>, xs: java.util.ArrayList<String>, ys: java.util.List<Int>, i: Int) {
    m.get(i)                           // error: an Int is not an Int32
    m.containsValue(1)                 // error: the values are String
    xs.remove(0)                       // error: 0 is not a String
    xs.contains(i)                     // error: i is not a String
    xs.removeAll(ys)                   // error: the elements are String
}
```

### projected-java-collections

Section: [8.2.5](../08-java-interop.md#825-members-of-the-java-collections), rule 2.

```kotlin
fun has(xs: java.util.List<out Number?>, n: Number): Boolean = xs.contains(n)

fun hasAny(xs: java.util.List<*>, x: Any?): Boolean = xs.contains(x)

fun main() {
    val xs = java.util.ArrayList<Int32?>()
    xs.add(5)
    val five: Int32 = 5
    println(has(xs, five))             // prints: true
    println(hasAny(xs, "a"))           // prints: false
}
```

### default-of-a-projected-java-map

Section: [8.2.5](../08-java-interop.md#825-members-of-the-java-collections), rule 2.

```kotlin
fun f(m: java.util.Map<String, out Number>) {
    m.get("a")                         // OK
    m.getOrDefault("a", 1)             // error: the second parameter accepts only null
}
```

### null-from-a-non-null-method

Section: [8.2.6](../08-java-interop.md#826-null-checks), rule 1.

```java
// file: p/Liar.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Liar {
    public String field = null;
    public static String name() { return null; }
    public static String[] array() { return new String[1]; }
}
```

```kotlin
import p.Liar

fun main() {
    println("start")                   // prints: start
    val s = Liar.name()                // panics
    println("end")
}
```

### null-from-a-non-null-field

Section: [8.2.6](../08-java-interop.md#826-null-checks), rule 1.

```java
// file: p/Liar.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Liar {
    public String field = null;
    public static String name() { return null; }
    public static String[] array() { return new String[1]; }
}
```

```kotlin
import p.Liar

fun main() {
    val x = Liar()
    println("start")                   // prints: start
    val s = x.field                    // panics
    println("end")
}
```

### elements-of-an-array-are-not-checked

Section: [8.2.6](../08-java-interop.md#826-null-checks), rules 3 and 4.

```java
// file: p/Liar.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Liar {
    public String field = null;
    public static String name() { return null; }
    public static String[] array() { return new String[1]; }
}
```

```kotlin
import p.Liar

fun main() {
    val xs: Array<String> = Liar.array()
    println(xs.size)                   // prints: 1
    val s = xs[0]
    println("read")                    // prints: read
    println(s.length)                  // panics
}
```

### null-from-a-generic-method

Section: [8.2.6](../08-java-interop.md#826-null-checks), rules 1 and 3. The type of `first()` is `T`, which is `String` here.

```java
// file: p/Src.java
package p;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class Src {
    public interface Items<T> { T first(); }
    public static Items<String> items() { return () -> null; }
}
```

```kotlin
import p.Src

fun main() {
    val xs = Src.items()
    println("start")                   // prints: start
    val s: String = xs.first()         // panics
    println("end")
}
```

### sam-with-declared-parameter-types

Section: [8.2.7](../08-java-interop.md#827-sam-conversion), rules 1 to 3. `equals` of `Comparator` is not counted.

```java
// file: p/Calls.java
package p;

import java.util.Comparator;
import org.jetbrains.annotations.Nullable;

public class Calls {
    public interface Maybe { void take(@Nullable String s); }
    public interface Generic { <T> void run(T x); }
    public interface Two { void a(); void b(); }
    public static int compare(Comparator<? super String> c, String a, String b) { return c.compare(a, b); }
    public static void maybe(Maybe m) { m.take(null); }
    public static void generic(Generic g) { }
    public static void two(Two t) { }
}
```

```kotlin
import p.Calls

fun main() {
    val c = java.util.Comparator<String?> { a: String, b: String -> a.length.compareTo(b.length) }
    println(Calls.compare(c, "a", "bb"))                                       // prints: -1
    println(Calls.compare({ a: String, b: String -> b.compareTo(a) }, "a", "b"))    // prints: 1
    println(Calls.compare(fun(a: String, b: String): Int32 { return 0 }, "a", "b"))    // prints: 0
}
```

### sam-parameters-without-types-are-nullable

Section: [8.2.7](../08-java-interop.md#827-sam-conversion), rules 1 to 3.

```java
// file: p/Calls.java
package p;

import java.util.Comparator;
import org.jetbrains.annotations.Nullable;

public class Calls {
    public interface Maybe { void take(@Nullable String s); }
    public interface Generic { <T> void run(T x); }
    public interface Two { void a(); void b(); }
    public static int compare(Comparator<? super String> c, String a, String b) { return c.compare(a, b); }
    public static void maybe(Maybe m) { m.take(null); }
    public static void generic(Generic g) { }
    public static void two(Two t) { }
}
```

```kotlin
import p.Calls

fun f() {
    Calls.compare({ a, b -> a.compareTo(b) }, "a", "b")        // error: a and b are String?
    Calls.compare({ a, b -> (a ?: "").compareTo(b ?: "") }, "a", "b")    // OK
}
```

### sam-parameter-that-receives-null

Section: [8.2.6](../08-java-interop.md#826-null-checks), rule 2.

```java
// file: p/Calls.java
package p;

import java.util.Comparator;
import org.jetbrains.annotations.Nullable;

public class Calls {
    public interface Maybe { void take(@Nullable String s); }
    public interface Generic { <T> void run(T x); }
    public interface Two { void a(); void b(); }
    public static int compare(Comparator<? super String> c, String a, String b) { return c.compare(a, b); }
    public static void maybe(Maybe m) { m.take(null); }
    public static void generic(Generic g) { }
    public static void two(Two t) { }
}
```

```kotlin
import p.Calls

fun main() {
    println("start")                   // prints: start
    Calls.compare({ a: String, b: String -> 0 }, "a", null)    // panics
    println("end")
}
```

### sam-parameter-that-is-annotated-nullable

Section: [8.2.7](../08-java-interop.md#827-sam-conversion), rule 4.

```java
// file: p/Calls.java
package p;

import java.util.Comparator;
import org.jetbrains.annotations.Nullable;

public class Calls {
    public interface Maybe { void take(@Nullable String s); }
    public interface Generic { <T> void run(T x); }
    public interface Two { void a(); void b(); }
    public static int compare(Comparator<? super String> c, String a, String b) { return c.compare(a, b); }
    public static void maybe(Maybe m) { m.take(null); }
    public static void generic(Generic g) { }
    public static void two(Two t) { }
}
```

```kotlin
import p.Calls

fun f() {
    Calls.maybe { s: String -> }       // error: null is an expected argument
    Calls.maybe { s: String? -> }      // OK
}
```

### sam-with-function-values

Section: [8.2.7](../08-java-interop.md#827-sam-conversion), rule 4.

```java
// file: p/Calls.java
package p;

import java.util.Comparator;
import org.jetbrains.annotations.Nullable;

public class Calls {
    public interface Maybe { void take(@Nullable String s); }
    public interface Generic { <T> void run(T x); }
    public interface Two { void a(); void b(); }
    public static int compare(Comparator<? super String> c, String a, String b) { return c.compare(a, b); }
    public static void maybe(Maybe m) { m.take(null); }
    public static void generic(Generic g) { }
    public static void two(Two t) { }
}
```

```kotlin
import p.Calls

fun byLength(a: String, b: String): Int32 = a.length.compareTo(b.length)

fun nullable(a: String?, b: String?): Int32 = 0

fun f() {
    Calls.compare(::byLength, "a", "b")    // error: the parameters are String?
    Calls.compare(::nullable, "a", "b")    // OK
}
```

### interfaces-without-sam-conversion

Section: [8.2.7](../08-java-interop.md#827-sam-conversion), first paragraph.

```java
// file: p/Calls.java
package p;

import java.util.Comparator;
import org.jetbrains.annotations.Nullable;

public class Calls {
    public interface Maybe { void take(@Nullable String s); }
    public interface Generic { <T> void run(T x); }
    public interface Two { void a(); void b(); }
    public static int compare(Comparator<? super String> c, String a, String b) { return c.compare(a, b); }
    public static void maybe(Maybe m) { m.take(null); }
    public static void generic(Generic g) { }
    public static void two(Two t) { }
}
```

```kotlin
import p.Calls

fun f() {
    Calls.generic { x -> }             // error: the method has a type parameter
    Calls.two { }                      // error: two abstract methods
}
```

## 8.3 Inheriting from Java classes

### java-superclass-and-interface

Section: [8.3.1](../08-java-interop.md#831-java-supertypes), rule 3. A `protected` constructor can be called in the supertype list and by `super(...)`.

```java
// file: p/Handler.java
package p;

import java.util.List;

public class Handler {
    public Handler(String name) { System.out.println("new " + name); }
    protected Handler() { }
    public void handle(String name, List<String> xs) { System.out.println("Java"); }
    public List<String> names() { return null; }
    public static void run(Handler h) { h.handle("a", List.of("b", "cd")); }
    public static void runNull(Handler h) { h.handle(null, null); }
}
```

```java
// file: p/Task.java
package p;

public interface Task { void run(); }
```

```kotlin
import p.Handler
import p.Task

class A : Handler("a"), Task {
    override fun run() { println("run") }
}

class B : Handler()

class C : Handler {
    constructor(n: Int) : super()
    constructor(s: String) : super(s)
}

interface Job : Task {
    fun twice() {
        run()
        run()
    }
}

class D : Job {
    override fun run() { println("d") }
}

fun main() {
    A().run()                          // prints: new a | run
    B()
    C(1)
    C("c")                             // prints: new c
    D().twice()                        // prints: d | d
}
```

### java-types-that-cannot-be-supertypes

Section: [8.3.1](../08-java-interop.md#831-java-supertypes), rules 1 and 2.

```java
// file: p/Types.java
package p;

public class Types {
    public static final class Fin { }
    public record Rec(int x) { }
    public enum Color { RED }
    public @interface Mark { }
    public sealed interface Shape permits Square { }
    public static final class Square implements Shape { }
}
```

```kotlin
import p.Types

class A : Types.Fin()                  // error: final
class B : Types.Rec(1)                 // error: a record is final
class C : Types.Color()                // error: an enum class
class D : Types.Mark                   // error: an annotation interface
class E : Types.Shape                  // error: sealed
class F : java.lang.Record()           // error: Record cannot be a superclass
class G : Enum<G>("G", 0)              // error: Enum cannot be a superclass
```

### non-sealed-java-class

Section: [8.3.1](../08-java-interop.md#831-java-supertypes), rule 2.

```java
// file: p/Shape.java
package p;

public sealed interface Shape permits Shape.Free {
    non-sealed class Free implements Shape { }
}
```

```kotlin
import p.Shape

class Mine : Shape.Free()

fun main() {
    val s: Shape = Mine()
    println(s is Shape.Free)           // prints: true
}
```

### protected-java-constructor

Section: [8.3.1](../08-java-interop.md#831-java-supertypes), rule 3.

```java
// file: p/Handler.java
package p;

import java.util.List;

public class Handler {
    public Handler(String name) { System.out.println("new " + name); }
    protected Handler() { }
    public void handle(String name, List<String> xs) { System.out.println("Java"); }
    public List<String> names() { return null; }
    public static void run(Handler h) { h.handle("a", List.of("b", "cd")); }
    public static void runNull(Handler h) { h.handle(null, null); }
}
```

```kotlin
import p.Handler

class A : Handler() {
    fun make(): Handler = Handler()    // error: the constructor is protected
}
```

### generic-throwable

Section: [8.3.1](../08-java-interop.md#831-java-supertypes), rule 4.

```kotlin
class NotFound(key: String) : RuntimeException(key)
class Failed<T>(val value: T) : RuntimeException()     // error: a Throwable cannot have type parameters
```

### override-with-non-null-types

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rules 1 and 4. The parameters and the type arguments can be non-null, or nullable as in Java.

```java
// file: p/Handler.java
package p;

import java.util.List;

public class Handler {
    public Handler(String name) { System.out.println("new " + name); }
    protected Handler() { }
    public void handle(String name, List<String> xs) { System.out.println("Java"); }
    public List<String> names() { return null; }
    public static void run(Handler h) { h.handle("a", List.of("b", "cd")); }
    public static void runNull(Handler h) { h.handle(null, null); }
}
```

```kotlin
import p.Handler

class A : Handler() {
    override fun handle(name: String, xs: java.util.List<String>) {
        println(name.length + xs.size())
        println(xs.get(1)?.length)
    }
    override fun names(): java.util.List<String> = java.util.ArrayList<String>()
}

class B : Handler() {
    override fun handle(name: String?, xs: java.util.List<String?>?) {
        println(name)
    }
    override fun names(): java.util.List<String?>? = null
}

class C : Handler() {
    override fun handle(name: String, xs: java.util.List<String?>?) { println("C") }
}

fun main() {
    Handler.run(A())                   // prints: 3 | 2
    Handler.run(B())                   // prints: a
    Handler.runNull(B())               // prints: null
    Handler.run(C())                   // prints: C
}
```

### override-parameter-that-receives-null

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 1, and [8.2.6](../08-java-interop.md#826-null-checks), rule 2.

```java
// file: p/Handler.java
package p;

import java.util.List;

public class Handler {
    public Handler(String name) { System.out.println("new " + name); }
    protected Handler() { }
    public void handle(String name, List<String> xs) { System.out.println("Java"); }
    public List<String> names() { return null; }
    public static void run(Handler h) { h.handle("a", List.of("b", "cd")); }
    public static void runNull(Handler h) { h.handle(null, null); }
}
```

```kotlin
import p.Handler

class A : Handler() {
    override fun handle(name: String, xs: java.util.List<String>) { println("not executed") }
}

fun main() {
    Handler.runNull(A())               // panics
}
```

### override-with-other-parameter-types

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 1. An annotated position and the elements of an array keep their types.

```java
// file: p/Fixed.java
package p;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class Fixed {
    public void maybe(@Nullable String s) { }
    public void never(@NotNull String s) { }
    public void array(String[] a) { }
    public void var(String... a) { }
    public void number(int n) { }
}
```

```kotlin
import p.Fixed

class A : Fixed() {
    override fun maybe(s: String) { }              // error: annotated as nullable
    override fun never(s: String?) { }             // error: annotated as non-null
    override fun array(a: Array<out String>) { }   // error: the elements are String?
    override fun `var`(vararg a: String) { }       // error: the elements are String?
    override fun number(n: Int) { }                // error: int is Int32
}
```

### override-with-arrays

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rules 1 and 2.

```java
// file: p/Arrays2.java
package p;

public class Arrays2 {
    public void array(String[] a) { }
    public void rest(String... a) { }
    public <T> T[] fill(T[] a) { return a; }
    public static void run(Arrays2 x) {
        x.array(new String[] { "a" });
        x.rest("b", "c");
        System.out.println(x.fill(new Integer[] { 7 }).length);
    }
}
```

```kotlin
import p.Arrays2

class A : Arrays2() {
    override fun array(a: Array<out String?>) { println(a[0]) }
    override fun rest(vararg a: String?) { println(a.size) }
    override fun <T> fill(a: Array<T?>?): Array<T?>? = a
}

class B : Arrays2() {
    override fun array(a: Array<String?>?) { println("B") }
}

fun main() {
    Arrays2.run(A())                   // prints: a | 2 | 1
    B().array(null)                    // prints: B
}
```

### override-with-type-arguments

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 1. The types are compared after the type arguments have been substituted.

```java
// file: p/Sink.java
package p;

public interface Sink<T> {
    void accept(T x);
    static <T> void send(Sink<T> s, T x) { s.accept(x); }
}
```

```kotlin
import p.Sink

class A : Sink<String> { override fun accept(x: String) { println(x.length) } }
class B : Sink<String> { override fun accept(x: String?) { println(x) } }
class C : Sink<String?> { override fun accept(x: String) { println(x.length) } }
class D<T> : Sink<T> { override fun accept(x: T) { println(x) } }
class E : Sink<Int> { override fun accept(x: Int) { println(x + 1) } }

fun main() {
    Sink.send(A(), "abc")              // prints: 3
    Sink.send(B(), null)               // prints: null
    Sink.send(C(), "ab")               // prints: 2
    Sink.send(D<String>(), "d")        // prints: d
    Sink.send(E(), 1)                  // prints: 2
}
```

### override-of-primitive-and-boxed-parameters

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 3.

```java
// file: p/Both.java
package p;

public class Both {
    public void f(int x) { System.out.println("int"); }
    public void f(Integer x) { System.out.println("Integer"); }
    public void g(Integer x) { }
    public static void run(Both b) {
        b.f(1);
        b.f(Integer.valueOf(1));
        b.g(5);
    }
}
```

```kotlin
import p.Both

class A : Both() {
    override fun f(x: Int32) { println("A") }
    override fun g(x: Int32) { println(x) }
}

class B : Both() {
    override fun f(x: Int32?) { println("B") }
}

fun main() {
    Both.run(A())                      // prints: A | Integer | 5
    Both.run(B())                      // prints: int | B
}
```

### override-with-a-wrong-return-type

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 4.

```java
// file: p/Results.java
package p;

import java.util.List;
import org.jetbrains.annotations.NotNull;

public class Results {
    public String text() { return ""; }
    public @NotNull String sure() { return ""; }
    public String[] array() { return null; }
    public List<String> list() { return null; }
}
```

```kotlin
import p.Results

class A : Results() {
    override fun text(): Any = ""                      // error: Any is not a subtype of String?
    override fun sure(): String? = null                // error: String? is not a subtype of String
    override fun array(): Array<String> = Array<String>(1)     // error: the elements are String?
    override fun list(): java.util.List<Any>? = null   // error: the type argument is String or String?
}
```

### override-of-a-generic-java-method

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 5.

```java
// file: p/Maxes.java
package p;

public class Maxes {
    public <T extends Comparable<T>> T max(T a, T b) { return a; }
}
```

```kotlin
import p.Maxes

class A : Maxes() {
    override fun <T : Comparable<T>> max(a: T, b: T): T = if a.compareTo(b) < 0 { b } else { a }
}

fun main() {
    println(A().max("a", "b"))         // prints: b
}
```

### override-with-other-bounds

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 5.

```java
// file: p/Maxes.java
package p;

public class Maxes {
    public <T extends Comparable<T>> void max(T a) { }
}
```

```kotlin
import p.Maxes

class A : Maxes() {
    override fun <T> max(a: T) { }     // error: the bound Comparable<T> is missing
}
```

### override-of-a-garlic-override

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 6.

```java
// file: p/Sink.java
package p;

public interface Sink<T> { void accept(T x); }
```

```kotlin
import p.Sink

open class A : Sink<String> { override fun accept(x: String) { } }
class B : A() { override fun accept(x: String) { } }
class C : A() { override fun accept(x: String?) { } }      // error: A.accept has a String
```

### override-of-several-java-methods

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 7. The annotated method decides.

```java
// file: p/Plain.java
package p;

public interface Plain { void f(String s); }
```

```java
// file: p/Strict.java
package p;

import org.jetbrains.annotations.NotNull;

public interface Strict { void f(@NotNull String s); }
```

```kotlin
import p.Plain
import p.Strict

class A : Plain, Strict { override fun f(s: String) { } }
class B : Plain, Strict { override fun f(s: String?) { } }     // error: Strict.f has a String
```

### inherited-java-implementation

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 8.

```java
// file: p/Base.java
package p;

import java.util.List;

public class Base {
    public void add(List<String> xs) { System.out.println(xs.size()); }
    public String title() { return "Java"; }
}
```

```kotlin
import p.Base

interface Adder { fun add(xs: java.util.List<String>) }
interface Titled { fun title(): String? }

class A : Base(), Adder, Titled

fun main() {
    val a: Adder = A()
    a.add(java.util.ArrayList<String>())       // prints: 0
    val t: Titled = A()
    println(t.title())                 // prints: Java
}
```

### inherited-java-implementation-with-a-nullable-result

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 8.

```java
// file: p/Base.java
package p;

import java.util.List;

public class Base {
    public void add(List<String> xs) { System.out.println(xs.size()); }
    public String title() { return "Java"; }
}
```

```kotlin
import p.Base

interface Titled { fun title(): String }

class A : Base(), Titled               // error: Base.title returns a String?
class B : Base(), Titled { override fun title(): String = super.title() ?: "" }
```

### java-default-methods

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), second paragraph.

```java
// file: p/D1.java
package p;

public interface D1 { default String hi() { return "D1"; } }
```

```java
// file: p/D2.java
package p;

public interface D2 { default String hi() { return "D2"; } }
```

```java
// file: p/D3.java
package p;

public interface D3 extends D1 { default String hi() { return "D3"; } }
```

```java
// file: p/Impl.java
package p;

public class Impl implements D1 { }
```

```kotlin
import p.D1
import p.D2
import p.D3
import p.Impl

class A : D1
class B : D1 { override fun hi(): String = "B" + super.hi() }
class C : D1, D2 { override fun hi(): String = "${super<D1>.hi()}${super<D2>.hi()}" }
class D : Impl(), D3                   // D3.hi overrides D1.hi

fun main() {
    println(A().hi())                  // prints: D1
    println(B().hi())                  // prints: BD1
    println(C().hi())                  // prints: D1D2
    println(D().hi())                  // prints: D3
}
```

### conflicting-java-default-methods

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), second paragraph, and [7.7.5](../07-declarations.md#775-overriding), rule 6.

```java
// file: p/D1.java
package p;

public interface D1 { default String hi() { return "D1"; } }
```

```java
// file: p/D2.java
package p;

public interface D2 { default String hi() { return "D2"; } }
```

```java
// file: p/HasHi.java
package p;

public class HasHi { public String hi() { return "HasHi"; } }
```

```kotlin
import p.D1
import p.D2
import p.HasHi

class A : D1, D2                       // error: two implementations of hi
class B : HasHi(), D1                  // error: two implementations of hi
```

### java-methods-that-are-not-open

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), second paragraph and rule 10.

```java
// file: p/Closed.java
package p;

public class Closed {
    public final void fin() { }
    public static void stat() { }
    public String field = "";
    public void act() { }
    public String getName() { return ""; }
}
```

```kotlin
import p.Closed

class A : Closed() {
    override fun fin() { }             // error: final
    override fun stat() { }            // error: static
    override val field: String = ""    // error: a field is not open
    fun act() { }                      // error: override is missing
    override val name: String = ""     // error: getName is overridden as a function
}
```

### override-of-java-members-with-restricted-access

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 9. The Garlic file is in the package of the Java class.

```java
// file: p/Hidden.java
package p;

public abstract class Hidden {
    abstract void secret();
    protected void prot() { System.out.println("Java"); }
    public static void run(Hidden h) { h.secret(); h.prot(); }
}
```

```kotlin
package p

class A : Hidden() {
    override fun secret() { println("A") }
}

class B : Hidden() {
    public override fun secret() { println("B") }
    public override fun prot() { println("prot") }
}

class C : Hidden() {
    internal override fun secret() { println("C") }
}

fun main() {
    Hidden.run(A())                    // prints: A | Java
    B().secret()                       // prints: B
    B().prot()                         // prints: prot
    C().secret()                       // prints: C
}
```

### abstract-java-method-that-is-not-visible

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rule 9.

```java
// file: p/Hidden.java
package p;

public abstract class Hidden {
    abstract void secret();
    protected void prot() { }
}
```

```kotlin
package q

import p.Hidden

abstract class A : Hidden()
class B : Hidden()                     // error: secret is abstract and not visible
abstract class C : Hidden() {
    private override fun prot() { }    // error: less visible than protected
}
```

### override-of-a-java-operator

Section: [8.3.2](../08-java-interop.md#832-overriding-java-methods), rules 1, 4, and 10. `get` and `iterator` can be used as operators.

```kotlin
class Names : java.lang.Iterable<String> {
    override fun iterator(): java.util.Iterator<String> = One()
}

class One : java.util.Iterator<String> {
    var done = false
    override fun hasNext(): Boolean = !done
    override fun next(): String {
        done = true
        return "one"
    }
}

class Fixed : java.util.AbstractList<String>() {
    override fun size(): Int32 = 1
    override fun get(index: Int32): String = "x"
}

fun main() {
    for n in Names() { println(n) }    // prints: one
    println(Fixed()[0].length)         // prints: 1
}
```

### java-collections-implemented-in-garlic

Section: [8.3.3](../08-java-interop.md#833-overriding-members-of-the-java-collections), and rule 1. Arguments of a wrong type, and `null`, do not reach the body.

```java
// file: p/Raw.java
package p;

import java.util.List;
import java.util.Map;

public class Raw {
    @SuppressWarnings("unchecked")
    public static void list(List xs, Object o) {
        System.out.println(xs.contains(o));
        System.out.println(xs.indexOf(o));
        System.out.println(xs.remove(0));
    }
    @SuppressWarnings("unchecked")
    public static void map(Map m, Object o) {
        System.out.println(m.get(o));
        System.out.println(m.getOrDefault(o, "default"));
        System.out.println(m.containsKey(o));
    }
}
```

```kotlin
import p.Raw

class L : java.util.AbstractList<String>() {
    override fun size(): Int32 = 1
    override fun get(index: Int32): String = "x"
    override fun contains(o: String): Boolean = true
    override fun indexOf(o: String): Int32 = 5
    override fun removeAt(index: Int32): String = "removed"
}

class M : java.util.HashMap<String, String>() {
    override fun get(key: String): String? = "v"
    override fun getOrDefault(key: String, defaultValue: String): String = "w"
    override fun containsKey(key: String): Boolean = true
}

fun main() {
    Raw.list(L(), "a")                 // prints: true | 5 | removed
    Raw.list(L(), 1)                   // prints: false | -1 | removed
    Raw.list(L(), null)                // prints: false | -1 | removed
    Raw.map(M(), "a")                  // prints: v | w | true
    Raw.map(M(), 1)                    // prints: null | default | false
    Raw.map(M(), null)                 // prints: null | default | false
}
```

### generic-java-collection-implemented-in-garlic

Section: [8.3.3](../08-java-interop.md#833-overriding-members-of-the-java-collections), rules 2 and 3.

```java
// file: p/Numbers.java
package p;

import java.util.Collection;
import java.util.List;

public class Numbers {
    public static void test(Collection<?> c) { System.out.println(c.containsAll(List.of(1))); }
}
```

```java
// file: p/Raw.java
package p;

import java.util.List;
import java.util.Map;

public class Raw {
    @SuppressWarnings("unchecked")
    public static void list(List xs, Object o) {
        System.out.println(xs.contains(o));
        System.out.println(xs.indexOf(o));
        System.out.println(xs.remove(0));
    }
    @SuppressWarnings("unchecked")
    public static void map(Map m, Object o) {
        System.out.println(m.get(o));
        System.out.println(m.getOrDefault(o, "default"));
        System.out.println(m.containsKey(o));
    }
}
```

```kotlin
import p.Numbers
import p.Raw

class L<E>(val x: E) : java.util.AbstractList<E>() {
    override fun size(): Int32 = 1
    override fun get(index: Int32): E = x
    override fun contains(o: E): Boolean = true
    override fun indexOf(o: E): Int32 = 5
    override fun removeAt(index: Int32): E = x
}

class All : java.util.ArrayList<String>() {
    override fun containsAll(c: java.util.Collection<out String>): Boolean = true
}

fun main() {
    Raw.list(L<String>("x"), 1)        // prints: true | 5 | x
    Numbers.test(All())                // prints: true
}
```

### wrong-overrides-of-java-collections

Section: [8.3.3](../08-java-interop.md#833-overriding-members-of-the-java-collections), first paragraph, and [8.3.4](../08-java-interop.md#834-methods-with-the-same-signature), rule 1.

```kotlin
class L : java.util.ArrayList<String>() {
    override fun contains(o: Any?): Boolean = true     // error: the parameter is a String
    override fun remove(index: Int32): String = ""     // error: the name is removeAt
}
```

### functions-that-clash-with-java-methods

Section: [8.3.4](../08-java-interop.md#834-methods-with-the-same-signature), rule 1.

```java
// file: p/Base.java
package p;

public class Base {
    public static void stat() { }
}
```

```kotlin
import p.Base

class A {
    fun wait() { }                     // error: Object.wait() is final
    fun wait(n: Int) { }               // error: wait(long)
    fun wait(n: Int32) { }             // OK: Object has no wait(int)
    fun notify() { }                   // error: Object.notify() is final
}

class B : Base() {
    fun stat() { }                     // error: the signature of the static method
}

class C : java.util.ArrayList<String>() {
    fun remove(index: Int32): String = ""      // error: the signature of List.remove(int)
}
```

### clone-and-finalize

Section: [8.3.4](../08-java-interop.md#834-methods-with-the-same-signature), rules 2 and 3.

```kotlin
class Buffer(var size: Int) : Cloneable {
    public override fun clone(): Buffer = super.clone() as Buffer
}

class Handle {
    protected fun finalize() { }
}

fun main() {
    val a = Buffer(1)
    val b = a.clone()
    b.size = 2
    println(a.size)                    // prints: 1
    println(b.size)                    // prints: 2
}
```

### clone-without-cloneable

Section: [8.3.4](../08-java-interop.md#834-methods-with-the-same-signature), rules 2 and 3.

```kotlin
class A {
    override fun clone(): Any = A()    // error: A is not Cloneable
}

class B {
    fun clone(): B = B()               // OK: a new function
}

class C {
    override fun finalize() { }        // error: finalize is declared without override
}
```

### property-that-hides-a-java-field

Section: [8.3.4](../08-java-interop.md#834-methods-with-the-same-signature), rule 4.

```java
// file: p/Fields.java
package p;

public class Fields {
    public String title = "Java";
}
```

```kotlin
import p.Fields

class A : Fields() {
    val title: Int = 3
}

fun main() {
    println(A().title)                 // prints: 3
    val f: Fields = A()
    println(f.title)                   // prints: Java
}
```

### field-does-not-implement-a-property

Section: [8.3.4](../08-java-interop.md#834-methods-with-the-same-signature), rule 4.

```java
// file: p/Fields.java
package p;

public class Fields {
    public String title = "Java";
}
```

```kotlin
import p.Fields

interface Titled { val title: String? }

class A : Fields(), Titled             // error: title is not implemented
```

## 8.4 Garlic declarations in Java

### file-class

Section: [8.4.1](../08-java-interop.md#841-file-classes), rule 1, and [8.4.3](../08-java-interop.md#843-functions-and-constructors), rules 1 and 2.

```kotlin
fun twice(n: Int): Int = n * 2
fun half(n: Int32): Int32 = n / 2
fun nothing() { }
fun String.shout(n: Int32): String = this + "!".repeat(n)
val String.first: Char get() = this[0]
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        long a = CaseGarlic.twice(4_000_000_000L);
        int b = CaseGarlic.half(8);
        CaseGarlic.nothing();
        System.out.println(a);                         // prints: 8000000000
        System.out.println(b);                         // prints: 4
        System.out.println(CaseGarlic.shout("a", 2));  // prints: a!!
        System.out.println(CaseGarlic.getFirst("xy")); // prints: x
    }
}
```

### file-class-with-another-name

Section: [8.4.1](../08-java-interop.md#841-file-classes), rule 2.

```kotlin
@file:JvmName("Util")

package app

fun one(): Int = 1
```

```java
// file: Test.java
import app.Util;

public class Test {
    public static void main(String[] args) {
        System.out.println(Util.one());                // prints: 1
    }
}
```

### file-class-that-clashes-with-a-class

Section: [8.4.1](../08-java-interop.md#841-file-classes), rule 4.

```kotlin
fun f() { }
class CaseGarlic                       // error: the file class has the same name
```

### file-without-a-file-class

Section: [8.4.1](../08-java-interop.md#841-file-classes), rule 3. A file with only classes has no file class, so the name is free.

```kotlin
class CaseGarlic(val n: Int)
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(new CaseGarlic(3).getN());  // prints: 3
    }
}
```

### classes-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rules 1 and 2.

```kotlin
open class Animal(val name: String) {
    open fun sound(): String = "..."
    fun describe(): String = name + ": " + sound()
    class Tag(val id: Int)
}

abstract class Shape {
    abstract fun area(): Double
}
```

```java
// file: Dog.java
public class Dog extends Animal {
    public Dog() { super("Dog"); }
    @Override public String sound() { return "woof"; }
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(new Dog().describe());      // prints: Dog: woof
        System.out.println(new Animal.Tag(7).getId()); // prints: 7
        Shape s = new Shape() {
            @Override public double area() { return 1.5; }
        };
        System.out.println(s.area());                  // prints: 1.5
    }
}
```

### final-declarations-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rule 2, and [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 1.

```kotlin
class Closed
open class Base {
    fun f() { }
}
```

```java
// file: Sub.java
public class Sub {
    static class A extends Closed { }                  // error: final
    static class B extends Base {
        @Override public void f() { }                  // error: f is final
    }
}
```

### sealed-types-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rule 3.

```kotlin
sealed interface Shape {
    class Circle(val r: Int) : Shape
    class Square(val a: Int) : Shape
}
```

```java
// file: Test.java
public class Test {
    static long size(Shape s) {
        return switch (s) {
            case Shape.Circle c -> c.getR();
            case Shape.Square q -> q.getA();
        };
    }
    public static void main(String[] args) {
        System.out.println(size(new Shape.Circle(5))); // prints: 5
        System.out.println(size(new Shape.Square(6))); // prints: 6
    }
}
```

### sealed-types-cannot-be-extended-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rule 3.

```kotlin
sealed interface Shape
class Circle : Shape
```

```java
// file: Mine.java
public final class Mine implements Shape { }           // error: not a permitted subclass
```

### interfaces-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rule 4.

```kotlin
interface Greeter {
    val name: String
    val mark: String get() = "!"
    fun greet(): String = "Hi, " + name + end()
    private fun end(): String = mark
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        Greeter g = new Greeter() {
            @Override public String getName() { return "Ann"; }
        };
        System.out.println(g.greet());                 // prints: Hi, Ann!
    }
}
```

### enum-classes-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rule 5.

```kotlin
enum class Color(val code: Int) { RED(10), BLUE(20) }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        Color c = Color.BLUE;
        int i = c.ordinal();
        System.out.println(c.name());                  // prints: BLUE
        System.out.println(i);                         // prints: 1
        System.out.println(c.getCode());               // prints: 20
        System.out.println(Color.values().length);     // prints: 2
        System.out.println(Color.valueOf("RED"));      // prints: RED
        System.out.println(Color.getEntries() != null);        // prints: true
        switch (c) {
            case RED -> System.out.println("red");
            case BLUE -> System.out.println("blue");   // prints: blue
        }
    }
}
```

### enum-classes-with-class-bodies-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rule 2. The class is neither `final` nor, for `Op`, instantiable.

```kotlin
enum class Op {
    ADD { override fun apply(a: Int, b: Int): Int = a + b },
    MUL { override fun apply(a: Int, b: Int): Int = a * b };
    abstract fun apply(a: Int, b: Int): Int
}

enum class Level {
    LOW, HIGH { override fun mark(): String = "!" };
    open fun mark(): String = "."
}

enum class Plain { A }
```

```java
// file: Test.java
import java.lang.reflect.Modifier;

public class Test {
    public static void main(String[] args) {
        System.out.println(Op.MUL.apply(3, 4));        // prints: 12
        System.out.println(Level.LOW.mark() + Level.HIGH.mark());      // prints: .!
        System.out.println(Modifier.isAbstract(Op.class.getModifiers()));      // prints: true
        System.out.println(Modifier.isFinal(Level.class.getModifiers()));      // prints: false
        System.out.println(Modifier.isFinal(Plain.class.getModifiers()));      // prints: true
    }
}
```

### data-classes-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), rule 6.

```kotlin
data class Point(val x: Int, val y: Int)
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        Point p = new Point(1, 2);
        System.out.println(p.component2());            // prints: 2
        System.out.println(p.copy(3, 4));              // prints: Point(x=3, y=4)
        System.out.println(p.equals(new Point(1, 2))); // prints: true
    }
}
```

### visibility-in-java

Section: [8.4.2](../08-java-interop.md#842-classes-and-interfaces), the table of visibilities. `protected` and `private` declarations cannot be used from another package.

```kotlin
package app

open class Base {
    protected fun prot() { }
    private fun priv() { }
}

private class Hidden
private fun secret() { }
internal class Inner
internal fun shared(): Int = 1
```

```java
// file: q/Use.java
package q;

public class Use extends app.Base {
    void f(app.Base b) {
        prot();
        new app.Inner();
        app.CaseGarlic.shared();
        b.prot();                                      // error: protected
        b.priv();                                      // error: private
        app.CaseGarlic.secret();                       // error: private
        new app.Hidden();                              // error: not visible outside the package app
    }
}
```

### internal-members-in-java

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 5. The names of `internal` members are changed.

```kotlin
class A {
    internal fun f() { }
    internal val v: Int = 1
    fun g() { }
}
```

```java
// file: Use.java
public class Use {
    void use(A a) {
        a.g();
        a.f();                                         // error: the name is not f
        a.getV();                                      // error: the name is not getV
    }
}
```

### overrides-of-internal-members

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 6. The override has a method for each JVM name.

```kotlin
open class Base {
    internal open fun f(): String = "base"
    internal open val v: Int get() = 1
}

interface HasF {
    fun f(): String
}

class Both : Base(), HasF {
    override fun f(): String = "both"
}

class Wider : Base() {
    public override fun f(): String = "wider"
    public override val v: Int get() = 2
}

fun callBase(b: Base): String = b.f() + b.v
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        HasF h = new Both();
        System.out.println(h.f());                     // prints: both
        System.out.println(new Both().f());            // prints: both
        System.out.println(new Wider().f());           // prints: wider
        System.out.println(new Wider().getV());        // prints: 2
        System.out.println(CaseGarlic.callBase(new Both()));   // prints: both1
        System.out.println(CaseGarlic.callBase(new Wider()));  // prints: wider2
    }
}
```

### jvm-names-of-internal-members

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 5. The names are determined separately for each accessor, and `@JvmName` is not changed.

```kotlin
class A {
    internal var name: String = ""
    var size: Int = 1
        internal set
    @JvmName("execute")
    internal fun run() { }
}

internal fun top() { }
```

```java
// file: Test.java
import java.lang.reflect.Method;

public class Test {
    public static void main(String[] args) {
        for (String p : new String[] { "getName$", "setName$", "getSize", "setSize$", "execute" }) {
            boolean found = false;
            for (Method m : A.class.getDeclaredMethods()) {
                found |= p.endsWith("$") ? m.getName().startsWith(p) : m.getName().equals(p);
            }
            System.out.println(p + " " + found);       // prints: getName$ true | setName$ true | getSize true | setSize$ true | execute true
        }
        new A().execute();
        CaseGarlic.top();
    }
}
```

### varargs-and-default-values-in-java

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rules 3 and 4.

```kotlin
fun count(name: String, vararg xs: Int32): Int32 = xs.size.toInt32()
fun first(vararg xs: Int32, sep: String): Int32 = xs[0]
class Config(val port: Int = 80, val host: String = "local")
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(CaseGarlic.count("a", 1, 2, 3));            // prints: 3
        System.out.println(CaseGarlic.first(new int[] { 4 }, ","));    // prints: 4
        System.out.println(new Config().getPort());                    // prints: 80
        System.out.println(new Config(1, "h").getHost());              // prints: h
    }
}
```

### constructors-without-parameters-in-java

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 4, and [8.4.5](../08-java-interop.md#845-jvmname-and-jvmoverloads), rule 4. `Both` has one such constructor, and not two.

```kotlin
class Both @JvmOverloads constructor(val a: Int = 1, val b: Int = 2)

class Own(val a: Int = 1) {
    constructor() : this(7)
}

class None()
```

```java
// file: Test.java
import java.lang.reflect.Constructor;

public class Test {
    public static void main(String[] args) {
        System.out.println(new Both().getB());         // prints: 2
        System.out.println(new Both(5).getA());        // prints: 5
        System.out.println(new Own().getA());          // prints: 7
        System.out.println(count(Both.class));         // prints: 3
        System.out.println(count(None.class));         // prints: 1
    }
    static int count(Class<?> c) {
        int n = 0;
        for (Constructor<?> k : c.getConstructors()) {
            if (!k.isSynthetic()) { n++; }
        }
        return n;
    }
}
```

### private-constructor-with-default-values

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 4.

```kotlin
class Hidden private constructor(val a: Int = 1)
```

```java
// file: Use.java
public class Use {
    Object use() {
        return new Hidden();                           // error: there is no visible constructor
    }
}
```

### default-values-are-not-used-in-java

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rules 3 and 4.

```kotlin
fun f(a: Int, b: Int = 1) { }
fun g(vararg xs: Int32, sep: String) { }
class C(val a: Int, val b: Int = 1)
```

```java
// file: Use.java
public class Use {
    void use() {
        CaseGarlic.f(1, 2);
        CaseGarlic.f(1);                               // error: b must be passed
        CaseGarlic.g(1, 2, ",");                       // error: xs is an array
        new C(1);                                      // error: b must be passed
    }
}
```

### internal-overrides-keep-the-java-name

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 6.

```java
// file: p/Task.java
package p;

public abstract class Task {
    abstract void run();
}
```

```kotlin
package p

class A : Task() {
    internal override fun run() { println("A") }
}
```

```java
// file: p/Test.java
package p;

public class Test {
    public static void main(String[] args) {
        Task t = new A();
        t.run();                                       // prints: A
    }
}
```

### inline-functions-in-java

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 7.

```kotlin
inline fun <T> same(x: T, y: T): Boolean = x == y
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(CaseGarlic.same("a", "a")); // prints: true
    }
}
```

### reified-functions-are-not-available-in-java

Section: [8.4.3](../08-java-interop.md#843-functions-and-constructors), rule 7.

```kotlin
inline fun <reified T> isA(x: Any): Boolean = x is T
```

```java
// file: Use.java
public class Use {
    boolean use() {
        return CaseGarlic.isA("a");                    // error: isA has a reified type parameter
    }
}
```

### names-of-accessors

Section: [8.4.4](../08-java-interop.md#844-properties), rules 1 and 2.

```kotlin
class A {
    var name: String = "n"
    var isOpen: Boolean = false
    var `is`: Int = 3
    var island: Int = 1
    val URL: String = "u"
    val x1: Int = 5
}

var total: Int = 0
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        A a = new A();
        a.setName("m");
        a.setOpen(true);
        a.setIsland(2);
        CaseGarlic.setTotal(9);
        System.out.println(a.getName());               // prints: m
        System.out.println(a.isOpen());                // prints: true
        a.setIs(4);
        System.out.println(a.getIs());                 // prints: 4
        System.out.println(a.getIsland());             // prints: 2
        System.out.println(a.getURL());                // prints: u
        System.out.println(a.getX1());                 // prints: 5
        System.out.println(CaseGarlic.getTotal());     // prints: 9
    }
}
```

### accessors-that-do-not-exist-in-java

Section: [8.4.4](../08-java-interop.md#844-properties), rules 1 and 3.

```kotlin
class A {
    val fixed: Int = 1
    var visits: Int = 0
        private set
    private var hidden: Int = 2
}
```

```java
// file: Use.java
public class Use {
    void use(A a) {
        a.getFixed();
        a.getVisits();
        a.setFixed(1);                                 // error: a val has no setter
        a.setVisits(1);                                // error: the setter is private
        a.getHidden();                                 // error: the property is private
        a.visits = 1;                                  // error: the field is private
    }
}
```

### private-accessors-have-no-methods

Section: [8.4.4](../08-java-interop.md#844-properties), rule 3. Reflection shows the difference from a `private` method.

```kotlin
class A {
    var visits: Int = 0
        private set
    private var hidden: Int = 2
    fun next(): Int {
        visits += 1
        hidden += 1
        return hidden
    }
}
```

```java
// file: Test.java
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public class Test {
    public static void main(String[] args) {
        int accessors = 0;
        for (Method m : A.class.getDeclaredMethods()) {
            if (!m.isSynthetic() && !m.getName().equals("next")) {
                accessors++;
                System.out.println(m.getName());       // prints: getVisits
            }
        }
        System.out.println(accessors);                 // prints: 1
        boolean allPrivate = true;
        for (Field f : A.class.getDeclaredFields()) {
            allPrivate &= f.isSynthetic() || Modifier.isPrivate(f.getModifiers());
        }
        System.out.println(allPrivate);                // prints: true
    }
}
```

### accessors-that-java-can-override

Section: [8.4.4](../08-java-interop.md#844-properties), rule 1.

```kotlin
open class Account {
    val balance: Int = 100
    open val limit: Int = 10
    fun show(): String = "$balance $limit"
}

interface Counter {
    var count: Int
        get() = 5
        set(v) { }
}
```

```java
// file: Mine.java
public class Mine extends Account implements Counter {
    @Override public long getLimit() { return 20; }
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        Mine m = new Mine();
        m.setCount(3);
        System.out.println(m.show());                  // prints: 100 20
        System.out.println(m.getCount());              // prints: 5
    }
}
```

### final-accessors-in-java

Section: [8.4.4](../08-java-interop.md#844-properties), rule 1.

```kotlin
open class Account {
    val balance: Int = 100
}
```

```java
// file: Fake.java
public class Fake extends Account {
    @Override public long getBalance() { return 999; } // error: getBalance is final
}
```

### constants-in-java

Section: [8.4.4](../08-java-interop.md#844-properties), rule 4. A `case` label needs a constant.

```kotlin
const val LIMIT: Int32 = 3
const val NAME = "garlic"
```

```java
// file: Test.java
public class Test {
    static String kind(int n) {
        switch (n) {
            case CaseGarlic.LIMIT: return "limit";
            default: return "other";
        }
    }
    public static void main(String[] args) {
        System.out.println(kind(3));                   // prints: limit
        System.out.println(CaseGarlic.NAME);           // prints: garlic
    }
}
```

### jvm-name

Section: [8.4.5](../08-java-interop.md#845-jvmname-and-jvmoverloads), rules 1 and 3.

```kotlin
fun total(xs: java.util.List<Int>): String = "ints"
@JvmName("totalOfStrings")
fun total(xs: java.util.List<String>): String = "strings"

@JvmName("create")
fun `new`(): String = "new"

class A {
    val size: Int
        @JvmName("count") get() = 3
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(CaseGarlic.total(java.util.List.of(1L)));            // prints: ints
        System.out.println(CaseGarlic.totalOfStrings(java.util.List.of("a")));  // prints: strings
        System.out.println(CaseGarlic.create());       // prints: new
        System.out.println(new A().count());           // prints: 3
    }
}
```

### jvm-name-has-no-effect-in-garlic

Section: [8.4.5](../08-java-interop.md#845-jvmname-and-jvmoverloads), first paragraph.

```kotlin
@JvmName("other")
fun f(): Int = 1

fun g() {
    println(f())
    println(other())                   // error: there is no function other in Garlic
}
```

### wrong-uses-of-jvm-name

Section: [8.4.5](../08-java-interop.md#845-jvmname-and-jvmoverloads), rules 1 and 2.

```kotlin
@JvmName("B")                          // error: a class
class A

open class C {
    @JvmName("x")                      // error: f is open
    open fun f() { }
    @JvmName("y")
    fun g() { }
}

interface I {
    @JvmName("z")                      // error: a member of an interface
    fun h()
}

@JvmName("a.b")                        // error: the name contains a dot
fun k() { }

@JvmName("p")                          // error: a property as a whole
val prop: Int = 1

class D {
    @JvmName("q")                      // error: a constructor
    constructor(n: Int)
}

fun outer() {
    @JvmName("r")                      // error: a local function
    fun local() { }
}
```

### jvm-overloads

Section: [8.4.5](../08-java-interop.md#845-jvmname-and-jvmoverloads), rule 4.

```kotlin
@JvmOverloads
fun f(a: Int, b: Int = 2, c: String = "c", d: Boolean): String = "$a $b $c $d"

class Two @JvmOverloads constructor(val a: Int, val b: Int = 5)
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(CaseGarlic.f(1, 3, "x", true));     // prints: 1 3 x true
        System.out.println(CaseGarlic.f(1, 3, true));          // prints: 1 3 c true
        System.out.println(CaseGarlic.f(1, true));             // prints: 1 2 c true
        System.out.println(new Two(4).getB());                 // prints: 5
    }
}
```

### wrong-uses-of-jvm-overloads

Section: [8.4.5](../08-java-interop.md#845-jvmname-and-jvmoverloads), rule 5.

```kotlin
abstract class A {
    @JvmOverloads                      // error: abstract
    abstract fun f(n: Int = 1)
}

interface I {
    @JvmOverloads                      // error: a member of an interface
    fun g(n: Int = 1) { }
}

fun outer() {
    @JvmOverloads                      // error: a local function
    fun local(n: Int = 1) { }
}
```

### conflicts-between-jvm-methods

Section: [8.4.6](../08-java-interop.md#846-conflicts-between-jvm-methods), rule 1.

```kotlin
class A {
    val name: String = ""
    fun getName(): String = ""         // error: the getter of name has the same signature
    fun getSize(): Int = 1             // OK
}

class B {
    val name: String = ""
    fun getName(): Int = 1             // OK: another return type, though Java code cannot choose
}

@JvmOverloads
fun k(n: Int = 1) { }
fun k() { }                            // error: k(n) also generates k()

@JvmName("m")
fun m1() { }
fun m() { }                            // error: m1 has the same JVM signature
```

### conflicts-with-inherited-jvm-methods

Section: [8.4.6](../08-java-interop.md#846-conflicts-between-jvm-methods), rule 2.

```kotlin
open class Base {
    fun getSize(): Int = 1
    open fun getLength(): Int = 1
    open fun getKind(): Int = 1
    fun reset() { }
    fun stop() { }
    val total: Int = 1
    private fun getSecret(): Int = 1
}

class Child : Base() {
    val size: Int = 2                  // error: Base.getSize is final
    val length: Int = 2                // error: the getter does not override Base.getLength
    val kind: String = ""              // error: the return type does not matter
    @JvmOverloads
    fun reset(n: Int = 1) { }          // error: also generates reset()
    @JvmName("stop")
    fun halt() { }                     // error: Base.stop has the name
    fun getTotal(): Int = 3            // error: the getter of Base.total has the name
    val secret: Int = 1                // OK: Base.getSecret is private
}

class C {
    val `class`: Int = 1               // error: getClass() is a method of Object
}

interface Sink<T> { fun accept(x: T) }
class Ints : Sink<Int> {
    override fun accept(x: Int) { }
    fun accept(x: Any) { }             // error: Sink.accept has a parameter of the erased type Any
}
```

### conflicts-between-supertypes

Section: [8.4.6](../08-java-interop.md#846-conflicts-between-jvm-methods), rule 3.

```kotlin
interface HasFunction { fun getSize(): Int }
interface AlsoFunction { fun getSize(): Int }
interface HasProperty { val size: Int }
open class Base { open fun getSize(): Int = 1 }
interface HasDefault { val size: Int get() = 5 }

class Fine : HasFunction, AlsoFunction { override fun getSize(): Int = 1 }
open class Closed { fun getSize(): Int = 1 }
class AlsoFine : Closed(), HasFunction         // OK: Closed.getSize implements the function
interface A : HasFunction, HasProperty         // error: getSize() is a function and a getter
class B : Base(), HasDefault                   // error: getSize() is a function and a getter
```

### types-in-java

Section: [8.4.7](../08-java-interop.md#847-types-in-java), the table.

```kotlin
fun boxed(n: Int?): Int32? = null
fun arrays(a: Array<Int>, b: Array<Int?>, c: Array<String>): Array<Array<Int32>> = Array<Array<Int32>>(2) { Array<Int32>(1) }
fun any(x: Any): String = x.toString()
fun ids(m: java.util.Map<String, Int>): Int32 = m.size()
fun <T : Comparable<T>> larger(a: T, b: T): T = if a.compareTo(b) < 0 { b } else { a }
fun done(): Unit { }
val unit: Unit = Unit
fun never(): Nothing = panic("never")
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) throws Exception {
        Integer a = CaseGarlic.boxed(5L);
        int[][] b = CaseGarlic.arrays(new long[] { 1 }, new Long[] { 2L }, new String[] { "s" });
        java.util.Map<String, Long> m = new java.util.HashMap<>();
        m.put("k", 7L);
        System.out.println(CaseGarlic.class.getMethod("done").getReturnType() == void.class);  // prints: true
        System.out.println(CaseGarlic.getUnit() != null);      // prints: true
        System.out.println(CaseGarlic.class.getMethod("never").getReturnType() == Void.class); // prints: true
        System.out.println(a);                         // prints: null
        System.out.println(b.length);                  // prints: 2
        System.out.println(CaseGarlic.any(3L));        // prints: 3
        System.out.println(CaseGarlic.ids(m));         // prints: 1
        System.out.println(CaseGarlic.larger("a", "b"));       // prints: b
    }
}
```

### function-types-in-java

Section: [8.4.7](../08-java-interop.md#847-types-in-java), rules 1 and 2. The result of a function that returns `Unit` can be `null`.

```kotlin
fun apply(f: (Int, String) -> String): String = f(3, "a")
fun build(f: String.(Int32) -> Boolean): Boolean = "abc".f(2)
fun each(f: (String) -> Unit) {
    val u: Any = f("x")
    println(u == Unit)
}
fun length(): (String) -> Int32 = { s -> s.length.toInt32() }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(CaseGarlic.apply((n, s) -> s + (n + 1L)));  // prints: a4
        System.out.println(CaseGarlic.build((s, n) -> s.length() > n));        // prints: true
        CaseGarlic.each(s -> { System.out.println(s); return null; });         // prints: x | true
        System.out.println(CaseGarlic.length().invoke("four"));        // prints: 4
    }
}
```

### unit-functions-need-a-result-in-java

Section: [8.4.7](../08-java-interop.md#847-types-in-java), rule 2.

```kotlin
fun each(f: (String) -> Unit) { f("x") }
```

```java
// file: Use.java
public class Use {
    void use() {
        CaseGarlic.each(s -> { return null; });
        CaseGarlic.each(s -> { });                     // error: no value is returned
    }
}
```

### wildcards-of-java-parameters

Section: [8.4.7](../08-java-interop.md#847-types-in-java), rules 3 to 5.

```kotlin
package app

interface Source<out T>
interface Sink<in T>
class Cell<T>
class Only<out T>
open class Animal
class Cat : Animal()
enum class Size { S }

fun a(x: Source<Animal>) { }
fun b(x: Source<Cat>) { }
fun c(x: Source<String>) { }
fun d(x: Source<Size>) { }
fun e(x: Sink<Cat>) { }
fun f(x: Sink<Any>) { }
fun g(x: Cell<Source<Animal>>) { }
fun h(x: Source<Cell<Animal>>) { }
fun i(x: Source<Only<Animal>>) { }
fun j(x: Source<Only<Cat>>) { }
fun k(x: Cell<out Animal>) { }
fun l(x: Cell<*>) { }
fun m(x: Cell<Sink<Source<Animal>>>) { }
fun n(x: Source<Array<out Animal>>) { }
fun o(x: Array<out Source<Animal>>) { }
fun p(x: Array<Source<Animal>>) { }
fun q(x: Source<Cell<out Cat>>) { }
fun r(vararg x: Source<Animal>) { }
fun s(x: Source<out Cat>) { }
fun t(x: Sink<Nothing>) { }
fun u(x: Source<Array<*>>) { }
fun v(x: Source<Cell<in Any>>) { }
```

```java
// file: Test.java
import app.CaseGarlic;
import java.lang.reflect.Method;

public class Test {
    public static void main(String[] args) throws Exception {
        for (String n : "a b c d e f g h i j k l m n o p q r s t u v".split(" ")) {
            for (Method m : CaseGarlic.class.getDeclaredMethods()) {
                if (m.getName().equals(n)) { System.out.println(n + " " + m.getGenericParameterTypes()[0].getTypeName().replaceAll("(app|java\\.lang)\\.", "")); }
            }
        }                                              // prints: a Source<? extends Animal> | b Source<Cat> | c Source<String> | d Source<? extends Size> | e Sink<? super Cat> | f Sink<Object> | g Cell<Source<Animal>> | h Source<Cell<Animal>> | i Source<? extends Only<? extends Animal>> | j Source<Only<Cat>> | k Cell<? extends Animal> | l Cell<?> | m Cell<Sink<Source<? extends Animal>>> | n Source<? extends Animal[]> | o Source<? extends Animal>[] | p Source<Animal>[] | q Source<Cell<? extends Cat>> | r Source<? extends Animal>[] | s Source<Cat> | t Sink<?> | u Source<? extends Object[]> | v Source<Cell<? super Object>>
    }
}
```

### wildcards-of-java-results

Section: [8.4.7](../08-java-interop.md#847-types-in-java), rules 3 to 5.

```kotlin
package app

open class Source<out T>
open class Sink<in T>
class Cell<T>
open class Animal

fun a(): Source<Animal>? = null
fun b(): Cell<out Animal>? = null
fun c(): Sink<Source<Animal>>? = null
fun d(): Cell<in Source<Animal>>? = null
fun e(): Sink<Sink<Animal>>? = null
fun f(): Array<out Source<Animal>>? = null
fun g(): Source<out Animal>? = null

class Farm : Source<Source<Animal>>()
class Pen<T : Source<Animal>>
```

```java
// file: Test.java
import app.CaseGarlic;
import java.lang.reflect.Method;

public class Test {
    public static void main(String[] args) throws Exception {
        for (String n : "a b c d e f g".split(" ")) {
            for (Method m : CaseGarlic.class.getDeclaredMethods()) {
                if (m.getName().equals(n)) { System.out.println(n + " " + m.getGenericReturnType().getTypeName().replaceAll("(app|java\\.lang)\\.", "")); }
            }
        }                                              // prints: a Source<Animal> | b Cell<? extends Animal> | c Sink<Source<? extends Animal>> | d Cell<? super Source<? extends Animal>> | e Sink<Sink<? super Animal>> | f Source<Animal>[] | g Source<Animal>
        System.out.println(app.Farm.class.getGenericSuperclass());     // prints: app.Source<app.Source<? extends app.Animal>>
        System.out.println(app.Pen.class.getTypeParameters()[0].getBounds()[0]);       // prints: app.Source<? extends app.Animal>
    }
}
```

### nullness-in-class-files

Section: [8.4.8](../08-java-interop.md#848-nullness-in-class-files), rules 1 to 3. `@Nullable` is found by reflection on the types.

```kotlin
class Box<T, S : Any>(val value: T?, val name: String) {
    var title: String? = null
    fun <U, Q : U> both(u: U, q: Q) { }
    fun find(xs: Array<String?>, ys: java.util.List<String?>?): String? = null
    class Inner
}

fun top(): String = ""
```

```java
// file: Test.java
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Method;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

public class Test {
    public static void main(String[] args) throws Exception {
        Method find = Box.class.getMethod("find", String[].class, java.util.List.class);
        System.out.println(Box.class.isAnnotationPresent(NullMarked.class));   // prints: true
        System.out.println(Box.Inner.class.isAnnotationPresent(NullMarked.class));     // prints: false
        System.out.println(CaseGarlic.class.isAnnotationPresent(NullMarked.class));    // prints: true
        System.out.println(nullable(find.getAnnotatedReturnType()));   // prints: true
        AnnotatedArrayType xs = (AnnotatedArrayType) find.getAnnotatedParameterTypes()[0];
        System.out.println(nullable(xs));              // prints: false
        System.out.println(nullable(xs.getAnnotatedGenericComponentType()));   // prints: true
        AnnotatedParameterizedType ys = (AnnotatedParameterizedType) find.getAnnotatedParameterTypes()[1];
        System.out.println(nullable(ys));              // prints: true
        System.out.println(nullable(ys.getAnnotatedActualTypeArguments()[0])); // prints: true
        System.out.println(nullable(Box.class.getMethod("getValue").getAnnotatedReturnType()));        // prints: true
        System.out.println(nullable(Box.class.getMethod("getName").getAnnotatedReturnType()));         // prints: false
        System.out.println(nullable(Box.class.getTypeParameters()[0].getAnnotatedBounds()[0]));        // prints: true
        System.out.println(nullable(Box.class.getTypeParameters()[1].getAnnotatedBounds()[0]));        // prints: false
        System.out.println(nullable(Box.class.getMethod("setTitle", String.class).getAnnotatedParameterTypes()[0]));   // prints: true
        Method both = Box.class.getMethod("both", Object.class, Object.class);
        System.out.println(nullable(both.getAnnotatedParameterTypes()[0]));    // prints: false
        System.out.println(nullable(both.getTypeParameters()[0].getAnnotatedBounds()[0]));     // prints: true
        System.out.println(nullable(both.getTypeParameters()[1].getAnnotatedBounds()[0]));     // prints: false
    }
    static boolean nullable(AnnotatedType t) { return t.isAnnotationPresent(Nullable.class); }
}
```

### null-marked-in-garlic-code

Section: [8.4.8](../08-java-interop.md#848-nullness-in-class-files), rule 5.

```java
// file: org/jetbrains/annotations/Nullable.java
package org.jetbrains.annotations;

public @interface Nullable { }
```

```kotlin
import org.jetbrains.annotations.Nullable
import org.jspecify.annotations.NullMarked
import org.jspecify.annotations.NullUnmarked

@NullMarked                            // error: not permitted in Garlic
class A

@NullUnmarked                          // error: not permitted in Garlic
fun f(s: String) { }

@Nullable                              // error: not permitted in Garlic
fun g(): String = ""
```

### null-arguments-from-java

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments), rules 1 and 4.

```kotlin
class A(val name: String) {
    constructor(first: String, last: String) : this("x")
    var title: String = ""
    fun take(s: String, t: String?) { }
    fun <T> loose(x: T) { }
    fun <T : Any> strict(x: T) { }
    fun <S, Q : S> bounded(x: Q) { }
}

private class Hidden : Task { override fun run(s: String) { } }
interface Task { fun run(s: String) }
fun hidden(): Task = Hidden()

fun String.ext() { }
fun elements(a: Array<String>, xs: java.util.List<String>) { }
internal class Inside { fun f(s: String) { } }
internal fun inside(s: String) { }
inline fun expanded(s: String) { }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        A a = new A("a");
        check("constructor", () -> new A(null));       // prints: constructor panicked
        check("secondary", () -> new A("a", null));    // prints: secondary panicked
        check("internal class", () -> new Inside().f(null));   // prints: internal class panicked
        check("Q : S", () -> a.bounded(null));         // prints: Q : S returned
        check("setter", () -> a.setTitle(null));       // prints: setter panicked
        check("non-null", () -> a.take(null, "t"));    // prints: non-null panicked
        check("nullable", () -> a.take("s", null));    // prints: nullable returned
        check("T", () -> a.loose(null));               // prints: T returned
        check("T : Any", () -> a.strict(null));        // prints: T : Any panicked
        check("private class", () -> CaseGarlic.hidden().run(null));   // prints: private class panicked
        check("receiver", () -> CaseGarlic.ext(null)); // prints: receiver panicked
        check("array", () -> CaseGarlic.elements(null, java.util.List.of()));          // prints: array panicked
        check("elements", () -> CaseGarlic.elements(new String[1], java.util.Arrays.asList((String) null)));   // prints: elements returned
        check("internal", () -> CaseGarlic.inside(null));      // prints: internal panicked
        check("inline", () -> CaseGarlic.expanded(null));      // prints: inline panicked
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

### null-is-checked-first

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments), rule 1. Nothing is printed by the superclass or by the default value.

```kotlin
open class Base(s: String) {
    init { println("base") }
}
class Derived(a: String, b: String) : Base(a)

fun side(): Int {
    println("default")
    return 1
}
@JvmOverloads
fun f(s: String, n: Int = side()) { }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        check("constructor", () -> new Derived("a", null));    // prints: constructor panicked
        check("default", () -> CaseGarlic.f(null));    // prints: default panicked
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

### null-arguments-of-function-values

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments), rules 2 and 3.

```kotlin
fun text(): (String) -> Unit = { s -> }
fun number(): (Int) -> Unit = { n -> }
private fun hidden(s: String) { }
fun reference(): (String) -> Unit = ::hidden
fun maybe(): (Int?) -> Unit = { n -> }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        check("text", () -> CaseGarlic.text().invoke(null));   // prints: text panicked
        check("number", () -> CaseGarlic.number().invoke(null));       // prints: number panicked
        check("reference", () -> CaseGarlic.reference().invoke(null)); // prints: reference panicked
        check("maybe", () -> CaseGarlic.maybe().invoke(null)); // prints: maybe returned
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

### null-results-from-java-overrides

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments), rule 5. The values are not checked, in spite of their types.

```kotlin
interface HasName {
    val tag: String
    fun name(): String
}

fun show(h: HasName, f: (Int) -> String) {
    val s: String = h.name()
    val t: String = h.tag
    val u: String = f(1)
    println("$s $t $u")
}
fun count(f: () -> Int): Int = f()
fun stop(f: () -> Nothing) {
    f()
}
```

```java
// file: Names.java
public class Names implements HasName {
    @Override public String name() { return null; }
    @Override public String getTag() { return null; }
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        CaseGarlic.show(new Names(), n -> null);       // prints: null null null
        check("primitive", () -> CaseGarlic.count(() -> null));        // prints: primitive panicked
        check("Nothing", () -> CaseGarlic.stop(() -> null));   // prints: Nothing panicked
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

### member-of-a-null-result-from-java

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments), rule 6.

```kotlin
interface HasName {
    val tag: String
    fun name(): String
}

fun size(h: HasName): Int = h.name().length
```

```java
// file: Names.java
public class Names implements HasName {
    @Override public String name() { return null; }
    @Override public String getTag() { return null; }
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(CaseGarlic.size(new Names()));      // panics
    }
}
```

### annotations-on-declarations

Section: [8.4.10](../08-java-interop.md#8410-annotations-in-class-files), the table, and the retention.

```java
// file: p/Everywhere.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
public @interface Everywhere { }
```

```java
// file: p/InSource.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.SOURCE)
public @interface InSource { }
```

```java
// file: p/OnTypeParameter.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE_PARAMETER)
public @interface OnTypeParameter { }
```

```java
// file: p/OnType.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OnType { }
```

```java
// file: p/InClassFile.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.CLASS)
public @interface InClassFile { }
```

```kotlin
@file:OnType

import p.Everywhere
import p.InClassFile
import p.InSource
import p.OnType
import p.OnTypeParameter

@Everywhere
class A<@OnTypeParameter T> @Everywhere constructor(@Everywhere n: Int) {
    @Everywhere @InClassFile @InSource
    fun f() { }
    val v: Int
        @Everywhere get() = 1
}

@Everywhere
enum class E { @Everywhere X }

@OnType
interface I

@Everywhere
const val LIMIT = 1

fun local(): Int {
    @Everywhere
    val x = 1
    return x
}
```

```java
// file: Test.java
import java.lang.reflect.AnnotatedElement;
import p.Everywhere;
import p.InClassFile;
import p.OnType;
import p.OnTypeParameter;

public class Test {
    public static void main(String[] args) throws Exception {
        System.out.println(has(A.class));              // prints: true
        System.out.println(has(A.class.getConstructor(long.class)));   // prints: true
        System.out.println(has(A.class.getConstructor(long.class).getParameters()[0]));        // prints: true
        System.out.println(has(A.class.getMethod("f")));       // prints: true
        System.out.println(A.class.getMethod("f").isAnnotationPresent(InClassFile.class));     // prints: false
        String bytes = new String(A.class.getResourceAsStream("A.class").readAllBytes(), "ISO-8859-1");
        System.out.println(bytes.contains("p/InClassFile") + " " + bytes.contains("p/InSource"));      // prints: true false
        System.out.println(A.class.getTypeParameters()[0].isAnnotationPresent(OnTypeParameter.class)); // prints: true
        System.out.println(CaseGarlic.class.isAnnotationPresent(OnType.class));        // prints: true
        System.out.println(has(CaseGarlic.class.getField("LIMIT")));   // prints: true
        System.out.println(has(A.class.getMethod("getV")));    // prints: true
        System.out.println(has(E.class.getField("X")));        // prints: true
        System.out.println(I.class.isAnnotationPresent(OnType.class));         // prints: true
    }
    static boolean has(AnnotatedElement e) { return e.isAnnotationPresent(Everywhere.class); }
}
```

### annotations-on-properties

Section: [8.4.10](../08-java-interop.md#8410-annotations-in-class-files), rules 1 and 2.

```java
// file: p/Everywhere.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
public @interface Everywhere { }
```

```java
// file: p/OnField.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface OnField { }
```

```java
// file: p/OnFieldOrMethod.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.METHOD })
public @interface OnFieldOrMethod { }
```

```java
// file: p/OnParameter.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface OnParameter { }
```

```kotlin
import p.Everywhere
import p.OnField
import p.OnFieldOrMethod
import p.OnParameter

class A(@Everywhere val a: Int, @OnField val b: Int, @OnParameter val c: Int) {
    @Everywhere
    val d: Int = 1
    @OnFieldOrMethod
    val e: Int get() = 1
    val f: Int = 1
        @Everywhere get
}
```

```java
// file: Test.java
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Parameter;
import p.*;

public class Test {
    public static void main(String[] args) throws Exception {
        Parameter[] ps = A.class.getConstructor(long.class, long.class, long.class).getParameters();
        System.out.println(ps[0].getAnnotations().length + " " + fields(Everywhere.class));    // prints: 1 2
        System.out.println(ps[1].getAnnotations().length + " " + fields(OnField.class));       // prints: 0 1
        System.out.println(ps[2].getAnnotations().length + " " + fields(OnParameter.class));   // prints: 1 0
        System.out.println(A.class.getMethod("getD").getAnnotations().length);         // prints: 0
        System.out.println(A.class.getMethod("getE").isAnnotationPresent(OnFieldOrMethod.class));      // prints: true
        System.out.println(A.class.getMethod("getF").isAnnotationPresent(Everywhere.class));   // prints: true
    }
    static int fields(Class<? extends Annotation> c) {
        int n = 0;
        for (Field f : A.class.getDeclaredFields()) {
            if (f.isAnnotationPresent(c)) { n++; }
        }
        return n;
    }
}
```

### annotations-that-are-not-applicable

Section: [8.4.10](../08-java-interop.md#8410-annotations-in-class-files), the table and rule 1.

```java
// file: p/Everywhere.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
public @interface Everywhere { }
```

```java
// file: p/OnField.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface OnField { }
```

```java
// file: p/OnMethod.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnMethod { }
```

```java
// file: p/OnParameter.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface OnParameter { }
```

```java
// file: p/OnType.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OnType { }
```

```java
// file: p/OnTypeUse.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE_USE)
public @interface OnTypeUse { }
```

```kotlin
@file:Everywhere                       // error: it does not name TYPE

import p.Everywhere
import p.OnField
import p.OnMethod
import p.OnParameter
import p.OnType
import p.OnTypeUse

@OnMethod                              // error: a class
class A(
    @OnMethod val a: Int,              // error: there is a field, and METHOD is for the getter
    @OnField n: Int                    // error: a parameter that is not a property
) {
    @OnType                            // error: a function
    fun f() { }
    @OnParameter                       // error: not declared in the primary constructor
    val b: Int = 1
    var d: Int = 1
        @OnField get                   // error: an accessor
    @OnField constructor() : this(1, 1)        // error: a constructor
    @OnField                           // error: the property has no field
    val c: Int get() = 1
}

enum class E {
    @OnMethod X                        // error: an enum entry
}

fun local() {
    @OnField                           // error: a local variable
    val x = 1
    println(x)
}

fun g(@OnTypeUse s: String) { }        // error: annotations on types are not part of Garlic
fun <@Everywhere T> h(x: T) { }        // error: it does not name TYPE_PARAMETER
```

### annotations-on-generated-methods

Section: [8.4.10](../08-java-interop.md#8410-annotations-in-class-files), rule 3, and repeated annotations.

```java
// file: p/Everywhere.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
public @interface Everywhere { }
```

```java
// file: p/Tag.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Repeatable(Tag.List.class)
public @interface Tag {
    String value();
    @Retention(RetentionPolicy.RUNTIME)
    @interface List { Tag[] value(); }
}
```

```kotlin
import p.Everywhere
import p.Tag

@Everywhere
@JvmOverloads
fun f(@Everywhere a: Int, b: Int = 1) { }

interface Taker<T> { fun take(x: T) }
class Longs : Taker<Int> {
    @Everywhere
    override fun take(@Everywhere x: Int) { }
}
class N @Everywhere constructor(val n: Int = 1)

data class D(@Everywhere val a: Int)

@Tag("x") @Tag("y")
class R
```

```java
// file: Test.java
import java.lang.reflect.AnnotatedElement;
import p.Everywhere;
import p.Tag;

public class Test {
    public static void main(String[] args) throws Exception {
        System.out.println(has(CaseGarlic.class.getMethod("f", long.class)));  // prints: true
        System.out.println(has(CaseGarlic.class.getMethod("f", long.class).getParameters()[0]));       // prints: true
        System.out.println(has(D.class.getMethod("copy", long.class).getParameters()[0]));     // prints: true
        System.out.println(has(Longs.class.getMethod("take", Object.class)));  // prints: true
        System.out.println(has(Longs.class.getMethod("take", Object.class).getParameters()[0]));       // prints: true
        System.out.println(has(N.class.getConstructor()));     // prints: true
        System.out.println(R.class.getAnnotationsByType(Tag.class).length);    // prints: 2
    }
    static boolean has(AnnotatedElement e) { return e.isAnnotationPresent(Everywhere.class); }
}
```

### primitive-results-of-overrides-in-java

Section: [8.4.7](../08-java-interop.md#847-types-in-java), rule 6. A class in Java can extend a class whose override returns an `Int`.

```kotlin
interface Source<out T> { fun next(): T }
open class Ones : Source<Int> { override fun next(): Int = 1 }
open class Base { open fun k(): Any = "b" }
open class Num : Base() { override fun k(): Int = 2 }
fun read(s: Source<Int>): Int = s.next()
```

```java
// file: Twos.java
public class Twos extends Ones {
    @Override public Long next() { return super.next() + 1; }
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) throws Exception {
        System.out.println(CaseGarlic.read(new Twos()));       // prints: 2
        System.out.println(Ones.class.getMethod("next").getReturnType() == Long.class);        // prints: true
        System.out.println(Num.class.getMethod("k").getReturnType() == Long.class);    // prints: true
    }
}
```

### unit-results-of-overrides-in-java

Section: [8.4.7](../08-java-interop.md#847-types-in-java), the table. The further method returns the `Unit` object.

```kotlin
interface Source<out T> { fun next(): T }
class Done : Source<Unit> { override fun next() { println("next") } }
open class Base { open fun k(): Any = "b" }
class Quiet : Base() { override fun k() { } }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        Source<?> s = new Done();
        System.out.println(s.next() == null);          // prints: next | false
        Base b = new Quiet();
        System.out.println(b.k() == s.next());         // prints: next | true
    }
}
```

### null-for-a-primitive-result-that-is-not-used

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments), rule 5. The type after substitution counts.

```kotlin
interface Source<out T> { fun next(): T }
fun drop(s: Source<Int>) { s.next() }
fun asAny(s: Source<Int>) {
    val a: Any = s.next()
    println(a)
}
fun maybe(s: Source<Int?>) { println(s.next()) }
fun unit(s: Source<Unit>) {
    val a: Any = s.next()
    println(a == Unit)
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        check("unused", () -> CaseGarlic.drop(() -> null));    // prints: unused panicked
        check("Any", () -> CaseGarlic.asAny(() -> null));      // prints: Any panicked
        check("Int?", () -> CaseGarlic.maybe(() -> null));     // prints: null | Int? returned
        check("Unit", () -> CaseGarlic.unit(() -> null));      // prints: true | Unit returned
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

### null-in-spite-of-a-non-null-type

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments), rules 1, 4, and 5, and 5.4.3 and 5.4.4.

```kotlin
interface HasName { fun name(): String }
class Holder<T>(val v: T)

fun side(): Int {
    println("default")
    return 1
}
fun take(s: String, n: Int = side()) { }
inline fun expanded(s: String) { }

fun held(h: Holder<String>) {
    val s: String = h.v
    println(s)
}
fun passed(h: HasName) { take(h.name()) }
fun inlined(h: HasName) { expanded(h.name()) }
fun asserted(h: HasName) {
    val s = h.name()!!
    println(s)
}
fun replaced(h: HasName) { println(h.name() ?: "right") }
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        HasName h = () -> null;
        check("type parameter", () -> CaseGarlic.held(new Holder<String>(null)));      // prints: null | type parameter returned
        check("argument", () -> CaseGarlic.passed(h)); // prints: default | argument panicked
        check("inline", () -> CaseGarlic.inlined(h));  // prints: inline returned
        check("!!", () -> CaseGarlic.asserted(h));     // prints: !! panicked
        check("?:", () -> CaseGarlic.replaced(h));     // prints: right | ?: returned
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

### null-argument-of-contains-in-a-list-of-numbers

Section: [8.4.9](../08-java-interop.md#849-null-checks-of-arguments): [8.3.3](../08-java-interop.md#833-overriding-members-of-the-java-collections) takes precedence over rule 3.

```kotlin
class Fives : java.util.AbstractList<Int32>() {
    override fun size(): Int32 = 1
    override fun get(index: Int32): Int32 = 5
    override fun contains(o: Int32): Boolean = true
}
```

```java
// file: Test.java
public class Test {
    public static void main(String[] args) {
        System.out.println(new Fives().contains(null));        // prints: false
        System.out.println(new Fives().contains(5));           // prints: true
    }
}
```

### annotation-on-an-accessor-without-a-method

Section: [8.4.10](../08-java-interop.md#8410-annotations-in-class-files), rule 2.

```java
// file: p/OnMethod.java
package p;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnMethod { }
```

```kotlin
import p.OnMethod

class A {
    var a = 1
        @OnMethod private set          // error: the setter has no method
    var b: Int
        get() = 1
        @OnMethod private set(value) { println(value) }
}
```

## Rules covered

| Rule | Cases |
| --- | --- |
| 8.1.1: classes compiled by Garlic are seen with their Garlic types | not checked: needs classes compiled from another Garlic module |
| 8.1.1: the types of fields, parameters, results, bounds, and supertypes are mapped | `primitive-types`, `bounds-of-java-type-parameters`, `wildcards-and-supertypes` |
| 8.1.1: a nested Java class is named `Outer.Nested` | `nested-java-classes` |
| 8.1.2 table: primitive types and `void` | `primitive-types`, `long-is-not-int32` |
| 8.1.2 table: boxed classes are nullable primitive types | `boxed-types`, `boxed-types-are-nullable` |
| 8.1.2 table: `Object`, `String`, `CharSequence`, `BigInteger` are the built-in types | `classes-that-are-built-in-types` |
| 8.1.2 table: other classes, with mapped type arguments | `java-collections-are-not-garlic-collections`, `java-list-is-not-a-list` |
| 8.1.2 table: wildcards | `wildcards-and-supertypes` |
| 8.1.2 table: type variables | `type-variables`, `use-of-a-type-variable-is-nullable` |
| 8.1.2 rule 1: `int` is `Int32`, `long` is `Int` | `primitive-types`, `long-is-not-int32` |
| 8.1.2 rule 2: Java collections are not Garlic collections | `java-collections-are-not-garlic-collections`, `java-list-is-not-a-list` |
| 8.1.2 rule 3: raw types are star projections | `raw-types`, `raw-type-cannot-be-added-to` |
| 8.1.2 rule 4: arrays of references in parameters are projected with `out` | `arrays`, `arrays-that-are-not-projected` |
| 8.1.2 rule 5: `? extends U` for a parameter declared `in` is `*` | `wildcard-for-a-contravariant-parameter` |
| 8.1.2 rule 6: bounds of Java type parameters | `bounds-of-java-type-parameters`, `supertypes-enums-and-class-literals` |
| 8.1.2 rule 7: `Serializable` and `Cloneable` | `built-in-types-are-serializable`, `built-in-types-have-no-other-java-supertypes` |
| 8.1.2 Open: boxed classes in Garlic code, Kotlin types without a Java counterpart, inner classes of generic classes | not checked: Open |
| 8.1.3: every position other than primitive types and `void`, including boxed classes | `primitive-types`, `boxed-types`, `boxed-types-are-nullable` |
| 8.1.3 rule 1: nullness annotations | `nullness-annotations`, `nullness-annotations-are-checked` |
| 8.1.3 rule 1: a non-null use of a type variable is `T & Any` | `non-null-use-of-a-type-variable`, `non-null-elements-in-an-array-of-a-type-variable` |
| 8.1.3 rule 1: both kinds of annotations give a nullable type, and SHOULD warn | `both-kinds-of-annotations`, `both-kinds-of-annotations-give-a-nullable-type` |
| 8.1.3 rule 2: Kotlin metadata | not checked: needs classes compiled by Kotlin |
| 8.1.3 rule 3: external nullness declarations | not checked: Open |
| 8.1.3 rule 4: null-marked code | `null-marked-class` |
| 8.1.3 rule 5: otherwise nullable, including type arguments and array elements | `unannotated-types-are-nullable`, `java-list-is-not-a-list`, `arrays`, `type-variables`, `use-of-a-type-variable-is-nullable` |
| 8.1.3: supertypes, the type arguments in them and in bounds, and the type argument of `Class` are not made nullable | `wildcards-and-supertypes`, `bounds-of-java-type-parameters`, `supertypes-enums-and-class-literals` |
| 8.1.3: a type argument is not made nullable if that would break the bound | `type-arguments-that-would-break-bounds` |
| 8.1.3: the elements of arrays of boxed classes are always nullable | `arrays-of-boxed-classes`, `arrays-of-boxed-classes-are-not-primitive-arrays` |
| 8.1.3: `?` is `*`, with the bound of the type parameter | `wildcards-and-supertypes` |
| 8.1.4: the packages and names of nullness annotations | `nullness-annotations`, `annotations-from-other-packages` |
| 8.1.4: an implementation MAY recognize other annotations | not checked: depends on the implementation |
| 8.1.4 rule 1: type-use and declaration annotations, and arrays | `annotations-on-arrays`, `wrong-positions-on-arrays`, `declaration-annotation-on-an-array`, `declaration-annotation-does-not-apply-to-the-elements` |
| 8.1.4 rule 1: CLASS retention, and the record as a declaration annotation is ignored | `nullness-annotations`, `annotation-recorded-both-ways`, `annotation-recorded-both-ways-does-not-apply-to-the-array` |
| 8.1.4 rule 2: `Nonnull` is non-null only with `when = ALWAYS` | `nonnull-with-when-maybe`, `nonnull-with-when-maybe-is-nullable` |
| 8.1.4 rule 3: default annotations have no effect | `default-annotations-have-no-effect` |
| 8.1.4 rule 4: an annotation on a primitive type has no effect, and SHOULD warn | `annotation-on-a-primitive-type` |
| 8.1.5: nullness from Kotlin metadata, type parameters keep their nullness, and unreadable metadata SHOULD warn | not checked: needs classes compiled by Kotlin |
| 8.1.6: `@NullMarked` on a class, including nested classes | `null-marked-class`, `null-marked-class-is-checked` |
| 8.1.6: `@NullMarked` on a package, which is not nested | `null-marked-package`, `packages-are-not-nested` |
| 8.1.6: `@NullMarked` on a constructor, including its signature | `null-marked-constructor`, `null-marked-constructor-is-checked` |
| 8.1.6: both annotations on one element: neither applies, and SHOULD warn | `null-marked-and-null-unmarked` |
| 8.1.6: `@NullMarked` on a module | not checked: the Java files of a case are not compiled as a module |
| 8.1.6: `@NullUnmarked`, and the innermost annotation applies | `null-unmarked-method`, `null-unmarked-method-is-nullable` |
| 8.1.6 rule 1: unannotated types are non-null | `null-marked-class`, `null-marked-class-is-checked` |
| 8.1.6 rule 2: a use of a type variable is the type parameter | `null-marked-class` |
| 8.1.6 rule 3: bounds are non-null, including the implicit bound | `null-marked-class`, `null-marked-class-is-checked` |
| 8.2.1 rule 1: static members through the class name, and inheritance of static members | `static-and-instance-members`, `static-members-need-the-class-name` |
| 8.2.1 rule 2: visibility of Java members | `visibility-in-the-same-package`, `private-java-members`, `visibility-in-another-package` |
| 8.2.1 rule 3: the members of `Any`, `javaClass`, and the methods that cannot be called | `java-class`, `members-of-object` |
| 8.2.1 rule 4: static members of classes mapped to built-in types | `static-members-of-mapped-classes` |
| 8.2.1 rule 5: Java enum classes | `java-enum-class`, `java-enum-methods-are-replaced` |
| 8.2.1 rule 6: Java sealed types | `java-sealed-interface`, `java-sealed-class-that-is-not-abstract` |
| 8.2.2: fields are properties, `val` if `final`, and never stable | `java-fields`, `final-fields-and-smart-casts` |
| 8.2.2: constants | `java-constants`, `final-field-that-is-not-a-constant` |
| 8.1.3: enum constants and constant fields are non-null | `java-enum-class`, `java-constants`, `final-field-that-is-not-a-constant` |
| 8.1.3: `toString()` is non-null | `to-string-of-java-classes` |
| 8.1.3: `iterator()` is non-null | `java-methods-as-operators` |
| 8.2.3 rule 1: overloads and constructors | `java-overloads`, `constructor-calls-are-not-nullable` |
| 8.2.3 rule 2: `vararg` parameters | `java-varargs`, `java-varargs-need-a-spread` |
| 8.2.3 rule 3: no named arguments | `java-varargs-need-a-spread` |
| 8.2.3 rule 4: operators | `java-methods-as-operators`, `java-operator-by-name`, `java-methods-that-are-not-operators` |
| 8.2.3 rule 5: no infix calls | `java-methods-that-are-not-operators` |
| 8.2.3 rule 6: type arguments of parameters accept non-null types, but not array elements | `non-null-type-arguments-for-java-parameters`, `type-arguments-that-java-parameters-do-not-accept`, `arrays-that-are-not-projected` |
| 8.2.4 rule 1: Java getters | `getters-and-setters`, `methods-that-are-not-getters` |
| 8.2.4 rule 2: the name of the property | `getters-and-setters`, `methods-that-are-not-getters` |
| 8.2.4 rule 3: the type of the property | `setter-that-accepts-more` |
| 8.2.4 rule 4: setters | `getters-and-setters`, `setter-that-accepts-more`, `setter-that-accepts-less` |
| 8.2.4 rule 5: record components | `record-components`, `java-sealed-interface` |
| 8.2.4 rule 6: no getter, or several | `methods-that-are-not-getters`, `getters-with-the-same-name` |
| 8.2.4 rule 7: a field takes precedence | `field-before-getter` |
| 8.2.4 rule 8: not stable | `synthetic-properties-are-not-stable` |
| 8.2.4 rule 9: overrides of getters in Garlic | `getter-overridden-in-garlic`, `garlic-functions-are-not-getters` |
| 8.2.5 table: parameters that are keys or elements | `keys-and-elements-of-java-collections`, `wrong-keys-and-elements` |
| 8.2.5 rule 1: methods that override them | `keys-and-elements-of-java-collections`, `wrong-keys-and-elements` |
| 8.2.5 rule 2: projected receivers | `projected-java-collections`, `default-of-a-projected-java-map` |
| 8.2.5 rule 3: `removeAt` | `keys-and-elements-of-java-collections`, `wrong-keys-and-elements` |
| 8.2.6 rule 1: results and fields are checked | `null-from-a-non-null-method`, `null-from-a-non-null-field`, `null-from-a-generic-method` |
| 8.2.6 rule 2: arguments of converted functions and of overrides are checked | `sam-parameter-that-receives-null`, `override-parameter-that-receives-null` |
| 8.2.6 rule 3: elements are checked when they are read | `null-from-a-generic-method` |
| 8.2.6 rule 4: the elements of arrays are not checked | `elements-of-an-array-are-not-checked` |
| 8.2.6: the message SHOULD name the declaration | not checked: the message is not part of the output of a case |
| 8.2.7: which interfaces permit SAM conversion | `sam-with-declared-parameter-types`, `interfaces-without-sam-conversion` |
| 8.2.7 rule 1: the function type | `sam-with-declared-parameter-types`, `sam-parameters-without-types-are-nullable` |
| 8.2.7 rule 2: projections | `sam-with-declared-parameter-types` |
| 8.2.7 rule 3: declared non-null parameter types | `sam-with-declared-parameter-types`, `sam-parameters-without-types-are-nullable` |
| 8.2.7 rule 4: annotated parameters and function values | `sam-parameter-that-is-annotated-nullable`, `sam-with-function-values` |
| 8.3.1 rule 1: Java types that cannot be supertypes | `java-types-that-cannot-be-supertypes` |
| 8.3.1 rule 2: `sealed` Java types | `java-types-that-cannot-be-supertypes`, `non-sealed-java-class` |
| 8.3.1 rule 3: constructors of the superclass | `java-superclass-and-interface`, `protected-java-constructor` |
| 8.3.1 rule 4: no type parameters for subclasses of `Throwable` | `generic-throwable` |
| 8.3.2: which methods are open, and default methods | `java-methods-that-are-not-open`, `java-default-methods`, `conflicting-java-default-methods` |
| 8.3.2 rule 1: parameter types | `override-with-non-null-types`, `override-parameter-that-receives-null`, `override-with-other-parameter-types`, `override-with-type-arguments` |
| 8.3.2 rule 2: arrays | `override-with-arrays` |
| 8.3.2 rule 3: exact types take precedence | `override-of-primitive-and-boxed-parameters` |
| 8.3.2 rule 4: return types | `override-with-non-null-types`, `override-with-a-wrong-return-type`, `override-of-a-java-operator` |
| 8.3.2 rule 5: bounds of type parameters | `override-of-a-generic-java-method`, `override-with-other-bounds` |
| 8.3.2 rule 6: overrides of overrides | `override-of-a-garlic-override` |
| 8.3.2 rule 7: several supertypes | `override-of-several-java-methods` |
| 8.3.2 rule 8: inherited implementations | `inherited-java-implementation`, `inherited-java-implementation-with-a-nullable-result` |
| 8.3.2 rule 9: visibility, and abstract methods that are not visible | `override-of-java-members-with-restricted-access`, `abstract-java-method-that-is-not-visible` |
| 8.3.2 rule 10: getters and operators | `java-methods-that-are-not-open`, `getter-overridden-in-garlic`, `override-of-a-java-operator` |
| 8.3.3: parameter types and names, and arguments of a wrong type | `java-collections-implemented-in-garlic`, `wrong-overrides-of-java-collections` |
| 8.3.3 rule 1: `null` for a non-null parameter | `java-collections-implemented-in-garlic` |
| 8.3.3 rule 2: parameters whose type is a type parameter | `generic-java-collection-implemented-in-garlic` |
| 8.3.3 rule 3: `containsAll`, `removeAll`, and `retainAll` | `generic-java-collection-implemented-in-garlic` |
| 8.3.4 rule 1: the signature of an inherited Java method | `functions-that-clash-with-java-methods`, `wrong-overrides-of-java-collections` |
| 8.3.4 rule 2: `finalize` and `clone` are declared without `override`, and `finalize` SHOULD warn | `clone-and-finalize`, `clone-without-cloneable` |
| 8.3.4 rule 3: `clone` of a `Cloneable` | `clone-and-finalize`, `clone-without-cloneable` |
| 8.3.4 rule 4: properties and Java fields, and SHOULD warn | `property-that-hides-a-java-field`, `field-does-not-implement-a-property` |
| 8.4: other generated classes and methods are inaccessible | not checked: their names are unspecified |
| 8.4.1 rule 1: the name of the file class: uppercase, and `Garlic` | `file-class` |
| 8.4.1 rule 1: characters that cannot occur in a Java identifier | not checked: the Garlic file of every case has the same name |
| 8.4.1 rule 2: `@file:JvmName` | `file-class-with-another-name` |
| 8.4.1 rule 3: files without a file class | `file-without-a-file-class` |
| 8.4.1 rule 4: conflicts between file classes and classes | `file-class-that-clashes-with-a-class` |
| 8.4.2 rule 1: classes and nested classes | `classes-in-java` |
| 8.4.2 rule 2: `final` and `abstract` classes | `classes-in-java`, `final-declarations-in-java`, `enum-classes-with-class-bodies-in-java` |
| 8.4.2 rule 3: sealed types | `sealed-types-in-java`, `sealed-types-cannot-be-extended-in-java` |
| 8.4.2 rule 4: interface members with bodies | `interfaces-in-java`, `accessors-that-java-can-override` |
| 8.4.2 rule 5: enum classes | `enum-classes-in-java` |
| 8.4.2 rule 6: data classes | `data-classes-in-java` |
| 8.4.2 table: visibility | `visibility-in-java`, `internal-members-in-java` |
| 8.4.3 rule 1: functions, and `final` methods | `file-class`, `final-declarations-in-java` |
| 8.4.3 rule 2: extension functions | `file-class` |
| 8.4.3 rule 3: `vararg` parameters | `varargs-and-default-values-in-java`, `default-values-are-not-used-in-java` |
| 8.4.3 rule 4: default values, and the constructor without parameters | `varargs-and-default-values-in-java`, `default-values-are-not-used-in-java`, `constructors-without-parameters-in-java`, `private-constructor-with-default-values` |
| 8.4.3 rule 5: JVM names, `@JvmName`, and `internal` members | `jvm-names-of-internal-members`, `internal-members-in-java`, `visibility-in-java` |
| 8.4.3 rule 6: the JVM methods of overrides | `overrides-of-internal-members`, `internal-overrides-keep-the-java-name` |
| 8.4.3 rule 7: `inline` functions | `inline-functions-in-java`, `reified-functions-are-not-available-in-java` |
| 8.4.3 rule 8: names that are not Java identifiers | `jvm-name` |
| 8.4.4 rule 1: accessors, which are `final` unless they are open | `accessors-that-java-can-override`, `final-accessors-in-java`, `names-of-accessors`, `file-class`, `accessors-that-do-not-exist-in-java` |
| 8.4.4 rule 2: the names of accessors | `names-of-accessors` |
| 8.4.4 rule 3: private accessors and backing fields | `private-accessors-have-no-methods`, `accessors-that-do-not-exist-in-java` |
| 8.4.4 rule 4: constants | `constants-in-java` |
| 8.4.4 rule 4: code that uses a constant MUST be compiled again if its value changes | not checked: needs two compilations |
| 8.4.4 rule 5: accessors can conflict with functions | `conflicts-between-jvm-methods`, `conflicts-with-inherited-jvm-methods` |
| 8.4.5: the annotations have no effect in Garlic | `jvm-name-has-no-effect-in-garlic` |
| 8.4.5 rule 1: `@JvmName` on functions and accessors | `jvm-name`, `wrong-uses-of-jvm-name` |
| 8.4.5 rule 2: where `@JvmName` is not permitted | `wrong-uses-of-jvm-name` |
| 8.4.5 rule 3: functions with the same signature | `jvm-name` |
| 8.4.5 rule 4: `@JvmOverloads`, and SHOULD warn | `jvm-overloads`, `constructors-without-parameters-in-java` |
| 8.4.5 rule 5: where `@JvmOverloads` is not permitted | `wrong-uses-of-jvm-overloads` |
| 8.4.6 rule 1: two methods of one class with the same signature | `conflicts-between-jvm-methods` |
| 8.4.6 rule 2: inherited methods | `conflicts-with-inherited-jvm-methods` |
| 8.4.6 rule 3: two inherited methods | `conflicts-between-supertypes` |
| 8.4.7 table: built-in types, arrays, boxed types, and type parameters | `types-in-java`, `file-class` |
| 8.4.7 table: `Unit` | `types-in-java`, `function-types-in-java`, `unit-results-of-overrides-in-java` |
| 8.4.7 table: `Result` and the collections | not checked: their packages are not decided |
| 8.4.7 rule 1: function types | `function-types-in-java` |
| 8.4.7 rule 2: functions that return `Unit` | `function-types-in-java`, `unit-functions-need-a-result-in-java` |
| 8.4.7 rules 3 to 5: wildcards | `wildcards-of-java-parameters`, `wildcards-of-java-results` |
| 8.4.7 rule 6: primitive results of overrides | `primitive-results-of-overrides-in-java` |
| 8.4.8 rules 1 to 3: `@NullMarked` and `@Nullable` | `nullness-in-class-files` |
| 8.4.8 rule 4: the annotations are not needed, and are not read from Garlic classes | not checked: needs another class path, or two modules |
| 8.4.8 rule 5: not permitted in Garlic | `null-marked-in-garlic-code` |
| 8.4.9 rule 1: arguments are checked, before anything else | `null-arguments-from-java`, `null-is-checked-first`, `null-in-spite-of-a-non-null-type` |
| 8.4.9 rule 2: function values | `null-arguments-of-function-values` |
| 8.4.9 rule 3: `null` for a primitive type | `null-arguments-of-function-values` |
| 8.4.9 rule 4: elements and type parameters are not checked | `null-arguments-from-java`, `null-in-spite-of-a-non-null-type` |
| 8.4.9 rule 5: results are not checked | `null-results-from-java-overrides`, `null-for-a-primitive-result-that-is-not-used` |
| 8.4.9 rule 6: access to a member of such a value | `member-of-a-null-result-from-java` |
| 8.4.9: 8.3.3 takes precedence | `null-argument-of-contains-in-a-list-of-numbers` |
| 8.4.9: calls that are expanded have no checks | `null-in-spite-of-a-non-null-type` |
| 8.4.9: the message SHOULD name the function and the parameter | not checked: the message is not part of the output of a case |
| 8.4.10: where annotations of local functions are stored | not checked: unspecified |
| 8.4.10: retention, and repeated annotations | `annotations-on-declarations`, `annotations-on-generated-methods` |
| 8.4.10 table: applicability | `annotations-on-declarations`, `annotations-that-are-not-applicable` |
| 8.4.10 rule 1: annotations on properties | `annotations-on-properties`, `annotations-that-are-not-applicable` |
| 8.4.10 rule 2: annotations on accessors | `annotations-on-properties`, `annotations-on-declarations`, `annotation-on-an-accessor-without-a-method` |
| 8.4.10 rule 3: generated methods | `annotations-on-generated-methods` |
| 8.4.10 rule 4: a file without a file class SHOULD warn | not checked: a warning |
