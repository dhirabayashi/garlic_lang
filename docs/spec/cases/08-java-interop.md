# Cases for chapter 8: Null safety and Java interoperability

These cases check the rules of [chapter 8](../08-java-interop.md). Each case is also checked against the other chapters, so that a case that is accepted is a valid program. See [README.md](README.md) for the format, including the Java files of a case.

The cases call methods and constructors of Java classes, which 8.2 is to specify. They use only calls whose meaning does not depend on 8.2: a call of a method or constructor that is not overloaded, or whose overloads differ in the number of parameters, with arguments that are assignable to the parameter types given by 8.1. No case depends on chapter 9.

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
| 8.1.2 Open: boxed classes in Garlic code, Kotlin types without a Java counterpart, inner classes of generic classes | not checked: Open |
| 8.1.3: every position other than primitive types and `void`, including boxed classes | `primitive-types`, `boxed-types`, `boxed-types-are-nullable` |
| 8.1.3 rule 1: nullness annotations | `nullness-annotations`, `nullness-annotations-are-checked` |
| 8.1.3 rule 1: a non-null use of a type variable is `T & Any` | `non-null-use-of-a-type-variable` |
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
