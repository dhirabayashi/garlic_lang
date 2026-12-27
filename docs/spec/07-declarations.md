# 7. Declarations

This chapter specifies packages, imports, the scope and visibility of declarations, and the declarations of functions, properties, and classes. The syntax of declarations is specified in [2.2](02-syntax.md#22-source-files) to [2.4](02-syntax.md#24-declarations).

The following related topics are specified elsewhere: types, generics, and variance (chapter [3](03-types.md)), calls, overload resolution, and operators (chapter [5](05-expressions.md)), local variables and their scope (chapter [6](06-statements.md)), how Java sees Garlic declarations, and how Garlic sees Java declarations (chapter 8), `main` and tests (chapter [10](10-program-execution.md)).

The following constructs are not yet part of the language, as listed in [2.9](02-syntax.md#29-constructs-not-in-the-grammar-informative): **[Open]** object declarations and companion objects, inner classes, delegation, type aliases, `lateinit`, the backing field `field`, `final`, `noinline`, `crossinline`, `tailrec`, annotation classes, value classes, and `fun interface`. This chapter specifies the language without them.

## 7.1 Modules, packages, and files

### 7.1.1 Modules

A *module* is a set of source files that are compiled together, such as the main source set of a Gradle project, or the files given to one invocation of the compiler. `internal` visibility ([7.3](#73-visibility)) and the stability of properties for smart casts ([5.10.2](05-expressions.md#5102-stable-values)) depend on modules.

**[Open]** How modules correspond to directories, build tools, and files with other extensions is not yet decided.

### 7.1.2 Packages

A source file with the header `package a.b` belongs to the package `a.b`. A file without a header belongs to the *default package*, which has no name. The top-level declarations of all the files of a package, in all modules, are members of that package.

**[Open]** Whether the package of a file must correspond to its directory is not yet decided. A conforming implementation does not require it until this is decided.

The declarations of the default package cannot be imported by a file of another package.

### 7.1.3 Top-level declarations

A source file contains top-level classes, interfaces, functions, properties, and tests. Statements at the top level are a compile-time error ([2.2](02-syntax.md#22-source-files)).

Classes are compiled to JVM classes whose names are formed from the package and the class name. Top-level functions and properties are compiled to static members of a class that is generated for each source file. The names of these classes, as seen from Java, are specified in [8.4.1](08-java-interop.md#841-file-classes).

## 7.2 Scope and name resolution

### 7.2.1 Scopes

A declaration can be referred to by its simple name in its *scope*:

| Declaration | Scope |
| --- | --- |
| top-level declaration | every file of its package, and the files that import it |
| member of a class or interface | the body of the class, of its subclasses, and of extensions with it as the receiver type |
| type parameter | the declaration that declares it, including its bounds and the parameters, but not including the name of the declaration. For a class, this does not include its nested classes ([3.5](03-types.md#35-class-and-interface-types)) |
| parameter of a function or constructor | its body, and the default values of the later parameters. For a primary constructor: the arguments of the superclass in the supertype list, the property initializers, and the `init` blocks of the class |
| local declaration | as specified in [6.2.2](06-statements.md#622-scope) |

Visibility ([7.3](#73-visibility)) can further restrict where a declaration can be used.

### 7.2.2 Resolving names

The search for an expression name and a type name proceeds through the following levels. The first level that contains a declaration with that name is used. For the function of a call, the levels are those of [5.5.2](05-expressions.md#552-candidates) instead, and the first level with an applicable candidate is used:

1. the enclosing scopes, from the innermost outward. For a scope that introduces a receiver, these include the members of the receiver. For a class body, they also include the nested classes of the class and of its supertypes, and the declarations that are accessed through the name of the class ([5.4.1](05-expressions.md#541-))
2. explicit imports
3. the top-level declarations of the same package
4. imports with `*`
5. the default imports ([7.2.4](#724-default-imports))

The details for variables and for calls are specified in [5.2.1](05-expressions.md#521-simple-names) and [5.5.2](05-expressions.md#552-candidates). If the level that is used contains several types with the name, or several variables, it is a compile-time error. Functions with the same name are overloads, and are resolved as specified in [5.5](05-expressions.md#55-calls).

A qualified name `a.b.c` in an expression is resolved from the left. If `a` can be found as a variable, it denotes the variable. Otherwise, if it can be found as a type, it denotes the type. Otherwise it is the beginning of a package name. Each further identifier then denotes a member of what precedes it. If the first interpretation does not lead to a valid name, the others are not tried: if a local variable `java` exists, the expression `java.util.Collections.emptyList()` is a compile-time error. In a type, variables are not considered, as in Kotlin: `a` denotes a type if one can be found, and otherwise the beginning of a package name.

### 7.2.3 Imports

Imports apply only to the file in which they are written.

1. `import a.b.C` imports the declarations named `C`: a class, a top-level function or property of the package `a.b`, or, if `a.b` is a class, a member of `a.b` that is accessed through its name, such as a nested class, an enum entry, or a static member of a Java class. If there are several functions named `C`, all of them are imported.
2. `import a.b.*` imports all the declarations of the package or class `a.b` that are visible in the file. It does not import subpackages.
3. `import a.b.C as D` imports the declarations named `C` under the name `D`. The name `C` is not imported.

It is a compile-time error if an import does not denote any visible declaration, and if two explicit imports give the same name to different classes or properties. Several imports with `*` can provide the same name. It is an error only to use such a name, unless it is resolved at a more specific level.

The *built-in type names* are the names of the types of chapter [3](03-types.md), such as `String` and `Byte`, and of the types that the standard library provides without an import, such as `List`, `Map`, and `Set`, as listed in the standard library specification. They cannot be redefined by importing a Java class. An explicit import of a Java class with such a name, such as `import java.util.List`, is a compile-time error; write `import java.util.List as JList`, or use the qualified name. An import with `*` does not import such classes. An implementation SHOULD warn if a declaration of the program has the name of a built-in type.

An implementation SHOULD warn about an import that is not used.

### 7.2.4 Default imports

Every file implicitly imports, at the lowest level:

1. the built-in types of chapter 3, and the names that the compiler provides for them, such as `Int.MAX_VALUE`
2. the standard library packages that the standard library specification lists as imported by default, which include functions such as `println` and `panic`
3. the classes of `java.lang`, except those whose names are those of built-in types. `java.lang.Integer` and `Math` can therefore be used without an import, and `Byte` always denotes the Garlic type

### 7.2.5 Conflicting declarations

Within one package, one class, or one block, the following are compile-time errors:

1. two classes or interfaces with the same name
2. two properties with the same name and the same receiver type, or none
3. two functions with the same name, the same receiver type or none, and the same parameter types. Parameter names, default values, and return types are not taken into account
4. two declarations of any kind that have the same JVM signature after erasure ([3.11](03-types.md#311-erasure-and-runtime-types)), such as `fun f(xs: List<Int>)` and `fun f(xs: List<String>)`, or `fun A.f()` and `fun f(a: A)`. The JVM names of functions and accessors are specified in [8.4](08-java-interop.md#84-garlic-declarations-in-java). They can differ from the names in Garlic. Conflicts with inherited members are specified in [8.4.6](08-java-interop.md#846-conflicts-between-jvm-methods)

A function can have the same name as a property or a class. `Int` and `Int32` are different parameter types, and so are `Int` and `Int?`.

## 7.3 Visibility

Every declaration that is not local has one of four visibilities. A declaration without a visibility modifier is `public`, except for overriding members ([7.7.5](#775-overriding)).

| Modifier | Top-level declaration | Member of a class |
| --- | --- | --- |
| `public` | visible everywhere | visible wherever the class is visible |
| `internal` | visible in its module | visible in its module, wherever the class is visible |
| `protected` | not permitted | visible in the class and its subclasses |
| `private` | visible in its file | visible in the class, including its nested classes and the bodies of its members |

Rules:

1. In a subclass `S`, a `protected` member of a class `P` can be accessed through `this`, `super`, or the simple name, and through an expression whose static type is `S` or a subtype of `S`. An access through an expression of type `P` is a compile-time error. `protected` members of Java classes are also visible in their Java package ([8.2.1](08-java-interop.md#821-access)).
2. The *effective visibility* of a declaration is the set of places where it can be used: where both it and every class that encloses it are visible. A declaration MUST NOT *expose* a type that is less visible than itself: wherever the declaration is effectively visible, the types in the signature of a function, the type of a property, the supertypes of a class, and the bounds of type parameters MUST be effectively visible too. Therefore the `public` function `f` of an `internal class A` can return an `internal` type, and a `public` function cannot return a `private` class, and a `protected` member of a `public` class cannot use an `internal` type.
3. The setter of a property can be less visible than the property, as in `private set`. It MUST NOT be more visible. A getter has the visibility of the property.
4. A constructor can have its own visibility, as in `class Id private constructor(val n: Int)`.
5. Interface members can be `public` or `private`. A `private` member of an interface MUST have a body. A local declaration has no visibility modifier.

A member that is not visible is not a candidate ([5.5.3](05-expressions.md#553-applicable-candidates)): an applicable candidate at a later level can then be called.

## 7.4 Modifiers

The modifiers in [2.3](02-syntax.md#23-annotations-and-modifiers) are permitted on the following declarations. A modifier MUST NOT appear more than once, and at most one visibility modifier is permitted. Any other use is a compile-time error.

| Modifier | Permitted on |
| --- | --- |
| `public`, `internal`, `private` | top-level declarations, members, constructors, setters |
| `protected` | members of classes, constructors, setters |
| `open` | classes, and members of classes and interfaces |
| `abstract` | classes, and members of abstract, sealed, and enum classes and of interfaces |
| `sealed` | classes and interfaces that are not local |
| `data` | classes |
| `enum` | classes that are not local |
| `override` | members |
| `const` | top-level `val` properties |
| `inline` | functions that are not local, not abstract, not open, and not overriding, and properties without a backing field ([7.6.1](#761-backing-fields-and-accessors)) |
| `infix`, `operator` | functions that are members or extensions, including local extension functions |

The following combinations are compile-time errors: `abstract` with `private` or with a body, `open` with `private`, `data` with `open`, `abstract`, `sealed`, or `enum`, and `enum` with `open`, `abstract`, or `sealed`. An implementation SHOULD warn about modifiers that have no effect, such as `open` on a member of a final class, `open` or `abstract` on a member of an interface, and `open` together with `abstract`.

Local declarations permit only annotations and the following modifiers: `infix` and `operator` on local extension functions, and `data`, `open`, and `abstract` on local classes. A local class cannot be an interface.

## 7.5 Functions

### 7.5.1 Parameters and bodies

1. The parameters of a function MUST have different names, and their types MUST be written. At most one parameter can be `vararg` ([5.5.1](05-expressions.md#551-arguments-and-parameters)).
2. A default value is an expression that is evaluated for each call that omits the parameter. It can use the earlier parameters and the receivers of the function.
3. The return type is determined as specified in [3.14](03-types.md#314-omitted-types-in-declarations). If it is not `Unit`, a block body MUST NOT be able to reach its end ([6.1.2](06-statements.md#612-reachability)).
4. A function without a body is permitted only as an abstract member of a class, or as a member of an interface. Every other function MUST have a body.

### 7.5.2 Extension functions

A function declared as `fun R.f(...)` is an *extension function* with the receiver type `R`. In its body, `this` denotes the receiver, and the members of `R` can be used by their simple names, subject to their visibility at the place of the extension: an extension declared outside `R` cannot use the `private` and `protected` members of `R`, and one declared in the body of `R` can use them.

An extension does not change `R`. It is selected statically, by the static type of the receiver, and a member always takes precedence ([5.5.2](05-expressions.md#552-candidates)). An implementation SHOULD warn about an extension that can never be called because a member of `R` with the same signature hides it. If `R` is nullable, `this` can be `null`.

An extension declared in a class body has two receivers: the instance of the class, and the receiver of the extension. `this` denotes the receiver of the extension, and `this@C` the instance of the class `C`.

### 7.5.3 Local functions

A local function can be used after its declaration, and in its own body, so it can be recursive. It can use the variables of the enclosing scopes, subject to [6.2.3](06-statements.md#623-definite-assignment). Local functions in one block can be overloaded as specified in [7.2.5](#725-conflicting-declarations).

### 7.5.4 Operator functions

A function declared with `operator` MUST have one of the following names and signatures. The meaning of each operator is specified in [5.7](05-expressions.md#57-operators), [6.2.4](06-statements.md#624-destructuring), [6.4](06-statements.md#64-assignment), and [6.5.1](06-statements.md#651-for).

| Name | Parameters | Return type |
| --- | --- | --- |
| `unaryPlus`, `unaryMinus`, `not` | none | any |
| `plus`, `minus`, `times`, `div`, `rem`, `rangeTo`, `rangeUntil` | exactly one | any |
| `inc`, `dec` | none | a subtype of the receiver type |
| `contains` | exactly one | `Boolean` |
| `compareTo` | exactly one | `Int32` |
| `get` | at least one | any |
| `set` | at least two. The last is the new value | any. The value is ignored |
| `invoke` | any | any |
| `iterator` | none | any |
| `hasNext` | none | `Boolean` |
| `next` | none | any |
| `component1`, `component2`, … | none | any |

The parameters MUST NOT be `vararg` or have default values, except those of `invoke`.

Rules:

1. `plusAssign` and the other assignment operator functions of Kotlin are not operators in Garlic ([6.4.4](06-statements.md#644-compound-assignment)). Declaring them with `operator` is a compile-time error, so that code written for Kotlin does not silently change its meaning.
2. `equals` is not declared with `operator`. `==` uses `equals` of `Any`, which is overridden as usual.
3. Operators that cannot be defined by a program are listed in [5.7.1](05-expressions.md#571-operator-functions).

### 7.5.5 Infix functions

A function declared with `infix` MUST be a member or an extension, and have exactly one parameter, which is not `vararg` and has no default value ([5.5.5](05-expressions.md#555-infix-calls)). A local function declared with `infix` MUST be an extension.

### 7.5.6 Inline functions

The body of an `inline` function is expanded at each call, together with the lambda literals that are passed to its *inlined parameters*. A parameter is inlined if its type is a function type, with or without a receiver, that is not nullable. A parameter of a nullable function type, such as `(() -> Unit)?`, is not inlined. The expansion is part of the meaning of the program where [3.4.3](03-types.md#343-arrays-and-type-parameters) requires it, and determines where `return` in a lambda can leave a function ([5.13](05-expressions.md#513-jump-expressions)).

1. In the body, an inlined parameter can only be called, or passed directly as the argument for an inlined parameter of another `inline` function. Any other use, such as storing it, capturing it in a lambda that is not inlined, or passing it to a function that is not `inline`, is a compile-time error. **[Open]** A way to exclude a parameter from inlining, like Kotlin's `noinline`, is not yet decided.
2. A lambda passed to an inlined parameter is called in place, in the order in which the body calls it.
3. An `inline` function MUST NOT call itself, directly or through other `inline` functions.
4. The body of an `inline` function that is `public` MUST NOT use declarations that are `private` or `internal`, and that of an `internal` one MUST NOT use declarations that are `private`, because the body is copied into other files and modules.
5. A call of an `inline` function through a function value, such as a callable reference, is not expanded. Such a reference is permitted only if the function would be valid without `inline` for the type arguments of the reference: it MUST NOT have `reified` type parameters, and the rules of [3.4.3](03-types.md#343-arrays-and-type-parameters) for functions that are not `inline` MUST be satisfied.

A lambda passed to an inlined parameter MUST NOT cause boxing ([3.6](03-types.md#36-function-types)).

A property without a backing field can be declared `inline`. Its accessors are then expanded as `inline` functions, and the rules above apply to them. This permits, for example, an extension property of `Array<T>` that can be used for `Array<Int>` ([3.4.3](03-types.md#343-arrays-and-type-parameters)).

## 7.6 Properties

### 7.6.1 Backing fields and accessors

A property is a value that is read by a *getter* and, for `var`, assigned by a *setter*. A property either stores its value in a *backing field*, or computes it in its accessors:

1. A property *with a backing field* has accessors without bodies. They are generated: the getter returns the stored value, and the setter stores the new value. An accessor without a body can still have a visibility and annotations, as in `var count = 0` followed by `private set`.
2. A property *without a backing field* that is not abstract MUST have a getter with a body, and, if it is a `var`, a setter with a body. It MUST NOT have an initializer.

A `val` MUST NOT have a setter. An extension property has no backing field. An abstract property has no accessors with bodies and no initializer. A property of an interface is abstract, unless it has a getter with a body, in which case it has no backing field.

**[Open]** A property that has a backing field and an accessor with a body, which would use Kotlin's `field`, is not yet part of the language. It is a compile-time error.

```kotlin
var count = 0
    private set                            // a backing field; the setter is private
val isEmpty: Boolean get() = size == 0     // no backing field
val Int.isEven: Boolean
    get() = this % 2 == 0                  // an extension property
var celsius: Double
    get() = (fahrenheit - 32.0) / 1.8
    set(v) { fahrenheit = v * 1.8 + 32.0 } // no backing field: both accessors have bodies
```

The type of a property MUST be written, unless it is inferred from the initializer or from the expression body of the getter ([3.14](03-types.md#314-omitted-types-in-declarations)). The type of the setter parameter is the type of the property.

### 7.6.2 Top-level properties

A top-level property with a backing field MUST have an initializer.

The top-level properties of a file are initialized in the order in which they are written, when a top-level function or a top-level property other than a constant of the file is used for the first time at run time. A call of an `inline` function is not itself such a use, and neither is the use of an `inline` property, but what their bodies use is. A callable reference is not a use until it is called. Classes are separate JVM classes, and using them does not initialize the properties of the file. The order between files is unspecified. If an initializer panics, the use that caused the initialization panics, and every later use of such a function or property of the file panics too.

If a property is read before its initializer has completed, which is possible through a function call, or through cycles between files, the value read is the default value of its JVM type: `0`, `false`, or `null`, even for a non-null type. This is not the zero value of [3.9](03-types.md#39-zero-values): a `String` property can be `null`. An initializer that uses the property itself, or a later property of the same file, by its name is a compile-time error, unless that property is a constant ([7.6.3](#763-constants)). An implementation SHOULD warn if an initializer calls a function of the same file that uses a later property.

### 7.6.3 Constants

A top-level `val` declared with `const` is a *constant*. Its value is computed at compile time.

1. Its type MUST be `Byte`, `Short`, `Int32`, `Int`, `Float`, `Double`, `Boolean`, `Char`, or `String`, and it MUST NOT have accessors with bodies.
2. Its initializer MUST be a *constant expression*: a literal other than a `BigInt` literal; the name of a constant, including the names that the compiler provides for the built-in types, such as `Int.MAX_VALUE`; an operator of chapter [4](04-conversions.md), including the infix bit operations, applied to constant expressions; `==`, `!=`, `<`, `<=`, `>`, `>=`, `&&`, `||`, and `!` on constant expressions; `+` on constant `String` values; a string template whose template expressions are constant expressions; or a constant expression in parentheses.
Other functions, including the conversions such as `toInt32()`, are not constant expressions.
3. If computing the value would panic, for example because of an overflow or a division by zero, it is a compile-time error.
4. Because the value is computed at compile time, the name of a constant can be used in an initializer before the constant is declared, as in Kotlin. It is a compile-time error if a constant depends on itself, directly or through other constants.

Constants can be used as arguments of annotations. Their use in other modules is specified in [8.4.4](08-java-interop.md#844-properties).

```kotlin
const val MOD = 998_244_353
const val LIMIT = MOD * 2              // OK: Int
const val BAD = Int.MAX_VALUE + 1      // error: overflows
const val NAME = "garlic-${MOD}"       // OK
```

### 7.6.4 Member properties

The properties of a class, including those declared with `val` or `var` in the primary constructor, are initialized as part of the construction of an instance ([7.7.3](#773-initialization)).

A member property with a backing field, whether `val` or `var`, MUST be initialized: by an initializer, by a parameter of the primary constructor, or by an assignment in an `init` block or a constructor that is definitely executed, as specified in [7.7.3](#773-initialization). An abstract property is not initialized in the class that declares it.

## 7.7 Classes and interfaces

### 7.7.1 Kinds of classes

A class declaration declares one of the following:

| Declaration | Can have instances | Can have subclasses |
| --- | --- | --- |
| `class C` | yes | no: a class is *final* unless declared `open`, `abstract`, or `sealed` |
| `open class C` | yes | yes |
| `abstract class C` | no, except as part of an instance of a subclass | yes |
| `sealed class C` | no | only those declared as specified in [7.9](#79-sealed-classes-and-interfaces) |
| `data class C` | yes | no ([7.8](#78-data-classes)) |
| `enum class C` | only its entries | no ([7.10](#710-enum-classes)) |
| `interface I` | no | yes, by classes and interfaces |
| `sealed interface I` | no | as for a sealed class |

A class declared in a class or interface body is a *nested class*. It has no access to an instance of the enclosing class, or to its type parameters ([3.5](03-types.md#35-class-and-interface-types)), but can use its `private` members. Its name outside the enclosing class is `Outer.Nested`.

A *local class* is declared in a block. It can use the variables of the enclosing scopes, as a lambda can ([5.14.3](05-expressions.md#5143-captured-variables)).

### 7.7.2 Constructors

A class can have a *primary constructor*, written after its name, and any number of *secondary constructors*, declared with `constructor` in its body.

1. A parameter of the primary constructor declared with `val` or `var` also declares a property of the class, which is initialized with the argument. A parameter without `val` or `var` can be used only in the arguments of the superclass, the default values of the later parameters, the property initializers, and the `init` blocks ([7.2.1](#721-scopes)).
2. If the class has a primary constructor, each secondary constructor MUST call another constructor of the same class with `: this(...)`, directly or indirectly leading to the primary one.
3. If the class has no primary constructor, each secondary constructor calls a constructor of the superclass with `: super(...)`, or another secondary constructor with `: this(...)`. If neither is written, `: super()` is implied.
4. A class that declares no constructor at all has a primary constructor without parameters.
5. Calling a constructor of an abstract or sealed class, other than from the constructor of a subclass, is a compile-time error.
6. A cycle of `this(...)` calls is a compile-time error.

The constructors of a sealed class are `protected` unless they are declared `private`. Those of an enum class are always `private`. For these classes, declaring a constructor `public` or `internal` is a compile-time error, and so is `protected` for an enum class. Other constructors without a visibility modifier are `public`.

### 7.7.3 Initialization

When an instance of a class `C` is created by a constructor, the following happens in order:

1. The arguments of the constructor are evaluated by the caller ([5.1.1](05-expressions.md#511-order-of-evaluation)).
2. If the constructor is a secondary constructor, the constructor that it calls with `this(...)` or `super(...)` is executed, with its arguments evaluated first. For `this(...)`, that constructor performs all of the following steps, and the body of the secondary constructor is executed afterwards.
3. If the constructor is the primary constructor, the constructor of the superclass named in the supertype list is executed with its arguments. If there is no superclass, the constructor of `Any` is.
4. The property initializers and the `init` blocks of `C` are executed in the order in which they are written. The properties declared in the primary constructor are initialized first.
5. The body of the secondary constructor, if any, is executed.

The rules of definite assignment ([6.2.3](06-statements.md#623-definite-assignment)) apply to the properties of `C` with backing fields during steps 4 and 5, as if they were local variables declared before step 4. A property with a backing field, whether `val` or `var`, MUST be definitely assigned at the end of step 4 if the class has a primary constructor, and otherwise at the end of each secondary constructor that calls `super(...)`, and at each `return` that leaves such a constructor. A `val` property can be assigned only in these steps, and only through its simple name or `this`. Reading a property of `C` through its simple name or `this` before it is definitely assigned is a compile-time error.

A property can still be read before it is assigned at run time, through a function called during construction, such as an open function overridden in a subclass. The value read is then the default value of its JVM type, as in [7.6.2](#762-top-level-properties). An implementation SHOULD warn if a constructor, an `init` block, or a property initializer calls an open member of the class, or passes `this` to another function.

```kotlin
class Range(lo: Int, hi: Int) {
    val size: Int
    val empty = lo >= hi
    init {
        size = if empty { 0 } else { hi - lo }
    }
}
```

### 7.7.4 Supertypes

The supertype list of a class contains at most one class, its *superclass*, and any number of interfaces. The supertype list of an interface contains only interfaces.

1. If the class has a primary constructor, the superclass MUST be written with arguments, as in `: Base(x)`, which calls its constructor. Otherwise it is written without arguments, and the secondary constructors call it.
2. A class MUST NOT have a final class as its superclass, including the built-in types ([3.2.8](03-types.md#328-supertypes-of-the-built-in-types)), `Ok`, and `Err`. Enum classes cannot be superclasses either.
3. The same class or interface MUST NOT be written twice in the supertype list. It can be inherited more than once through different supertypes, as in `class D : B, C` where `B` and `C` both extend `A`, but only with the same type arguments: inheriting both `Comparable<Int>` and `Comparable<String>` is a compile-time error.
4. A class MUST NOT be its own supertype, directly or indirectly.
5. The supertypes of Java classes and interfaces are specified in [8.1.3](08-java-interop.md#813-nullness), and inheriting from them in [8.3](08-java-interop.md#83-inheriting-from-java-classes).

### 7.7.5 Overriding

A member of a supertype is *open* if it is a member of an interface that is not `private`, or is declared `open` or `abstract`, or is itself an override in a class that is not final. A member declared in a class body or interface with `override` *overrides* the members of the supertypes that it matches. Only members that are visible in the class can be matched: a member with the signature of a `private` member of a supertype is a new member, and needs no `override`.

1. A function matches a function with the same name, the same receiver type if it is an extension, the same number of parameters, and the same parameter types, after the type arguments of the supertype have been substituted. If one of them has type parameters, both MUST have the same number, with the same bounds, and the types are compared after replacing the type parameters of one by those of the other. For Java methods, [8.3.2](08-java-interop.md#832-overriding-java-methods) permits some differences in nullness. Its return type MUST be a subtype of each overridden return type.
2. A property matches a property with the same name, and the same receiver type if it is an extension. The type of a `val` that overrides a `val` MUST be a subtype of the overridden type. A `var` MAY override a `val`, and then, like a `var` that overrides a `var`, MUST have the same type. A `val` MUST NOT override a `var`.
3. `override` is required on a member that matches an open member of a supertype, and forbidden on a member that matches none. Matching a member that is not open is a compile-time error.
4. An override MUST NOT be less visible than the members that it overrides. Without a visibility modifier, it has their visibility. If they have different visibilities, the visibility MUST be written.
5. An overriding function MUST NOT declare default values. It uses those of the overridden functions. If it overrides several functions that declare a default value for the same parameter, it is a compile-time error. A `vararg` parameter MUST be `vararg` in the override as well.
6. If a class inherits more than one implementation of a member, for example from two interfaces, or from its superclass and an interface, it MUST override the member. An implementation that is overridden by another of them is not counted. It can call each implementation with `super<S>.m` ([5.2.2](05-expressions.md#522-this-and-super)).

A class that is not abstract or sealed MUST NOT have abstract members, declared or inherited, that are not overridden by members with an implementation. An enum class can have abstract members if every entry overrides them ([7.10](#710-enum-classes)).

Calls of an open member are dispatched at run time to the override in the class of the receiver. The functions `equals`, `hashCode`, and `toString` of `Any` ([3.2.5](03-types.md#325-any)) are open.

### 7.7.6 Interfaces

An interface has no constructors, no `init` blocks, and no properties with backing fields. Its functions without a body are abstract, and its functions with a body are open, unless they are `private`. `private` members are not open. Its properties are abstract, unless they have a getter with a body.

The default methods of Java interfaces are specified in [8.3.2](08-java-interop.md#832-overriding-java-methods), and the JVM representation of interface members with bodies in [8.4.2](08-java-interop.md#842-classes-and-interfaces).

## 7.8 Data classes

A class declared with `data` is a *data class*. Its primary constructor MUST have at least one parameter, every parameter MUST be declared with `val` or `var`, and no parameter can be `vararg`. These properties are the *components* of the class, in order.

A data class has the following members, in addition to those it declares. Each is generated unless the class declares a member with the same signature itself, except that `copy` and the `componentN` functions are always generated, and declaring them is a compile-time error.

| Member | Meaning |
| --- | --- |
| `equals(other: Any?)` | `true` if `other` is a `C`, and each component of `this` is equal to that of `other` by `equals` ([4.6.3](04-conversions.md#463-equals-and-compareto)) |
| `hashCode()` | a value that is equal for equal instances. The function that computes it is unspecified |
| `toString()` | `C(p1=v1, p2=v2)`, with the names of the components, and their values converted as in a template ([5.3](05-expressions.md#53-string-templates)) |
| `componentN()` | the value of the `N`-th component, as an `operator` function ([6.2.4](06-statements.md#624-destructuring)). It has the visibility of the property |
| `copy(p1 = …, …)` | a new instance, with the parameters of the primary constructor, each with the current value of the component as its default value. It has the visibility of the primary constructor |

Rules:

1. Properties declared in the body of a data class are not components, and do not take part in these members.
2. For a component of type `Float` or `Double`, `equals` treats NaN as equal to itself, and `-0.0` as different from `0.0`, as for boxed values. For a component of an array type, `equals` compares identity. An implementation SHOULD warn about a component of an array type.
3. A data class can have a superclass and interfaces. It MUST NOT be `open`, `abstract`, `sealed`, or `enum` ([7.4](#74-modifiers)).

```kotlin
data class Point(val x: Int, val y: Int)
val p = Point(1, 2)
println(p)                   // Point(x=1, y=2)
val q = p.copy(y = 5)        // Point(x=1, y=5)
val (x, y) = q
println(p == Point(1, 2))    // true
```

## 7.9 Sealed classes and interfaces

A sealed class is abstract. Its constructors are `protected` unless they are declared `private`.

Every direct subclass of a sealed class, and every direct subtype of a sealed interface, MUST be declared in the same package and the same module, as in Kotlin. It MUST NOT be a local class. It can be a nested class of the sealed type, as in `ConfigError.NotFound`. The subtypes of the direct subtypes are not restricted, unless they are sealed themselves.

The direct subtypes of a sealed type are used for the exhaustiveness of `when` ([5.12.2](05-expressions.md#5122-exhaustiveness)) and for smart casts ([5.10.3](05-expressions.md#5103-facts-from-conditions)). Java classes cannot be direct subtypes of a sealed type declared in Garlic.

## 7.10 Enum classes

An enum class declares a fixed set of instances, its *entries*. Each entry is created once, when the class is initialized, by calling the constructor of the class that the arguments written after the entry select ([5.5](05-expressions.md#55-calls)). An entry without arguments calls a constructor that can be called without arguments.

1. The constructors of an enum class are `private` ([7.7.2](#772-constructors)).
2. An entry is accessed as `C.ENTRY`, or by its simple name in the class body ([5.4.1](05-expressions.md#541-)). Its type is `C`.
3. Members of `C` can be `open` or `abstract`. An entry can have a class body, which can override the open and abstract members of `C`. An abstract member of `C` MUST be overridden in every entry. Classes nested in `C` are not affected by these rules.
4. An enum class can implement interfaces. It cannot have a superclass, and it cannot be the superclass of another class.
5. An enum class is a subtype of `Comparable<C>`. Entries are compared by their position. `equals` and `hashCode` compare identity. `equals`, `hashCode`, and `compareTo` cannot be overridden, and `C` cannot declare members named `name` or `ordinal`.

Every enum class `C` has the following members:

| Member | Meaning |
| --- | --- |
| `name: String` | the name of the entry, as written |
| `toString()` | `name`, unless it is overridden |
| `ordinal: Int` | the position of the entry, starting at 0, as an `Int` |
| `C.entries: List<C>` | all the entries, in the order in which they are written |
| `C.valueOf(name: String): C?` | the entry with the name, or `null` if there is none. Kotlin's `valueOf` throws an exception instead |

Enum classes are compiled to subclasses of `java.lang.Enum` ([8.4.2](08-java-interop.md#842-classes-and-interfaces)).

## 7.11 Annotations

An annotation applies a Java annotation type, or a built-in annotation of Garlic, to a declaration, a parameter, a type parameter, an enum entry, or a file ([2.3](02-syntax.md#23-annotations-and-modifiers)). **[Open]** Declaring annotation types in Garlic is not yet part of the language.

1. The name of an annotation is resolved as a type name ([7.2.2](#722-resolving-names)).
2. Its arguments MUST be constant expressions ([7.6.3](#763-constants)), class literals ([5.14.7](05-expressions.md#5147-class-literals)), enum entries, other annotations, or arrays of these. Another annotation is written without `@`, as in `@A(B(1))`, and an array as `arrayOf(...)`. Arguments can be named, by the names of the elements of the annotation type. As in Kotlin, an element named `value` whose type is an array can instead be given as any number of positional arguments of the element type: `@SuppressWarnings("unused")` gives the array with one element.
3. An annotation MUST NOT be applied more than once to the same declaration, unless its type is repeatable.

The annotations that have a meaning in Garlic itself, such as `@BufferedOutput` ([10.2](10-program-execution.md#102-buffered-output)), are specified in the chapters that use them. To which declarations an annotation can be applied, and how annotations are stored in class files, is specified in [8.4.10](08-java-interop.md#8410-annotations-in-class-files).

### 7.11.1 `@Suppress`

`@Suppress(vararg names: String)` is a built-in annotation, as in Kotlin. It turns off the warnings with the given names in the annotated declaration, including its body, or, as `@file:Suppress`, in the whole file. It does not affect compile-time errors, and it is not stored in class files.

The names of warnings are chosen by the implementation, which MUST document them. A name that the implementation does not know is ignored, and an implementation SHOULD warn about it.

```kotlin
@Suppress("unused")
private fun helper() { ... }
```

## 7.12 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| `import java.util.List` | permitted, and hides `kotlin.collections.List` | compile-time error. Write `as JList` |
| `operator fun plusAssign` | an operator | compile-time error |
| accessor with a body on a property with a backing field (`field`) | permitted | not yet decided |
| using an inlined lambda parameter other than by calling it | permitted with `noinline` | compile-time error |
| `inline` on an overriding function | permitted, with a warning | compile-time error |
| `Enum.valueOf` for an unknown name | throws an exception | returns `null` |
| `Enum.ordinal` | `Int` (32 bits) | `Int` (64 bits) |
| `object`, `companion object` | permitted | not yet decided |
