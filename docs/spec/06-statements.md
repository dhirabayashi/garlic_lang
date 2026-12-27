# 6. Statements and control flow

This chapter specifies the execution of statements: local declarations, expression statements, assignments, and loops. The syntax of statements is specified in [2.6](02-syntax.md#26-statements-and-expressions).

The following related topics are specified elsewhere: the arithmetic of compound assignment ([4.5.5](04-conversions.md#455-increment-decrement-and-compound-assignment)), `if`, `when`, and jump expressions (chapter [5](05-expressions.md)), properties, functions, classes, and the scope of names that are not local (chapter 7), the members of Java types (chapter 8), and postfix `?`, the `else` clause, and panics (chapter 9).

## 6.1 Execution

### 6.1.1 Blocks

The statements of a block are executed in the order in which they are written. Like an expression ([5.1.1](05-expressions.md#511-order-of-evaluation)), a statement completes normally or abruptly. If it completes abruptly, the statements after it are not executed, and the block completes abruptly for the same reason. A jump ends every block between it and its target. The target, a loop or a function, then continues as specified for the jump ([5.13](05-expressions.md#513-jump-expressions), [6.5.3](#653-break-and-continue)).

The value of a block is specified in [5.1.2](05-expressions.md#512-the-value-of-a-block).

### 6.1.2 Reachability

The compiler determines which points of a program can be *reached*. The following rules apply, whatever the values of expressions are at run time:

1. The point after an expression of type `Nothing` cannot be reached.
2. The point after an `if` with an `else` branch, or after a `when` that is exhaustive ([5.12.2](05-expressions.md#5122-exhaustiveness)), can be reached only if the end of at least one branch can be reached.
3. If the condition of a `while` or `do`-`while` is the literal `true`, possibly in parentheses, the point after the loop can be reached only by a `break` that ends this loop.
4. The point after any other `while` or `do`-`while` can be reached if the point after its condition, or a `break` that ends this loop, can be reached. The condition of a `do`-`while` can be reached only if the end of the body, or a `continue` of this loop, can be reached.
5. The point after a `for` can be reached if the point after the expression that follows `in` can be reached, because there may be no elements.
6. An operand or argument that is evaluated only under some condition, such as the right operand of `?:`, `&&`, and `||`, the arguments of a safe call, the right side of an assignment through a safe call ([6.4.3](#643-assignment-through-)), and the block of an `else` clause, does not affect whether the point after the whole expression can be reached: in `x ?: return` and `a?.x = panic("...")`, that point can be reached.
7. In all other cases, a point can be reached if the point before it can be reached.

No other conditions are evaluated at compile time. In particular, a constant and an expression such as `1 < 2` are not treated as `true`.

A statement that cannot be reached is permitted, and an implementation SHOULD warn about it.

If a function with a block body has a return type other than `Unit`, it is a compile-time error if the end of the body can be reached. The same applies to an anonymous function and a getter. If the return type is `Unit`, the function returns when the end is reached.

```kotlin
fun find(xs: Array<Int>, x: Int): Int {
    for (i, a) in xs.withIndex() {
        if a == x { return i }
    }
}                                   // error: the end can be reached

fun nextPrime(n: Int): Int {
    var k = n
    while true {
        k++
        if isPrime(k) { return k }
    }
}                                   // OK: the end cannot be reached
```

## 6.2 Local declarations

### 6.2.1 Local variables

`val` declares a variable that can be assigned at most once. `var` declares a variable that can be assigned any number of times.

1. If the declaration has an initializer, it is evaluated, and its value is assigned to the variable. If the type is omitted, it is the type of the initializer ([3.14](03-types.md#314-omitted-types-in-declarations)).
2. If it has no initializer, the type MUST be written, and the variable has no value until it is assigned ([6.2.3](#623-definite-assignment)).
3. A destructuring declaration, and a declaration in the initializer of an `if`, MUST have an initializer.

Which modifiers are permitted on local declarations is specified in chapter 7, together with local functions and classes.

An implementation SHOULD warn about a local variable whose value is never used, and about a `var` that is never assigned after it has been given its first value.

### 6.2.2 Scope

The scope ([7.2.1](07-declarations.md#721-scopes)) of a local declaration, that is, the part of the program in which its name can be used to denote it, is as follows:

| Declared in or as | Scope |
| --- | --- |
| a statement of a block | the rest of the block after the declaration. A local function or class can also be used in its own body |
| the initializer of an `if` | the condition, and all the branches. These include a following `else if`, with its initializer and condition |
| the subject of a `when` | the entries |
| the variable of a `for` | the body of the loop |
| a parameter of a function or lambda | the body, and, for a function, the default values of the parameters after it |

In addition, the scope of a variable declared directly in the body of a `do`-`while` includes the condition of the loop.

A variable cannot be used in its own initializer: in `val x = x + 1`, the second `x` denotes a variable of an outer scope, if there is one.

Two variables with the same name MUST NOT be declared in the same block. The same applies to the entries of one destructuring declaration and to the parameters of one function or lambda. The token `_` ([1.7](01-lexical-structure.md#17-operators-and-punctuation)) does not declare anything, and can occur any number of times. The quoted identifier `` `_` `` is an ordinary name ([1.4](01-lexical-structure.md#14-identifiers)), and declares a variable.

A declaration in an inner scope can have the name of a declaration in an outer one, including that of a parameter. It then *hides* the outer one. An implementation SHOULD warn if a local variable hides another local variable or a parameter.

```kotlin
val x = 1
val x = 2              // error: x is already declared in this block
if c {
    val x = 3          // OK, with a warning: hides the outer x
}
```

### 6.2.3 Definite assignment

A local variable can be read only at a point where it is *definitely assigned*, that is, if it has been assigned on every path that leads there. Otherwise it is a compile-time error. A `val` can be assigned only at a point where it is *definitely unassigned*, that is, if it has not been assigned on any path that leads there.

1. The paths are determined by the rules in [6.1.2](#612-reachability). Paths that cannot be reached do not count.
2. An assignment in the body of a loop is on a path that leads to the beginning of the body again, unless the loop is always left after it. A `val` declared outside a loop can therefore usually not be assigned in the loop.
3. A lambda, local function, or local class can read a variable of an enclosing scope only if the variable is definitely assigned at the point where the lambda, function, or class is written. Assigning such a variable is subject to rule 4: after `var x: Int`, the lambda `{ x = 1 }` is permitted.
4. An assignment in a lambda, local function, or local class does not make a variable definitely assigned outside it, even if the lambda is passed to an `inline` function. Assigning a `val` that is declared outside is a compile-time error there. Use the value of the call instead, as in `val x = run { ... }`.

```kotlin
val s: String
if n > 0 {
    s = "positive"
} else if n < 0 {
    s = "negative"
} else {
    return
}
println(s)             // OK
s = "x"                // error: s has already been assigned

val t: Int
while next() { t = 1 } // error: t may already have been assigned
println(t)             // error: t may not have been assigned
```

### 6.2.4 Destructuring

A destructuring declaration `val (x1, …, xn) = e` declares several variables. `e` is evaluated once. Then, from left to right, each `xi` is initialized with the value of `v.componenti()`, where `v` is the value of `e`: `x1` with `v.component1()`, `x2` with `v.component2()`, and so on. `var` declares variables that can be assigned later.

1. `componenti` MUST be a member or an extension that is declared with `operator` and has no parameters. It is selected as specified in [5.5](05-expressions.md#55-calls). A data class has such a function for each property of its primary constructor (chapter 7).
2. For an entry `_`, the function is not called. The type of `e` need not have it.
3. If an entry has a type, the value of `componenti()` MUST be assignable to it. Otherwise the type of the variable is the return type of `componenti()`.
4. The entries are assigned by position. Their names have no meaning. The value can have more components than there are entries.

The same rules apply to a destructuring `for` variable, where `v` is the element, and to a destructuring parameter of a lambda, where `v` is the argument. They are destructured at the beginning of each iteration or call, before the body is executed. If a destructuring parameter has a type after the parentheses, it is the type of the parameter as a whole.

```kotlin
val (q, r) = divmod(17, 5)
val (_, name: String?) = row
for (key, value) in count { ... }
pairs.map { (a, b) -> a + b }
```

There is no destructuring assignment to existing variables. `(a, b) = e` is a syntax error.

## 6.3 Expression statements

### 6.3.1 Permitted expressions

An expression is an *expression statement* if it is used as a statement and its value is not used. This is the case for an expression in a `StatementList`, or as the body of a `when` entry, unless it determines the value of a block or `when` whose value is used ([5.1.2](05-expressions.md#512-the-value-of-a-block), [5.11](05-expressions.md#511-if-expressions)). The last expression of a lambda body for which the return type `Unit` is expected is therefore also an expression statement.

An expression statement MUST be one of the following. Otherwise it is a compile-time error, because the statement would have no effect, which is usually a mistake:

1. a call `f(...)`, `e.f(...)`, or `e?.f(...)`, including a constructor call, a call of a function value, and an infix call. The functions that chapter [4](04-conversions.md) defines for the numeric types, `Char`, and `Boolean`, such as `and`, `shl`, `inv()`, and `toInt32()`, are not permitted, whether they are called as infix functions or with `.`
2. `++` or `--`, as a prefix or postfix operator
3. an `if` or `when`. The last expressions of its branches are then expression statements themselves
4. `e?`, and `e else { ... }` ([9.1](09-error-handling.md#91-operators-on-result)). The last expression of the block of the `else` clause is then an expression statement as well
5. `a ?: b`, if `b` is itself permitted as an expression statement, as in `user ?: return`
6. a jump expression ([5.13](05-expressions.md#513-jump-expressions)), and the expression `Unit`
7. a permitted expression in parentheses

Other expressions, such as `+`, `==`, `&&`, `a[i]`, and property accesses, are not permitted, even if they call a function defined by the program, and whatever their type is. Write `if c { f() }` instead of `c && f()`.

```kotlin
println("a")             // OK
count[w]++               // OK
x + 1                    // error
"done"                   // error
user.name                // error: the property has no effect
{ println("a") }         // error: a lambda that is not called
x == 1                   // error: probably x = 1 was intended
when n {
    0 -> println("zero")
    else -> Unit         // OK
}
fun one(): Int { 1 }     // errors: the value of 1 is not used, and there is no return
```

### 6.3.2 Unused results

The value of a permitted expression statement is discarded. This needs no special syntax: `set.add(x)` is a statement, although it returns a `Boolean`.

There is one exception. If the type of an expression statement is a `Result` type ([3.7](03-types.md#37-result)), or the nullable form of one, it is a compile-time error, because an error would be ignored without notice. The same applies if the left operand of a `?:` that is an expression statement has such a type. An error can be ignored explicitly with an empty `else` clause:

```kotlin
save(data)               // error: save returns a Result
save(data)?              // OK: propagates the error
save(data) else { report(it) }   // OK: handles the error
save(data) else { }      // OK: ignores the error
files.forEach { delete(it) }     // error: the lambda discards a Result
```

When `e else { ... }` is an expression statement, the block need not give a value of the success type.

## 6.4 Assignment

### 6.4.1 Targets

The target of an assignment, and the operand of `++` and `--`, MUST be one of the following. Parentheses around it have no effect.

1. **A local variable.** A `var`, or a `val` that is definitely unassigned ([6.2.3](#623-definite-assignment)). Parameters, and the variables of a `for` or of the subject of a `when`, cannot be assigned.
2. **A property** `x`, `e.x`, or `e?.x`. It MUST be a `var` whose setter is visible. The assignment calls the setter, if there is one. The initialization of a `val` property in a class is specified in chapter 7, and the assignment of Java fields and synthetic properties in [8.2](08-java-interop.md#82-java-members-in-garlic).
3. **An index expression** `a[i1, …, in]`:
   - if `a` is an array: the element with the index `i1`
   - if the type of `a` is a mutable map type of the standard library: the value for the key `i1`. The key is added if it is missing. Plain assignment does not require that the value type has a zero value
   - if `a` is a `String`: a compile-time error, because strings are immutable
   - otherwise: the assignment calls `a.set(i1, …, in, v)`, where `v` is the new value. `set` MUST be a member or an extension that is declared with `operator`, and its return value is ignored. It is selected as for the call `a.set(i1, …, in, e)`, with the right side `e` as the last argument ([5.5](05-expressions.md#55-calls)). The expected type of `e` is therefore the type of that parameter of the selected `set`

As for reading ([5.4.5](05-expressions.md#545-index-expressions)), arrays and maps take exactly one index, with the expected type `Int` and the key type, respectively.

The type of a target is its declared type, and not the type given by a smart cast: after `var s: String? = "a"`, the assignment `s = null` is permitted. For an array, it is the element type, and for a map, the value type. Other index expressions have no type as a target. Their `set` is selected as described above. If the target is accessed through a projected type, the rules in [3.8.3](03-types.md#383-projections) apply.

### 6.4.2 Simple assignment

In `t = e`, the expected type of `e` is the type of `t`, and `e` MUST be assignable to it ([5.1.3](05-expressions.md#513-expected-types)). It is executed as follows:

1. The parts of the target are evaluated from left to right: the expression before `.` or `[`, and then the indices.
2. `e` is evaluated.
3. The value is stored. For an array, the index is checked only now.

If step 1 or 2 completes abruptly, nothing is stored. If the setter or `set` itself completes abruptly, the effects that it has already had are not undone.

```kotlin
xs[i] = next()         // next() is called even if i is out of range, and then the assignment panics
```

### 6.4.3 Assignment through `?.`

The meaning of `a?.x = e` depends on the type of `a`, as in [5.4.2](05-expressions.md#542-):

- If it is a safe call, `a` is evaluated once. If it is `null`, `e` is not evaluated, and nothing is assigned. Otherwise the statement is the same as `a.x = e`.
- If `a` is of a `Result` type, the statement is the same as `(a?).x = e`: an error is propagated before `e` is evaluated.

The other rules of [5.4.2](05-expressions.md#542-) apply unchanged. In `a?.b.x = e` and `a?.b[i] = e`, where `a` is nullable, the part `a?.b` is nullable. The assignment is therefore a compile-time error, unless `x` is an extension property, or `set` an extension, that accepts a nullable receiver ([5.4.1](05-expressions.md#541-)).

### 6.4.4 Compound assignment

`t op= e` always means `t = t op e`, except that the parts of `t` are evaluated only once. `op` is `+`, `-`, `*`, `/`, `%`, `&+`, `&-`, or `&*`. Unlike in Kotlin, there are no functions such as `plusAssign`, so `t` MUST be assignable, and `+=` never modifies an object in place. Use a method for that, as in `xs.add(x)`.

It is executed as follows:

1. The parts of the target are evaluated from left to right.
2. The current value of the target is read. For an array, the index is checked. For a map, a missing key gives the zero value, and it is a compile-time error if the value type has none. For other index expressions, `get` is called, and in step 5 `set` is called with the result. `set` is selected as for an argument of the type of that result.
3. `e` is evaluated.
4. `op` is applied to the two values, as specified in chapter [4](04-conversions.md) or in [5.7](05-expressions.md#57-operators).
5. The result is stored.

If one of steps 1 to 4 completes abruptly, nothing is stored. The type of `t op e` MUST be assignable to the type of `t`. There is no expected type for `e`, as for the right operand of `op`.

```kotlin
count[w] += 1          // count and w are evaluated once. A missing key counts as 0
text += 'a'            // String concatenation
x += f()               // x is read before f() is called
var v: Vec = ...
v += w                 // v = v.plus(w)
```

`t++` and `t--` follow the same steps, without step 3 ([5.7.3](05-expressions.md#573-increment-and-decrement)).

Compound assignment to a target `a?.x`, where `?.` is a safe call, is a compile-time error, as it is for `++`. A safe call elsewhere in the target, as in `xs[a?.i ?: 0] += 1`, is not affected. If `a` is of a `Result` type, `a?.x += 1` is permitted, and means `(a?).x += 1`.

## 6.5 Loops

### 6.5.1 `for`

In `for x in e { ... }`, `e` is evaluated once, before the first iteration. The body is then executed once for each element of its value, in order, with `x` denoting the element. How the elements are determined depends on the static type of `e`:

1. If it is an array type, the elements are those with the indices from 0 to the size minus 1. Each is read at the beginning of its iteration, so changes that the body makes to later elements are visible.
2. If it is `String`, they are the code units, as `Char` values.
3. Otherwise, the loop uses an *iterator*. `e.iterator()` is called once, with the result `iter`. Before each iteration, `iter.hasNext()` is called. If it returns `true`, the element is the result of `iter.next()`, and otherwise the loop ends. All three functions MUST be members or extensions that are declared with `operator`, without parameters, and `hasNext` MUST return `Boolean`.

The ranges and the collections of the standard library have an `iterator()`, as have the subtypes of `java.lang.Iterable`, whose functions count as declared with `operator` ([8.2.3](08-java-interop.md#823-methods-and-constructors)). The elements of a map are its entries, which can be destructured into key and value. What happens if a collection is modified during the loop is specified for each collection.

The type of `e` MUST NOT be nullable, unless an applicable `iterator()` accepts a nullable receiver.

**The variable.** `x` is a new `val` in each iteration, so a lambda in the body captures the value of its own iteration. If it has a type, the element MUST be assignable to that type. Otherwise its type is that of the element. If it is `_`, the element is determined, but not bound to a name.

**Ranges.** The bounds of a range are evaluated only once, because `e` is evaluated only once. A loop over a range MUST end after its last element, even if that is the largest value of the type.

**Objects.** A loop over an array, a `String`, or a range written directly after `in`, such as `0 ..< n`, SHOULD be compiled without creating a range or iterator object, and without boxing. The same applies to `for (i, a) in e.withIndex()` if `e` is an array or a `List`. This does not change the behavior of the loop: for a `List`, the compiled loop MUST behave as the iterator does, including when the list is modified during the loop.

```kotlin
for i in 0 ..< xs.size { ... }        // xs.size is evaluated once
for c in "abc" { ... }                // c: Char
for (word, n) in count { ... }        // count: Map<String, Int>
for _ in 0 ..< 3 { println("hi") }
for i in 0 ..< n { i += 1 }           // error: i is a val
for i in 10 { ... }                   // error: an Int has no iterator()
```

### 6.5.2 `while` and `do`-`while`

In `while c { ... }`, the condition `c` is evaluated. If it is `true`, the body is executed, and the loop starts again. If it is `false`, the loop ends.

In `do { ... } while c`, the body is executed, and then `c` is evaluated. If it is `true`, the loop starts again, and otherwise it ends.

The condition MUST be of type `Boolean`. Variables that are declared directly in the body of a `do`-`while` can be used in its condition ([6.2.2](#622-scope)), if they are definitely assigned there. A `continue` that skips the declaration is a path to the condition.

```kotlin
do {
    val line = readLine()
    process(line)
} while line != ""
```

### 6.5.3 `break` and `continue`

A `break` or `continue` refers to one loop, its *target*:

1. Without a label, the target is the innermost loop whose body contains the jump.
2. With a label, as in `break@outer`, it is the innermost loop with that label whose body contains the jump. A label of anything other than a loop does not count.
3. If there is no such loop, it is a compile-time error. A jump in the header of a loop, that is, in its condition or after its `in`, can only refer to a loop outside.

Jumps out of lambdas and functions are restricted by [5.13](05-expressions.md#513-jump-expressions). An implementation SHOULD warn if a label hides the same label of an enclosing loop.

`break` ends the target. `continue` ends the current iteration of the target: a `for` continues with the next element, and a `while` or `do`-`while` with the evaluation of its condition. Loops inside the target that contain the jump are ended as well.

```kotlin
outer@ for i in 0 ..< n {
    for j in 0 ..< m {
        if a[i][j] == 0 { continue@outer }    // the next i
        if a[i][j] < 0 { break@outer }        // ends both loops
    }
}
```

## 6.6 Differences from Kotlin (informative)

| Topic | Kotlin | Garlic |
| --- | --- | --- |
| statement whose value is not used, such as `x + 1` | warning | compile-time error |
| discarded `Result` | not checked by default. Kotlin 2.3 has an experimental checker that warns | compile-time error |
| `+=` | `plusAssign` or `plus` and assignment. If both are possible, the call is ambiguous | always `plus` and assignment |
| `m[key] += 1` on a map with values of a non-null type | always a compile-time error, because `m[key]` is nullable | permitted. A missing key starts from the zero value |
| assigning an outer `val` in a lambda, as in `run { x = 1 }` | permitted for functions with a suitable contract | compile-time error |
