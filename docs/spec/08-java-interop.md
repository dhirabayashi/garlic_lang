# 8. Null safety and Java interoperability

This chapter specifies how Garlic sees Java declarations, and how Java sees Garlic declarations. The rules about nullable types in Garlic code are specified in [3.3](03-types.md#33-nullable-types) and in chapter [5](05-expressions.md).

The following related topics are specified elsewhere: the built-in types and their JVM types (chapter [3](03-types.md)), SAM conversion ([5.14.4](05-expressions.md#5144-sam-conversion)), imports and the default import of `java.lang` ([7.2](07-declarations.md#72-scope-and-name-resolution)), and the conversion of Java exceptions (chapter 9).

This chapter is being written. Only 8.1 and 8.2 are written so far. Inheriting from Java classes, and how Java sees Garlic declarations, are to be specified in 8.3 and 8.4.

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
- the type of an enum constant, and that of a field that is a constant ([8.2.2](#822-fields)), because their values are never `null`
- the return type of the method `iterator()` of `java.lang.Iterable`, and of the methods that override it, so that a `for` can use them ([6.5.1](06-statements.md#651-for)). The type argument of the returned `java.util.Iterator` follows rule 5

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

## 8.2 Java members in Garlic

### 8.2.1 Access

The fields, methods, and constructors of a Java class are its members in Garlic, with the types given by [8.1](#81-java-types-in-garlic), including those that it inherits.

1. An instance member is accessed through an expression, and a static member through the name of the class, as in `Math.abs(x)` ([5.4.1](05-expressions.md#541-)). A static member that a class inherits, by the rules of Java, can also be accessed through the name of the inheriting class. The static methods of an interface are not inherited.
2. A `public` member is visible wherever its class is visible. A `protected` member is visible as specified in [7.3](07-declarations.md#73-visibility), and also in the package of its class. A member without an access modifier is visible in the package of its class, and a `private` member is not visible. The same applies to the classes themselves.
3. The members that a class inherits from `java.lang.Object` are those of `Any` ([3.2.5](03-types.md#325-any)). `getClass`, `wait`, `notify`, and `notifyAll` cannot be called, and `clone` and `finalize` can be used only if a class declares them itself as members that are visible. For an expression `e` of a non-null type, `e.javaClass` is the same as `e::class` ([5.14.7](05-expressions.md#5147-class-literals)). There is no way to call `wait` and `notify`; use `java.util.concurrent` instead.
4. For a Java class that is mapped to a built-in type ([8.1.2](#812-mapping-of-types)), the instance members are those of the built-in type, as specified in chapter [3](03-types.md) and in the standard library specification. The static members are accessed through the qualified name of the Java class, or through its simple name if [7.2.4](07-declarations.md#724-default-imports) imports it: `java.lang.Integer.bitCount(5)`, `java.lang.String.valueOf(x)`.
5. A Java enum class is an enum class. It has the members listed in [7.10](07-declarations.md#710-enum-classes), such as `name`, `ordinal`, and `entries`, in place of the Java methods `name()`, `ordinal()`, `values()`, and `valueOf(String)`. Its entries are its enum constants.
6. A Java `sealed` interface, or a Java class that is both `sealed` and `abstract`, is a sealed type for the exhaustiveness of `when` ([5.12.2](05-expressions.md#5122-exhaustiveness)) and for smart casts. Its direct subtypes are its permitted subclasses. A `sealed` class that is not `abstract` can have instances of its own, and is not such a type.

### 8.2.2 Fields

A field is a property without accessors: a `val` if it is `final`, and otherwise a `var`. Reading and assigning the property reads and assigns the field.

A `static final` field of a primitive type or of type `String` whose value is recorded as a constant in the class file is a constant ([7.6.3](07-declarations.md#763-constants)). It can be used in constant expressions.

A field is never stable ([5.10.2](05-expressions.md#5102-stable-values)), even if it is `final`. Copy its value to a local `val` to use a smart cast.

### 8.2.3 Methods and constructors

1. A method is called like a function, and a constructor like a constructor of a Garlic class. Overloads are resolved as specified in [5.5](05-expressions.md#55-calls), with the parameter types of Garlic: `f(int)` and `f(long)` are `f(Int32)` and `f(Int)`, and `f(1)` calls the latter. The type of a constructor call is never nullable.
2. A parameter `T... xs` is a `vararg` parameter. Its element type is the type that [8.1](#81-java-types-in-garlic) gives to the elements of the array, so `String...` without annotations is `vararg xs: String?`. As for other `vararg` parameters, an array is passed as `*a` ([5.5.1](05-expressions.md#551-arguments-and-parameters)).
3. Arguments cannot be named, and Java parameters have no default values.
4. An instance method whose name, parameters, and return type satisfy the table in [7.5.4](07-declarations.md#754-operator-functions) counts as declared with `operator`. `xs[0]` therefore calls `java.util.List.get`, and `x in xs` calls `contains`. The index is an `Int32`, so `xs[i]` with an `Int` is a compile-time error.
5. A method does not count as declared with `infix`, as in Kotlin.
6. A type argument in the type of a parameter, at any depth, that is `U?` only because of rule 5 of [8.1.3](#813-nullness) accepts `U` as well as `U?`: if the corresponding type argument in the type of the argument of the call is not nullable, the parameter type has `U` there instead, both for assignability and for type argument inference. The corresponding type argument is that of the supertype of the argument with the class of the parameter type. Both a `java.util.List<String>` and a `java.util.List<String?>` can therefore be passed to a parameter `List<String>` without annotations. This also applies to the assignment of a synthetic property ([8.2.4](#824-getters-and-setters)), but not to the element type of an array, because the elements of arrays are not checked ([8.2.6](#826-null-checks)), and not to a type argument that is nullable for another reason, such as an annotation.

Rule 6 lets Java code store `null` in a `java.util.List<String>`. The type of `get` is still `String?`, because `java.util.List` has no annotations, and the results of methods with non-null types are checked ([8.2.6](#826-null-checks)).

```kotlin
val xs = java.util.ArrayList<String>()
xs.add("a")
xs[0] = "b"                // xs.set(0, "b")
println(xs[0])             // b: xs.get(0), of type String?
java.util.Collections.sort(xs)     // OK: the parameter List<T> accepts a List<String>
for x in xs { println(x) } // x is a String?
```

### 8.2.4 Getters and setters

The methods that follow the naming conventions of Java for getters and setters can also be used as a property. Such a property is a *synthetic property*. The methods themselves can still be called.

1. A *Java getter* is an instance method without parameters and type parameters, whose return type is not `void`, and whose name is `get` or `is` followed by at least one character that is not one of `a` to `z`.
2. The name of the property for a getter `isXyz` is `isXyz`. For a getter `getXyz`, it is the name without `get`, in which the uppercase ASCII letters at the beginning are changed to lowercase as follows: if there are none, the name is unchanged; if there is only one, it is changed; if the whole rest of the name consists of them, all are changed; otherwise all but the last of them are changed. `getName` gives `name`, `getURL` gives `url`, and `getURLName` gives `urlName`. If the result does not have the form of an identifier without back quotes, as for `get1`, there is no property. It can be a keyword, and is then written in back quotes.
3. The type of the property is the return type of the getter.
4. The property is a `var` if there is a visible instance method named `set` followed by the rest of the name of the getter, without type parameters, with exactly one parameter, which is not `vararg` and whose type is the type `T` of the property or `T?`. Otherwise it is a `val`. Assigning the property calls this method, and ignores its result. In particular, if the getter returns `String?` and the setter requires a `String`, the property is a `val`, and the setter must be called as a method.
5. A method without parameters that reads a component of a Java record is also a getter. The name of the property is that of the component.
6. A setter without a getter gives no property. If several getters give the same name, using the name is a compile-time error.
7. A synthetic property is a member. If the class has a visible field with the name, the name denotes the field.
8. A synthetic property is never stable, because each use of it is a call.

```kotlin
// Java:
//   class User {
//       public String getName() { ... }
//       public void setName(String name) { ... }
//       public boolean isActive() { ... }
//   }
user.name = "Ann"          // user.setName("Ann")
println(user.name)         // user.getName(), of type String?
if user.isActive { ... }   // user.isActive()
```

### 8.2.5 Members of the Java collections

Some methods of the collection interfaces of `java.util` have parameters of type `Object`, although only a key or an element is meaningful there. With the type `Any?`, an integer literal argument would be an `Int`, and never equal to an `Int32` in the collection. In Garlic, these parameters have the following types before [8.1.3](#813-nullness) is applied, as in Kotlin. `E`, `K`, and `V` are the type parameters of the interfaces:

| Interface | Methods |
| --- | --- |
| `java.util.Collection<E>` | `contains(E)`, `remove(E)`, `containsAll(java.util.Collection<out E>)`, `removeAll(java.util.Collection<out E>)`, `retainAll(java.util.Collection<out E>)` |
| `java.util.List<E>` | `indexOf(E)`, `lastIndexOf(E)` |
| `java.util.Map<K, V>` | `containsKey(K)`, `containsValue(V)`, `get(K)`, `getOrDefault(K, V)`, `remove(K)`, `remove(K, V)` |

1. The same applies to every method of a Java class or interface that overrides one of these methods, such as `java.util.HashMap.get`, with the type arguments of the interface as a supertype of the class.
2. If the receiver has a projected type ([3.8.3](03-types.md#383-projections)), the parameter type is the type that reading a value of the type parameter gives, so that the methods can still be called: `contains` of a `java.util.List<out Number?>` accepts a `Number?`. This is safe, because the methods do not store the argument, except for the second parameter of `getOrDefault`, to which this rule does not apply.
3. The method `remove(int)` of `java.util.List`, and every method that overrides it, is named `removeAt` in Garlic, as in Kotlin. `remove` always removes an element, and never means an index.

```kotlin
val m = java.util.HashMap<Int32, String>()
m.put(1, "a")
println(m.get(1))          // a: the literal is an Int32
val i = 0
m.get(i)                   // error: an Int is not an Int32

val xs = java.util.ArrayList<String>()
xs.add("a")
xs.remove(0)               // error: 0 is not a String
xs.removeAt(0)             // OK
```

### 8.2.6 Null checks

A Java method or field can give `null` although its type in Garlic is non-null, because the annotations are not checked in Java, or because a collection contains `null`. Therefore values are checked where they come from Java:

1. If the type of a call of a Java method, or of reading a Java field, is a non-null type after the type arguments have been substituted, and the return type or the type of the field is not a Java primitive type, the value is compared with `null` when the call or the read completes. If it is `null`, the expression panics.
2. If a parameter of the function type of an interface ([8.2.7](#827-sam-conversion)) has a non-null type that is not a Java primitive type, or if [8.2.7](#827-sam-conversion) permits a lambda literal or an anonymous function to declare a non-null type for it, the argument is compared with `null` when Java code calls the method. If it is `null`, the call panics before the body is executed.
3. The check applies only to the value itself, and not to the elements of an array or of a collection in it. An element is checked when it is read by a call of a Java method, if rule 1 applies to that call. `java.util.List.get` has no annotations, so its result is nullable and is not checked. If the type of a call is a type parameter that is not known to be non-null, the result is not checked either.
4. The elements of an array are not checked when they are read. An `Array<String>` that comes from Java can therefore contain `null` in spite of its type. An access to a member through such a value panics.

An implementation MAY omit a check if the value cannot be `null`. The message of the panic SHOULD name the method, field, or parameter.

A value of a nullable type is not checked, because the type system already requires that `null` is handled.

### 8.2.7 SAM conversion

A Java interface permits SAM conversion ([5.14.4](05-expressions.md#5144-sam-conversion)) if it is not `sealed`, and has exactly one abstract method, including inherited ones, which has no type parameters. Abstract methods that are also `public` methods of `java.lang.Object`, such as `equals` in `java.util.Comparator`, are not counted.

1. The function type of the interface is `(P1, …, Pn) -> R`, where `Pi` and `R` are the parameter types and the return type of the method, given by [8.1](#81-java-types-in-garlic). `void` is `Unit`.
2. If the type of the interface has projections, each is replaced before the function type is determined, as in Java ([JLS 9.9](https://docs.oracle.com/javase/specs/jls/se25/html/jls-9.html#jls-9.9)): `out U` and `in U` by `U`, and `*` by the bound of the type parameter. For the type `java.util.Comparator<in String?>`, the function type is `(String?, String?) -> Int32`.
3. If rule 5 of [8.1.3](#813-nullness) makes the type of the parameter nullable in the declaration of the method, whatever the type arguments of the interface are, a parameter of a lambda literal or an anonymous function can be declared with a non-null type `Q`, if the non-null part of `Pi` is a subtype of `Q`. The argument is then checked ([8.2.6](#826-null-checks)). In type argument inference, the declaration gives the constraint that the non-null part of `Pi` is a subtype of `Q`. A parameter without a type has the type `Pi`, and is nullable.
4. Rule 3 does not apply if `Pi` is nullable for another reason, such as a nullness annotation, because `null` is then an expected argument. Nor does it apply to callable references and other function values, whose type MUST be a subtype of the function type of the interface.

```kotlin
val byLength = java.util.Comparator<String> { a: String, b: String ->
    a.length.compareTo(b.length)       // a and b are checked when the method is called
}
val byLength2 = java.util.Comparator<String> { a, b ->
    a.length.compareTo(b.length)       // error: a and b are String?
}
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
| parameter of a lambda for a Java interface without annotations | platform type | nullable, unless the lambda declares a non-null type, which is checked |
| `java.util.List<String>` for a Java parameter `List<String>` without annotations | accepted, because the type argument is a platform type | accepted, although the parameter is a `java.util.List<String?>?` |
| `wait` and `notify` | through a cast to `java.lang.Object` | not available |
| `valueOf` of a Java enum class | throws an exception for an unknown name | returns `null` |
