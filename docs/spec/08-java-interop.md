# 8. Null safety and Java interoperability

This chapter specifies how Garlic sees Java declarations, and how Java sees Garlic declarations. The rules about nullable types in Garlic code are specified in [3.3](03-types.md#33-nullable-types) and in chapter [5](05-expressions.md).

The following related topics are specified elsewhere: the built-in types and their JVM types (chapter [3](03-types.md)), SAM conversion ([5.14.4](05-expressions.md#5144-sam-conversion)), imports and the default import of `java.lang` ([7.2](07-declarations.md#72-scope-and-name-resolution)), and the conversion of Java exceptions (chapter 9).

This chapter is being written. Only 8.1 is written so far. The members of Java types, inheriting from Java classes, and how Java sees Garlic declarations are to be specified in 8.2 to 8.4.

## 8.1 Java types in Garlic

### 8.1.1 Java declarations

A *Java declaration* is a class, interface, field, method, or constructor that is read from a class file that was not produced by the Garlic compiler, such as the classes of the JDK and of libraries written in Java or Kotlin. Classes compiled by Garlic are seen as Garlic declarations, with the types that were written in Garlic.

Each type in the signature of a Java declaration is given a Garlic type: the type of a field, the parameter and return types of a method or constructor, the bounds of a type parameter, and the supertypes of a class. The Garlic type is determined in two steps: the Java type is mapped to a Garlic type without regard to nullness ([8.1.2](#812-mapping-of-types)), and then each position in it is made nullable or not ([8.1.3](#813-nullness)).

A Java class is named in Garlic by its qualified name, or by its simple name after an import ([7.2.3](07-declarations.md#723-imports)). A nested class is named `Outer.Nested`, not `Outer$Nested`.

### 8.1.2 Mapping of types

| Java type | Garlic type |
| --- | --- |
| `byte`, `short`, `int`, `long`, `float`, `double`, `boolean`, `char` | `Byte`, `Short`, `Int32`, `Int`, `Float`, `Double`, `Boolean`, `Char` |
| `void`, as a return type | `Unit` |
| `java.lang.Byte`, `java.lang.Short`, `java.lang.Integer`, `java.lang.Long`, `java.lang.Float`, `java.lang.Double`, `java.lang.Boolean`, `java.lang.Character` | `Byte`, `Short`, `Int32`, `Int`, `Float`, `Double`, `Boolean`, `Char`, which are nullable unless [8.1.3](#813-nullness) makes them non-null |
| `java.lang.Object`, `java.lang.String`, `java.lang.Number`, `java.lang.Comparable<T>`, `java.lang.CharSequence`, `java.math.BigInteger` | `Any`, `String`, `Number`, `Comparable<T>`, `CharSequence`, `BigInt`, which are the same types ([3.2](03-types.md#32-built-in-types)) |
| any other class or interface `C<A1, …, An>`, including `java.lang.Void` and the collection types of `java.util` | `C<B1, …, Bn>`, where each `Bi` is the mapped `Ai` |
| raw type `C`, where `C` has type parameters | `C<*, …, *>` |
| wildcard `? extends U`, `? super U`, `?` | `out V`, `in V`, `*`, where `V` is the mapped `U` |
| `P[]`, for a primitive type `P` | `Array<Q>`, where `Q` is the mapped `P` |
| `R[]`, for a reference type `R` | `Array<S>`, or `Array<out S>` (see rule 4), where `S` is the mapped `R` |
| type variable `T` | the type parameter `T` |

Rules:

1. A Java primitive type is mapped to a primitive type of Garlic, which is never nullable. `int` is `Int32` and `long` is `Int`, so a Java method `int size()` returns an `Int32`, which is widened where an `Int` is required ([4.3](04-conversions.md#43-implicit-conversions)).
2. The Java collection types are not mapped to the collections of Garlic. `java.util.List<String>` is the Java interface `java.util.List`, and is unrelated to the `List` of Garlic.
3. A raw type is mapped to a star projection for each type parameter, as in Kotlin. Garlic code cannot write raw types ([3.1.2](03-types.md#312-type-names)).
4. In the type of a parameter of a method or constructor, an array type of references is mapped to `Array<out S>`, so that an `Array<String>` can be passed to a parameter of type `Object[]`. If the elements are themselves such arrays, the same applies to them: the parameter type `String[][]` becomes `Array<out Array<out String>>` before [8.1.3](#813-nullness). This does not apply to arrays inside type arguments, nor to the types of fields and return values. Kotlin marks Java arrays with `(out)` for the same reason.
5. If the type parameter of the mapped type is declared `in` in Garlic, as that of `Comparable` is ([3.2.8](03-types.md#328-supertypes-of-the-built-in-types)), a wildcard `? extends U` for it is mapped to `*`, because `out V` would contradict the declared variance ([3.8.3](03-types.md#383-projections)). Likewise, `? super U` for a type parameter declared `out` is mapped to `*`.
6. A Java type parameter with the bounds `A & B` has the mapped bounds `A` and `B` ([3.8.1](03-types.md#381-type-parameters-and-bounds)). A type parameter without a bound has the bound `java.lang.Object`, which is mapped to `Any`.

**[Open]** Whether the boxed classes such as `java.lang.Integer` can be written as types in Garlic code, and what they denote there, is not yet decided. The mapped types of Kotlin classes that have no Java counterpart, such as the unsigned types and value classes, and of the inner classes of generic Java classes, such as `G<String>.In<Integer>`, are not yet decided either.

### 8.1.3 Nullness

A *position* of a type is the type itself, or a type that occurs in it at any depth: a type argument, the bound of a wildcard, the element type of an array, or a use of a type variable. The bounds of a type parameter are also positions. Each position, other than a Java primitive type and `void`, is made either nullable or non-null by the first of the following rules that applies. This includes the boxed classes, such as `java.lang.Integer`, although they are mapped to primitive types:

1. **Annotations.** If the position has a nullness annotation ([8.1.4](#814-nullness-annotations)), a nullable annotation makes it nullable, and a non-null annotation makes it non-null. A non-null annotation on a use of a type variable `T` gives the non-null part `T & Any` ([3.3](03-types.md#33-nullable-types)). If a position has both kinds, it is nullable, and an implementation SHOULD warn.
2. **Kotlin metadata.** If the declaration is in a class compiled by Kotlin, the position is as specified in [8.1.5](#815-kotlin-classes).
3. **[Open]** A way to declare the nullness of existing Java declarations afterwards, in files outside the class files, and such declarations provided with the compiler for the main APIs of the JDK, are not yet decided. They are to take effect at this level.
4. **Null-marked code.** If the declaration is in null-marked code ([8.1.6](#816-null-marked-code)), the position is as specified there.
5. **Otherwise** the position is nullable. A type `U` becomes `U?`, and a use of a type variable `T` becomes `T?`.

Rule 5 does not apply to the following positions, which are non-null unless rules 1 to 4 make them nullable:

- a supertype of a Java class, and the type arguments in it at any depth. `java.util.ArrayList<E>` has the supertype `java.util.List<E>`, and a Java enum class `Level` has the supertype `Enum<Level>`
- the type arguments in the bounds of a type parameter, at any depth. The bound itself follows rule 5: the bound `Comparable<T>` of `<T extends Comparable<T>>` is `Comparable<T>?`
- the type argument of `java.lang.Class`. A parameter `Class<T> c` has the type `Class<T>?`, so that `String::class`, of type `Class<String>` ([5.14.7](05-expressions.md#5147-class-literals)), can be passed to it
- a type argument `A` for which `A?` would not satisfy the bounds of the corresponding type parameter, after `A?` is substituted for the type parameter in them. `EnumSet.noneOf` returns `java.util.EnumSet<E>?`, because `E?` does not satisfy the bound `Enum<E?>?`: the bound of `E` is `Enum<E>`, and the type argument of `Enum` is invariant. Likewise, a type argument for a type parameter that null-marked code declares with a non-null bound remains non-null

Otherwise an `ArrayList<String>` would not be a `List<String>`, a Java enum class would not satisfy the bound `Enum<E>`, `String` would not satisfy the bound `Comparable<T>`, and some types, such as `EnumSet<E?>`, would not satisfy their own bounds. The values that are read through the members are still nullable, by the types of the members.

The element type of an array whose Java element type is a boxed class is always nullable, whatever rules 1 to 4 give: `Integer[]` is `Array<Int32?>`, which is represented as `Integer[]`. `Array<Int32>` would be `int[]` ([3.4.1](03-types.md#341-representation)).

Rule 5 otherwise applies to every position, including type arguments and array elements, unlike in Kotlin, which uses platform types instead. A Java method `java.util.List<String> names()` without annotations returns a `java.util.List<String?>?`, and a parameter `String[] args` has the type `Array<out String?>?`. A primitive type is never affected: `int[]` becomes `Array<Int32>?`.

A wildcard `?` is mapped to `*`, which is not a position and is never nullable itself. Its bound is the bound of the corresponding type parameter ([3.8.3](03-types.md#383-projections)), which is a position of the declaration of that type parameter.

```kotlin
// Java, without annotations:
//   public static String[] split(String s, java.util.List<? extends CharSequence> sep)
// Garlic:
//   fun split(s: String?, sep: java.util.List<out CharSequence?>?): Array<String?>?
```

### 8.1.4 Nullness annotations

An annotation is a *nullness annotation* if it is declared in one of the following packages, which are those that Kotlin lists as supported, and has one of the following simple names:

- nullable: `Nullable`, `CheckForNull`, `PossiblyNull`
- non-null: `NonNull`, `NotNull`, `Nonnull`

| Package | Origin |
| --- | --- |
| `org.jetbrains.annotations` | JetBrains |
| `org.jspecify.annotations` | JSpecify |
| `com.android.annotations`, `android.support.annotation`, `androidx.annotation`, `android.annotation` | Android |
| `javax.annotation` | JSR-305 |
| `edu.umd.cs.findbugs.annotations` | FindBugs |
| `org.eclipse.jdt.annotation` | Eclipse |
| `lombok` | Lombok |
| `io.reactivex.rxjava3.annotations` | RxJava 3 |
| `io.vertx.codegen.annotations` | Vert.x |

An implementation MAY recognize other annotations, for example from its configuration, and MUST document them.

Rules:

1. The position of an annotation is the position at which Java places it ([JLS 9.7.4](https://docs.oracle.com/javase/specs/jls/se25/html/jls-9.html#jls-9.7.4)), as recorded in the class file. Annotations whose retention is `CLASS`, such as those of JetBrains, are read as well as those whose retention is `RUNTIME`. An annotation that can be applied to type uses therefore applies to the type that follows it: `@Nullable String[] f()` makes the elements nullable, and `String @Nullable [] f()` the array. An annotation that can be applied only to declarations, such as a method, a field, or a parameter, applies to the type of that declaration as a whole. If an annotation can be applied both to type uses and to declarations, as those of JetBrains can, the class file records it both ways, and the record as a declaration annotation is ignored: `@NotNull String[] f()` with the annotation of JetBrains makes only the elements non-null.
2. The JSR-305 annotation `javax.annotation.Nonnull` is non-null only if its element `when` is `ALWAYS`, which is its default. With any other value, it is nullable: `@Nonnull(when = When.MAYBE)` is the definition of `@CheckForNull`.
3. Annotations that set a default for a scope, such as the JSR-305 annotations `@ParametersAreNonnullByDefault` and those declared with `@TypeQualifierDefault`, have no effect. The positions in their scope remain nullable. Kotlin reports warnings for them by default.
4. A nullness annotation on a primitive type has no effect, and an implementation SHOULD warn about a nullable annotation there.

### 8.1.5 Kotlin classes

A class file with the annotation `kotlin.Metadata` was compiled by Kotlin. Its types are mapped from the JVM signatures by [8.1.2](#812-mapping-of-types), as for Java. The nullness of each position is then taken from the Kotlin types recorded in the metadata: a position is nullable if the Kotlin type there is nullable or a platform type. A use of a type parameter `T` is `T`, `T?` is `T?`, and `T & Any` is `T & Any`. Any other position is non-null. The rules for boxed arrays and for supertypes in [8.1.3](#813-nullness) still apply. A Kotlin `List<String>` returned by a function is therefore a `java.util.List<String>`, and a Kotlin `Int` is an `Int32`.

If the metadata cannot be read, for example because it was written by a later version of Kotlin than the implementation supports, the class is treated as a Java class, and an implementation SHOULD warn.

### 8.1.6 Null-marked code

The JSpecify annotation `org.jspecify.annotations.NullMarked` can be applied to a module, a package, a class, a method, or a constructor, and marks the code in it as *null-marked*: the declarations in the module or package, or the annotated class, method, or constructor itself, including its signature and type parameters, and everything in its body, including nested classes. Packages are not nested: marking `a` does not mark `a.b`. The annotation `org.jspecify.annotations.NullUnmarked` on a package, class, method, or constructor inside such code ends it. The innermost of these annotations applies. If one element has both, neither applies to it, and an implementation SHOULD warn.

In null-marked code, a position without a nullness annotation is determined as follows. These rules follow JSpecify, but are not all of its rules:

1. A type other than a use of a type variable is non-null.
2. A use of a type variable `T` is the type parameter `T` itself. Whether it can be `null` depends on the type argument.
3. The bounds of a type parameter are non-null, including the implicit bound `java.lang.Object`. A type parameter declared as `<T>` is therefore non-null, and `<T extends @Nullable Object>` permits nullable type arguments.

```kotlin
// Java:
//   @NullMarked
//   interface Cache<K, V extends @Nullable Object> {
//       V get(K key);
//       @Nullable V find(K key);
//       java.util.List<String> keys();
//   }
// Garlic:
//   interface Cache<K : Any, V : Any?> {
//       fun get(key: K): V
//       fun find(key: K): V?
//       fun keys(): java.util.List<String>
//   }
```

## 8.5 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| Java type without nullness annotations | platform type `T!` | `T?` |
| type argument of a Java type without annotations | platform type | nullable: `java.util.List<String?>?` |
| `int` and `long` | `Int` and `Long` | `Int32` and `Int` |
| `int[]` | `IntArray` | `Array<Int32>?` |
| `java.util.List` | the mapped type `(Mutable)List` | the Java interface `java.util.List`, unrelated to `List` |
| JSR-305 default annotations | warnings by default | no effect |
