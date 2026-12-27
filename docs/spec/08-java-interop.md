# 8. Null safety and Java interoperability

This chapter specifies how Garlic sees Java declarations, and how Java sees Garlic declarations. The rules about nullable types in Garlic code are specified in [3.3](03-types.md#33-nullable-types) and in chapter [5](05-expressions.md).

The following related topics are specified elsewhere: the built-in types and their JVM types (chapter [3](03-types.md)), SAM conversion ([5.14.4](05-expressions.md#5144-sam-conversion)), imports and the default import of `java.lang` ([7.2](07-declarations.md#72-scope-and-name-resolution)), and the conversion of Java exceptions (chapter 9).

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

7. `String`, `Boolean`, `Char`, the numeric types, and the array types are also subtypes of `java.io.Serializable`, and the array types are subtypes of `java.lang.Cloneable`, as in Kotlin. An `Int` can therefore be passed to a parameter of type `Serializable`. The other interfaces that the JVM classes of these types implement, such as `java.lang.constant.Constable`, are not supertypes in Garlic. The supertypes given by this rule are not candidates for a common supertype ([3.13](03-types.md#313-common-supertype)).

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
- the return type of a method that overrides `toString()` of `java.lang.Object`, because `toString()` of `Any` returns a `String`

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
3. The members that a class inherits from `java.lang.Object` are those of `Any` ([3.2.5](03-types.md#325-any)). `getClass`, `wait`, `notify`, and `notifyAll` cannot be called, and `clone` and `finalize` can be used only if a class declares them itself as members that are visible, or as specified in [8.3.4](#834-methods-with-the-same-signature). For an expression `e` of a non-null type, `e.javaClass` is the same as `e::class` ([5.14.7](05-expressions.md#5147-class-literals)). There is no way to call `wait` and `notify`; use `java.util.concurrent` instead.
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
9. A function of a Garlic class that overrides a Java getter or setter ([8.3.2](#832-overriding-java-methods)) is also one. The type of the property is then the return type of the override. Other functions of Garlic classes give no synthetic properties.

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
2. If a parameter of the function type of an interface ([8.2.7](#827-sam-conversion)) has a non-null type that is not a Java primitive type, or if [8.2.7](#827-sam-conversion) permits a lambda literal or an anonymous function to declare a non-null type for it, the argument is compared with `null` when Java code calls the method. If it is `null`, the call panics before the body is executed. The same applies to each parameter with such a type of a function that overrides a Java method ([8.3.2](#832-overriding-java-methods)), except as specified in [8.3.3](#833-overriding-members-of-the-java-collections).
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

## 8.3 Inheriting from Java classes

The rules of [7.7.4](07-declarations.md#774-supertypes) and [7.7.5](07-declarations.md#775-overriding) apply to Java supertypes too, with the additions in this section.

### 8.3.1 Java supertypes

A Garlic class can have a Java class as its superclass, and Garlic classes and interfaces can have Java interfaces as supertypes.

1. The following MUST NOT be written in a supertype list: a `final` Java class, which includes every Java record, a Java enum class, a Java annotation interface, `java.lang.Enum`, and `java.lang.Record`.
2. A `sealed` Java class or interface MUST NOT be a direct supertype of a Garlic class or interface, because its permitted subclasses are fixed in its class file. A permitted subclass that is declared `non-sealed` can be one.
3. The arguments of the superclass, and those of `super(...)`, select a constructor of the Java class that is visible in the subclass, as specified in [8.2.3](#823-methods-and-constructors). A `protected` constructor can be called in these two places. Any other call of it, such as `Base(1)` in the body of a subclass, is a compile-time error outside the package of the Java class.
4. A class with type parameters MUST NOT be a subclass of `java.lang.Throwable`.

### 8.3.2 Overriding Java methods

An instance method of a Java class is open ([7.7.5](07-declarations.md#775-overriding)) if it is neither `final` nor `private`. Static methods and fields are not open. A method with an implementation in a Java interface, that is, a default method, need not be overridden, and its implementation can be called with `super.m` or `super<I>.m` ([5.2.2](05-expressions.md#522-this-and-super)).

A function that overrides a Java method is declared with `override`. Its types are compared with those that [8.1](#81-java-types-in-garlic) gives to the method, after the type arguments of the supertype have been substituted:

1. **Parameter types.** Each parameter type MUST be the same as that of the method, except that at each position that is `U?` only because of rule 5 of [8.1.3](#813-nullness), it can have `U`, or the non-null part of `U`, instead of `U?`. This applies to the parameter type itself and to the type arguments in it at any depth, but not to the element type of an array or to a position inside it. A parameter with a non-null type is checked when the function is called ([8.2.6](#826-null-checks)). The elements of a collection are not checked.
2. **Arrays.** Where [8.1.2](#812-mapping-of-types) gives a parameter the type `Array<out S>`, the override can have `Array<S>` instead. Java code can still pass an array whose JVM element type is a subtype of that of `S`, and storing an element of another type in it then panics ([9.2.3](09-error-handling.md#923-panics-of-the-language)), as in Java.
3. **Exact types take precedence.** If the parameter types of a function are exactly those of one Java method, the function does not override another method that it matches only through rules 1 and 2. If a class has both `f(int)` and `f(Integer)`, `override fun f(x: Int32)` overrides only the first, and `override fun f(x: Int32?)` the second.
4. **Return type.** The return type MUST be a subtype of the return type of the method. For this comparison, the return type of the method can have `U`, or the non-null part of `U`, instead of `U?` at the same positions as in rule 1. A method `List<String> names()` without annotations can therefore be overridden with the return type `java.util.List<String>`.
5. **Type parameters.** The bounds of the type parameters of a function are compared as in rule 1: `<T extends Comparable<T>>` can be overridden with `<T : Comparable<T>>`.
6. **Overrides of overrides.** If the method is overridden in a Garlic class or interface, a further override in a subtype of it is compared with that override, by the rules of [7.7.5](07-declarations.md#775-overriding), and not with the Java method. If the first override declares a parameter as `String`, the further one MUST do so too.
7. **Several supertypes.** If a function overrides methods of several supertypes, these rules apply to each of them. If one supertype gives a parameter the type `String` by an annotation, and another gives `String?` by rule 5 of [8.1.3](#813-nullness), the parameter MUST be a `String`.
8. **Inherited implementations.** A method that a class inherits from a Java class or interface implements an abstract function of another supertype if a function with the parameter types of the abstract function could override the method by these rules, and if the return type of the method is a subtype of that of the function. If the parameter types match but the return type is not a subtype, for example because it is `String?` and not `String`, the class MUST override the method.
9. **Visibility.** An override of a method without an access modifier is `protected` if it has no visibility modifier, and can be declared `protected`, `internal`, or `public`. A class that inherits an abstract method that is not visible in it MUST be abstract, because it cannot override the method.
10. **Getters and operators.** A Java getter or setter is overridden as a function, as in `override fun getName(): String`, and not as a property: a synthetic property is not open. A function that overrides a method that counts as declared with `operator` ([8.2.3](#823-methods-and-constructors)) counts as declared with `operator` too.

```kotlin
// Java, without annotations:
//   public class Handler {
//       public void handle(String name, List<String> xs) { ... }
//       public List<String> names() { ... }
//   }
class MyHandler : Handler() {
    override fun handle(name: String, xs: java.util.List<String>) {    // name and xs are checked
        println(name.length)
        println(xs.get(0)?.length)     // get returns a String?
    }
    override fun names(): java.util.List<String> = java.util.ArrayList<String>()
}
class OtherHandler : Handler() {
    override fun handle(name: String?, xs: java.util.List<String?>?) { }    // OK
}
```

### 8.3.3 Overriding members of the Java collections

A class can implement or extend the collection types of `java.util`. The methods in the table of [8.2.5](#825-members-of-the-java-collections) are overridden with the parameter types given there, and `remove(int)` of `java.util.List` with the name `removeAt`: in a class with the supertype `java.util.List<String>`, these are `override fun contains(o: String): Boolean` and `override fun removeAt(index: Int32): String`.

Java code can call these methods with any object. If an argument is not a value of the erased type ([3.11](03-types.md#311-erasure-and-runtime-types)) of the parameter in the override, the body is not executed, and the call has the following result, as in Kotlin:

| Method | Result |
| --- | --- |
| `contains(E)`, `remove(E)` of a collection, `containsKey(K)`, `containsValue(V)`, `remove(K, V)` | `false` |
| `indexOf(E)`, `lastIndexOf(E)` | -1 |
| `get(K)`, `remove(K)` of a map | `null` |
| `getOrDefault(K, V)` | the second argument. Only the first argument is tested |

1. This applies to `null` too, if the parameter has a non-null type: the call has the result in the table, and does not panic.
2. If the type of the parameter is a type parameter, its erased type is that of its bound, so that a class with the supertype `java.util.List<E>` receives every object for an unbounded `E`.
3. The elements of the argument of `containsAll`, `removeAll`, and `retainAll` are not tested.

```kotlin
class Words : java.util.AbstractList<String>() {
    override fun size(): Int32 = 1
    override fun get(index: Int32): String = "a"
    override fun contains(o: String): Boolean = o.equals("a")
}
// In Java, new Words().contains(1) is false.
```

### 8.3.4 Methods with the same signature

1. If a function or an accessor of a property in a Garlic class or interface is compiled to a JVM method with the same name and the same erased parameter types as a method that the class inherits from a Java class or interface, including a static method but not a method that is not visible, it MUST override that method by the rules above, whatever its return type is. Otherwise it is a compile-time error. This applies to the methods of `java.lang.Object` as well: a class cannot declare `fun wait()`, `fun wait(n: Int)`, or `fun notify()`.
2. Rule 1 does not apply to the methods `finalize()` and `clone()` of `java.lang.Object`. A function `finalize()` without a return value that is not `private` is declared without `override`, and is called by the JVM as in Java. An implementation SHOULD warn about it, because finalization is deprecated.
3. A class or interface with the supertype `java.lang.Cloneable` has the member `protected open fun clone(): Any`, unless a Java supertype declares a `clone()` that is visible. `super.clone()` calls the method of `java.lang.Object`, which makes a shallow copy.
4. A property can have the same name as a visible Java field that the class inherits. It does not override the field, but hides it: in the class and its subclasses, the name denotes the property. An implementation SHOULD warn. A Java field does not implement an abstract property.

```kotlin
class Buffer(var size: Int) : Cloneable {
    public override fun clone(): Buffer = super.clone() as Buffer
}
```

## 8.4 Garlic declarations in Java

This section specifies the JVM classes, methods, and fields that Java code can use. The method with which a program is started is specified in [10.1.3](10-program-execution.md#1013-the-jvm-method). An implementation can generate others, for example for default values and for lambda literals. They are unspecified, and MUST be marked as synthetic or be otherwise inaccessible in Java source code.

### 8.4.1 File classes

The top-level functions and properties of a source file are static members of a JVM class in the package of the file, the *file class*.

1. The name of the file class is formed from the name of the file without its extension: each character that cannot occur in a Java identifier is replaced by `_`; if the first character cannot begin a Java identifier, `_` is put before it; if the first character is one of `a` to `z`, it is changed to uppercase; and `Garlic` is appended. The functions of `util.gar` are in `UtilGarlic`, and those of `my-util.gar` in `My_utilGarlic`. The extension of source files is not decided yet, and `.gar` is used here only as an example.
2. The annotation `@file:JvmName("Util")` gives the file class the name `Util` instead ([8.4.5](#845-jvmname-and-jvmoverloads)).
3. A file without top-level functions and properties has no file class. Tests ([10.4.1](10-program-execution.md#1041-test-declarations)) do not count.
4. It is a compile-time error if two file classes of a module, or a file class and a class, have the same qualified name. This happens, for example, if two files with the same name in different directories have the same package.

### 8.4.2 Classes and interfaces

1. A class or interface is a JVM class or interface with the same name in the package of the file. A nested class is a static nested class, and is named `Outer.Nested` in Java. The names of local classes are unspecified.
2. A class is `final` in Java unless it is declared `open`, `abstract`, or `sealed`. `abstract` and `sealed` classes are `abstract`. An enum class is `final` unless one of its entries has a class body, and is `abstract` if it has an abstract member, declared or inherited, that it does not implement itself.
3. A sealed class or interface lists its direct subtypes as its permitted subclasses, so that Java code cannot declare others, and a `switch` in Java can be exhaustive. Java code cannot call the constructors of a sealed class.
4. A function, a getter, or a setter with a body in an interface is a default method, or a `private` method if it is `private`. Java classes that implement the interface need not override default methods.
5. An enum class is a Java enum class, and its entries are its enum constants. In Java, it has the methods of every Java enum class: `name()`, `ordinal()`, which returns an `int`, `values()`, and `valueOf(String)`, which throws an exception for an unknown name. `C.entries` is the static method `getEntries()`.
6. The generated members of a data class ([7.8](07-declarations.md#78-data-classes)) are methods that follow the rules for functions in [8.4.3](#843-functions-and-constructors). A data class is not a Java record.

The visibility in Java is:

| Garlic | Java |
| --- | --- |
| `public` | `public` |
| `protected` | `protected`, which in Java also permits access from the same package |
| `internal` | `public`. The JVM names of member functions and accessors are changed ([8.4.3](#843-functions-and-constructors)) |
| `private`, for a member or a nested class | `private` |
| `private`, for a top-level function or property | `private` in the file class |
| `private`, for a top-level class | without an access modifier: visible in its package |

### 8.4.3 Functions and constructors

1. A function is a method with the same name. A top-level function is a static method of the file class, and a member is an instance method, which is `final` unless it is open ([7.7.5](07-declarations.md#775-overriding)) or a member of an interface. The types of the parameters and the return value are specified in [8.4.7](#847-types-in-java).
2. An extension function has its receiver as the first parameter. `fun String.shout(n: Int)` in `util.gar` is called as `UtilGarlic.shout(s, n)`.
3. A `vararg` parameter that is the last parameter is a variable arity parameter in Java. Any other `vararg` parameter is an array.
4. Default values cannot be used from Java: all the arguments are passed, unless the function has `@JvmOverloads` ([8.4.5](#845-jvmname-and-jvmoverloads)). As an exception, if the primary constructor of a class has at least one parameter, has a default value for every parameter, and is not `private`, the class also has a constructor without parameters with the same visibility, as in Kotlin. This does not apply if the class declares such a constructor itself, or if `@JvmOverloads` already generates it.
5. The *JVM name* of a function is the first of the following that applies. The JVM name of an accessor is determined in the same way, separately for the getter and the setter, from the visibility of the accessor and with the name given by rule 2 of [8.4.4](#844-properties):
   1. If the function or accessor has the annotation `@JvmName`, the name given there, without any change, even if it is `internal`.
   2. If it is an `internal` member of a class, its name, followed by `$` and further characters that depend on the module and are otherwise unspecified. A subclass in Java or in another module therefore does not override it by accident. For `internal var name`, the names begin with `getName$` and `setName$`. For a `public` property `name` with `internal set`, they are `getName`, and a name that begins with `setName$`.
   3. Otherwise, its name. This includes top-level functions and accessors that are `internal`. The only exception is a main function with a parameter ([10.1.3](10-program-execution.md#1013-the-jvm-method)).
6. An override has a method with its own JVM name. If a function that it overrides, directly or indirectly, has a method with another name or other erased parameter or return types, the override also has a method with that signature, which executes the override, subject to [8.3.3](#833-overriding-members-of-the-java-collections). This applies to accessors too. If a class overrides an `internal` function `f` as a `public` one, or overrides both an `internal` function `f` of its superclass and a function `f` of an interface, Java code can therefore call `f()`, and calls through the superclass also execute the override.
7. An `inline` function is also a method that Java can call, unless it has a `reified` type parameter. Its body is then not expanded.
8. A name that is not a Java identifier or is a keyword of Java, such as `` `two words` `` or `` `new` ``, is not changed. Such a function cannot be called in Java source code without `@JvmName`.

### 8.4.4 Properties

1. A property is a *JVM getter* and, for a `var`, a *JVM setter*, which are methods with the same visibility as the accessors, and with the JVM names given by rule 5 of [8.4.3](#843-functions-and-constructors). They are `final`, open, or `abstract` as specified for functions there: Java code can override the getter of an `open val`, but not that of another `val`. They are static methods of the file class for a top-level property, and instance methods for a member. An extension property has its receiver as the first parameter of both.
2. If the name of the property begins with `is`, followed by a character that is not one of `a` to `z`, the name of the getter is the name of the property, and that of the setter is `set` followed by the rest of the name: `isOpen` has `isOpen()` and `setOpen(…)`. Otherwise the names are `get` and `set` followed by the name of the property, in which the first character is changed to uppercase if it is one of `a` to `z`: `name` has `getName()` and `setName(…)`.
3. An accessor that is `private` and has no body has no method. A backing field is `private`, and its name is unspecified.
4. A constant ([7.6.3](07-declarations.md#763-constants)) has no accessors. It is a `static final` field of the file class, with its name and visibility, whose value is recorded as a constant in the class file. The value is copied into the code that uses it, both in Java and in other Garlic modules, so this code MUST be compiled again if the value changes.
5. Accessors can conflict with functions, as specified in [8.4.6](#846-conflicts-between-jvm-methods).

```kotlin
// util.gar
package app

const val LIMIT = 100
var isOpen = false
fun String.shout(n: Int): String = this + "!".repeat(n)

class User(val name: String, var age: Int) {
    var visits = 0
        private set
}

// Java:
//   long n = UtilGarlic.LIMIT;
//   UtilGarlic.setOpen(true);
//   String s = UtilGarlic.shout("a", 2);
//   User u = new User("Ann", 30);
//   u.setAge(31);
//   long v = u.getVisits();         // there is no setVisits
```

### 8.4.5 `@JvmName` and `@JvmOverloads`

`@JvmName(name: String)` and `@JvmOverloads` are built-in annotations, as in Kotlin. They change only what Java sees, and have no effect on Garlic code that uses the declarations, except for conflicts between JVM names.

1. `@JvmName` gives the JVM name of a function, of an accessor, or, as `@file:JvmName`, of the file class. On an accessor, it is written before `get` or `set`. The name MUST NOT be empty or contain any of the characters `.`, `;`, `[`, `/`, `<`, and `>`, as in Kotlin. A name that is not a Java identifier is permitted, but cannot be used in Java source code.
2. `@JvmName` can be applied to top-level functions and to members of classes that are neither `open`, `abstract`, nor overrides, and to the accessors of such properties. Applying it to a class, a constructor, a property as a whole, a member of an interface, or a local function is a compile-time error.
3. With `@JvmName`, two functions whose JVM signatures would otherwise be the same can be declared together, such as `fun f(xs: List<Int>)` and `fun f(xs: List<String>)`.
4. `@JvmOverloads` can be applied to a function or constructor with default values. If `n` parameters have default values, `n` further methods or constructors are generated: the first omits the last parameter that has a default value, the second the last two, and so on. The omitted parameters have their default values. The generated methods have the JVM name and the visibility of the function, and are `final` or static. An implementation SHOULD warn if there are no default values.
5. Applying `@JvmOverloads` to an abstract function, a member of an interface, or a local function is a compile-time error. The generated methods can conflict with other methods ([8.4.6](#846-conflicts-between-jvm-methods)).

```kotlin
@JvmOverloads
fun connect(host: String, port: Int = 80, retry: Boolean = true) { ... }
// Java: connect(String, long, boolean), connect(String, long), connect(String)

val size: Int
    @JvmName("count") get() = 3
```

### 8.4.6 Conflicts between JVM methods

The JVM methods of a declaration are those that the rules above give to it: the method of a function, the accessors of a property, the methods that an override has in addition ([8.4.3](#843-functions-and-constructors)), and those that `@JvmOverloads` generates. Those that every enum class has ([8.4.2](#842-classes-and-interfaces)) belong to the class, and the entry point of a program ([10.1.3](10-program-execution.md#1013-the-jvm-method)) to the file class.

1. Two declarations of one class or of one file class MUST NOT have methods with the same JVM signature ([3.11](03-types.md#311-erasure-and-runtime-types)). A class cannot have both a property `name` of type `String` and a function `getName(): String`.
2. A JVM method of a declaration in a class or interface MUST NOT have the same name and the same erased parameter types as a method that the class or interface inherits, unless the declaration overrides the declaration of that method ([7.7.5](07-declarations.md#775-overriding), [8.3.2](#832-overriding-java-methods)). This does not depend on whether the inherited method is `final`, on the return types, or on whether the inherited method comes from Garlic or from Java. For Java methods, [8.3.4](#834-methods-with-the-same-signature) gives the details. Methods that are `private` on the JVM are not inherited.
3. If a class or interface inherits two methods with the same name and the same erased parameter types from different supertypes, it is a compile-time error unless the declarations of the two match each other by the rules for overriding ([7.7.5](07-declarations.md#775-overriding), [8.3.2](#832-overriding-java-methods)), whether or not they are open. The class need not declare such a member itself. A function `getSize()` of a superclass can therefore implement a function `getSize()` of an interface, even if it is not open. The error happens, for example, if one supertype has a function `getSize()` and another a property `size`.

Without rules 2 and 3, a function could replace the getter of an unrelated property, or the reverse, on the JVM. The return types do not matter there, because Java treats a method in a subclass with the same name and parameters as an override. For this reason a class cannot have a property `` `class` ``: `getClass()` is a method of `java.lang.Object`.

```kotlin
open class Base {
    open fun getSize(): Int = 1
}
class Child : Base() {
    val size: Int = 2          // error: the getter would override Base.getSize on the JVM
}
```

### 8.4.7 Types in Java

The Java type of a parameter, a return value, or an accessor is determined by its type in Garlic:

| Garlic type | Java type |
| --- | --- |
| the built-in types of [3.2](03-types.md#32-built-in-types) | their JVM types. `Int` is `long`, `Int?` is `java.lang.Long`, `Any` is `java.lang.Object`, and `Nothing` is `java.lang.Void` |
| `Array<P>`, for a primitive type `P` | the array of its JVM type: `Array<Int>` is `long[]` |
| any other array type | an array of the Java type of the element: `Array<Source<Int>>` is `Source<Long>[]`, and `Array<T>` is `T[]`. `Array<*>` and `Array<in A>` are `Object[]` |
| a primitive type as a type argument or a bound | the boxed class, such as `java.lang.Long` for `Int` |
| `C<A1, …, An>` | `C` with the type arguments determined below |
| type parameter `T` | the type variable `T`, with the Java types of its bounds |
| `Unit`, as the return type of a function | `void`. If the function overrides one with another Java return type, such as a type parameter or `Any`, the further method of [8.4.3](#843-functions-and-constructors) returns the `Unit` object ([3.2.6](03-types.md#326-unit)) |
| `Unit` elsewhere, including the type of a property, and `Unit?` | the class of the `Unit` object |
| `(P1, …, Pn) -> R` | an interface with the abstract method `invoke`, which has the same number of parameters. It is `Function0` for no parameter, `Function1` for one, and so on. A receiver is the first parameter |
| `Result<T, E>`, `Ok<T>`, `Err<E>` | the classes with these names |
| the collections of Garlic | the interfaces and classes of the standard library. They do not implement the collection interfaces of `java.util`, and are converted explicitly, for example with `toJavaList()` |

**[Open]** The packages of `Function0` and the others, of `Unit`, of `Result`, and of the collections, and the interface for function types with more than 22 parameters, are not yet decided.

1. The interfaces for function types are declared as in `interface Function1<in P1, out R> { fun invoke(p1: P1): R }`. Java code can pass a lambda expression where a function type is expected, and call `invoke` on a function value.
2. A Java lambda expression for a function type that returns `Unit` must return a value. The value is ignored, and can be `null` ([8.4.9](#849-null-checks-of-arguments)).
3. The type arguments of a class are written as follows. A *parameter position* is the type of a parameter of a function, constructor, or setter, the type of a receiver, the element type of a `vararg` parameter, or a bound of a type parameter. The types of return values and getters, and supertypes, are not parameter positions. A projection that repeats the declared variance has no effect ([3.8.3](03-types.md#383-projections)), and is treated as if it were not written. For a type argument `A` for the type parameter `T`:
   1. A projection `out A`, `in A`, or `*` becomes `? extends A`, `? super A`, or `?`.
   2. If `T` is declared `in` and `A` is `Nothing`, it becomes `?`.
   3. If `T` is declared `out`, and the type is in a parameter position, `A` becomes `? extends A` if it can have subtypes, as defined in rule 5.
   4. If `T` is declared `in`, and the type is in a parameter position, `A` becomes `? super A`, unless `A` is `Any` or `Any?`.
   5. Otherwise, `A` has no wildcard.
4. A type argument for an `out` parameter, a projection `out A`, and the element type of an `Array<out A>` are in a parameter position if the type that contains them is. A type argument for an `in` parameter, a projection `in A`, and a type argument of a supertype always are. The type arguments of a supertype themselves have no wildcard, but those inside them can. Any other type argument, and the element type of any other array, never are.
5. A type *can have subtypes*, for rule 3, if it is a type parameter, if its class is an interface, an enum class, or not final, or if this holds for one of its type arguments: it is `*`; it is for a parameter declared `out`, or a projection `out A`, and can have subtypes itself; or it is for a parameter declared `in`, or a projection `in A`, and is neither `Any` nor `Any?`. Nullability is ignored. `Array` counts as a final class with an invariant parameter, and the built-in types that are treated as final ([3.2.8](03-types.md#328-supertypes-of-the-built-in-types)), including `BigInt`, and `Nothing` count as final.
6. If the return type of a function or getter is a primitive type, and it overrides, directly or indirectly, a function or getter whose Java return type is not a primitive type, the Java return type is the boxed class, as in Kotlin. In a class with the supertype `Source<Int>`, `override fun next(): Int` is `Long next()`. Otherwise Java code could not extend the class, because `long` is not a subtype of `Object`. The types of parameters are not changed.

If a function that returns `Unit` overrides a function with another Java return type, it is a method that returns `void`, with a further method ([8.4.3](#843-functions-and-constructors)). Java code can call it, but cannot extend a class or interface with such an override, as in Kotlin.

```kotlin
interface Source<out T> { fun next(): T }
open class Animal
class Dog : Animal()

fun feed(s: Source<Animal>) { ... }          // void feed(Source<? extends Animal>)
fun walk(s: Source<String>) { ... }          // void walk(Source<String>): String is final
fun all(): Source<Animal> = ...              // Source<Animal> all()
fun each(f: (Animal) -> Unit) { ... }        // void each(Function1<? super Animal, Unit>)
```

### 8.4.8 Nullness in class files

The nullness of the types in Garlic is recorded with the annotations of JSpecify ([8.1.4](#814-nullness-annotations), [8.1.6](#816-null-marked-code)), so that tools for Java can check the use of Garlic declarations.

1. Each file class, and each class and interface that is not nested, has the annotation `@NullMarked`, which also applies to the classes nested in it.
2. In the signature of every method and constructor that is not `private`, and in the supertypes and the bounds of type parameters, each position that is nullable in Garlic has the annotation `@Nullable`: the type itself, type arguments, the bounds of wildcards, and the elements of arrays. `fun f(xs: Array<String?>): String?` is `@Nullable String f(@Nullable String[] xs)`.
3. A type parameter without a bound has the bound `@Nullable Object`. A bound that is nullable has `@Nullable`, and a bound that is a use of another type parameter has not: `<S, Q : S>` is `<S extends @Nullable Object, Q extends S>`. A use of a type parameter `T` has no annotation, and a use of `T?` has `@Nullable`.
4. The annotations are not needed to run a program. Garlic code does not read them from classes that were compiled by Garlic ([8.1.1](#811-java-declarations)).
5. `@NullMarked`, `@NullUnmarked`, and the nullness annotations of [8.1.4](#814-nullness-annotations) MUST NOT be applied to declarations, parameters, or files in Garlic, because they could contradict the types.

Because a type argument of a final class has no wildcard, `fun f(s: Source<String?>)` is `f(Source<@Nullable String> s)`. A tool can then report a Java call with a `Source<String>`, although Garlic permits it.

### 8.4.9 Null checks of arguments

Java code can pass `null` although a type in Garlic is non-null.

1. When a function, a constructor, or a setter is called that is neither `private` nor local, each argument whose type is non-null and that can be `null` on the JVM is compared with `null`, in the order of the parameters. If it is `null`, the call panics. This includes the receiver of an extension, and members of `private` and `internal` classes. The checks are made before anything else in the function is executed, and for a constructor, before the constructor of the superclass and its arguments. A method generated by `@JvmOverloads` checks its arguments before it evaluates default values. In a call from Garlic code, the default values are evaluated as part of the call ([5.1.1](05-expressions.md#511-order-of-evaluation)), and therefore before the checks.
2. The same applies to the arguments when a function value, such as a lambda, an anonymous function, or a callable reference, even to a `private` or local function, is called through `invoke`.
3. An argument for a parameter of a primitive type can be `null` if the call goes through a method that takes a boxed value, such as `invoke` or a function of a generic supertype. The call then panics too.
4. The elements of arrays and collections, and values whose type is a type parameter that is not known to be non-null, are not checked. If Java code creates a `Holder<String>` of a Garlic class `Holder<T>(val v: T)` with `null`, the property `v` is therefore `null`, although its type is `String`.
5. A value that a function or a getter returns is not checked. If a class in Java overrides a function or a getter of a Garlic class or interface, or if Java code provides a function value, it can return `null` where the type in Garlic is non-null. The value of the call is then `null` in spite of its type, as in Kotlin. The following types are exceptions, where the type is that of the call or the property in Garlic, after the type arguments have been substituted:
   - a primitive type: the call panics if the value is `null`, even if the value is not used
   - `Nothing`: the call panics if the function returns
   - `Unit`: the value is always `Unit`, whatever the function returns
6. An access to a member through a value that is `null` in spite of its type panics.

For the methods in the table of [8.3.3](#833-overriding-members-of-the-java-collections), that section takes precedence over these rules: `contains(null)` gives `false`, also if the element type is a primitive type.

An implementation MAY omit a check if the argument cannot be `null`, for example if it is a literal or a new object. That its type is non-null is not enough, because of rules 4 and 5. The message of the panic SHOULD name the function and the parameter.

A call of an `inline` function that is expanded has no checks. The method that Java calls has them.

```kotlin
interface HasName { fun name(): String }

fun show(h: HasName) {
    val s: String = h.name()   // null, if a Java class returns null
    println(s)                 // prints null
    println(s.length)          // panics
}
```

### 8.4.10 Annotations in class files

The rules in this section are about annotations whose types are declared in Java. Such an annotation is stored in the class file according to its retention: those with `RUNTIME` are visible to reflection, those with `CLASS` are only in the class file, and those with `SOURCE` are not stored. Repeated annotations are stored in the containing annotation, as in Java. Where the built-in annotations of Garlic can be used is specified with each of them. How they are stored is unspecified, except that `@Suppress` is not stored ([7.11.1](07-declarations.md#7111-suppress)).

An annotation MUST be applicable to the declaration. This is determined by its `@Target`:

| Declaration in Garlic | Stored on | Required element of `@Target` |
| --- | --- | --- |
| class, interface, enum class | the class | `TYPE` |
| file | the file class | `TYPE`, which must be written: an annotation without `@Target` is not applicable |
| constructor | the constructor | `CONSTRUCTOR` |
| function, getter, setter | the method | `METHOD` |
| parameter | the parameter | `PARAMETER` |
| type parameter | the type parameter | `TYPE_PARAMETER`, which must be written |
| enum entry | the enum constant | `FIELD` |
| local variable | not stored | `LOCAL_VARIABLE` |
| property | see below | `FIELD`, `METHOD`, or `PARAMETER` |

Local classes and local functions follow the rows for classes and functions, but where the annotations of a local function are stored is unspecified.

An annotation without `@Target` is applicable wherever the table does not say otherwise. An annotation that is applicable only to `TYPE_USE` cannot be used, because annotations on types are not part of Garlic.

1. An annotation on a property is stored as follows:
   1. If the property has a backing field or is a constant, on the field, if `FIELD` is permitted.
   2. If the property is declared in a primary constructor, also on the parameter, if `PARAMETER` is permitted.
   3. If the property has no backing field and is not a constant, on the getter, if `METHOD` is permitted.
   4. If none of these applies, it is a compile-time error.
2. To annotate only an accessor, the annotation is written before `get` or `set` ([7.6.1](07-declarations.md#761-backing-fields-and-accessors)): `val x: Int = 1` followed by `@A get`. An annotation on an accessor that has no method ([8.4.4](#844-properties)), such as `@A private set` without a body, is a compile-time error.
3. The methods that `@JvmOverloads` generates have the annotations of the function and of the parameters that they keep. The constructor without parameters of rule 4 of [8.4.3](#843-functions-and-constructors) has the annotations of the primary constructor. The parameters of `copy` of a data class have the annotations that the parameters of the primary constructor have. The methods that an override has in addition ([8.4.3](#843-functions-and-constructors)) have the annotations of the override and of its parameters. Independently of this, `@Nullable` is placed by [8.4.8](#848-nullness-in-class-files) on all these methods, according to their own signatures.
4. An implementation SHOULD warn about an annotation on a file that has no file class, because it is not stored.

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
| parameter of an override of a Java method without annotations | nullable or non-null, as declared | the same. For a supertype `Consumer<String?>`, `String` is permitted too |
| return type `String` of an abstract function, implemented by an inherited Java method without annotations | accepted | compile-time error: the class must override the method |
| class of the top-level declarations of `util.kt` or `util.gar` | `UtilKt` | `UtilGarlic` |
| a member with the JVM name and parameter types of an inherited method, but another return type, such as a property `` `class` `` | permitted | compile-time error |
| inheriting a function `getSize()` with an implementation and a property `size` from different supertypes | not always reported | compile-time error |
| annotation on a property, without a use-site target | on the parameter, the property, or the field. On the property, it is stored on a synthetic method | on the parameter and the field, or on the getter if there is no field |
| nullness in class files | annotations of JetBrains | `@NullMarked` and `@Nullable` of JSpecify, also on type arguments and elements |
| wildcards in bounds of type parameters, and inside the type arguments of supertypes, such as `T : Source<String>` | always written, also for final classes and inside invariant type arguments: `T extends Source<? extends String>` | as in parameters: `T extends Source<String>` |
| wildcards inside an invariant type argument of a type argument for an `in` parameter, in a return type, such as `Sink<Cell<Source<Animal>>>` | written: `Sink<Cell<Source<? extends Animal>>>` | not written: `Sink<Cell<Source<Animal>>>` |
| `Nothing` as a type argument for an `out` or invariant parameter | the raw type `Source` | `Source<Void>` |
| `BigInt` as a type argument for an `out` parameter | `? extends BigInteger` | `BigInteger` |
| `null` from Java for a call of the type `Int` whose value is not used, or is used as an `Any` | not detected | the call panics |
| `null` from Java for a getter of the type `Unit` | the value is `null` | the value is `Unit` |
| `null` as an argument of an anonymous function | not checked | checked, as for a lambda |
| annotation on a `private` accessor without a body | accepted, and not stored | compile-time error |
| nullness annotations on declarations | accepted | compile-time error |
| annotations for Java | `@JvmName`, `@JvmOverloads`, `@JvmField`, `@JvmStatic`, `@Throws`, and others | `@JvmName` and `@JvmOverloads` |
| `wait` and `notify` | through a cast to `java.lang.Object` | not available |
| `valueOf` of a Java enum class | throws an exception for an unknown name | returns `null` |
