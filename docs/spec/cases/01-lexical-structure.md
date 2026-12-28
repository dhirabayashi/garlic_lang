# Cases for chapter 1: Lexical structure

These cases check the rules of [chapter 1](../01-lexical-structure.md) against ordinary code and against code that must be rejected. See [README.md](README.md) for the format.

## 1.1 Source text

### bom-at-start

Section: [1.1](../01-lexical-structure.md#11-source-text). The file begins with U+FEFF, which is ignored.

```kotlin
// (the file starts with U+FEFF)
fun main() { println("ok") }      // prints: ok
```

### bom-in-string

Section: [1.1](../01-lexical-structure.md#11-source-text). U+FEFF is permitted in a string literal, a character literal, and a comment, and nowhere else.

```kotlin
fun main() {
    val s = "a\uFEFFb"              // OK: an escape
    val t = "a<U+FEFF>b"                 // OK: U+FEFF written directly in a string
    // a comment with <U+FEFF> in it     (OK)
    val <U+FEFF>x = 1                    // error: U+FEFF outside a literal or comment
}
```

### line-terminators

Section: [1.1.1](../01-lexical-structure.md#111-line-terminators). LF, CR, and CR LF each end a line. A CR LF counts as one line terminator, so it inserts one semicolon.

```kotlin
// (the lines of this file end with CR LF)
fun main() {
    val a = 1
    val b = 2
    println(a + b)       // prints: 3
}
```

## 1.2 Tokens

### unicode-space

Section: [1.2](../01-lexical-structure.md#12-tokens). Only SPACE, TAB, FORM FEED, and line terminators are whitespace. U+00A0 (NO-BREAK SPACE) cannot begin a token.

```kotlin
fun main() {
    val a = 1           // OK
    val<U+00A0>b = 1     // error: U+00A0 cannot begin a token
}
```

### not-in-identifier

Section: [1.2](../01-lexical-structure.md#12-tokens), [1.7](../01-lexical-structure.md#17-operators-and-punctuation). `!in` and `!is` are tokens only if no letter_continue character follows.

```kotlin
fun main() {
    val inside = true
    val xs = listOf(1, 2)
    println(3 !in xs)       // prints: true
    println(!inside)        // prints: false
    val a: Any = 1
    println(a !is String)   // prints: true
    val isOk = false
    println(!isOk)          // prints: true
}
```

## 1.3 Comments

### nested-block-comment

Section: [1.3](../01-lexical-structure.md#13-comments).

```kotlin
/* outer /* inner */ still a comment */
fun main() { println(1) }         // prints: 1
```

### unterminated-block-comment

Section: [1.3](../01-lexical-structure.md#13-comments).

```kotlin
/* outer /* inner */
fun main() { }       // error: the comment is not terminated
```

### quotes-in-block-comment

Section: [1.3](../01-lexical-structure.md#13-comments). Quotes have no meaning in a block comment, so `"*/"` ends the comment early.

```kotlin
fun main() {
    /* "*/" */            // error: '" */' begins a string literal that is not terminated
}
```

### comment-markers-in-string

Section: [1.3](../01-lexical-structure.md#13-comments). A comment cannot start inside a string literal.

```kotlin
fun main() {
    println("// not a comment")       // prints: // not a comment
    println("/* not a comment */")    // prints: /* not a comment */
}
```

### block-comment-acts-as-line-terminator

Section: [1.3](../01-lexical-structure.md#13-comments), [1.5.2](../01-lexical-structure.md#152-automatic-semicolon-insertion). A block comment that contains a line terminator inserts a semicolon. One that does not acts as a space.

```kotlin
fun main() {
    val a = 1 /*
    */ val b = 2          // OK: a semicolon is inserted after "1"
    val c = 1 /* */ + 2   // OK: c is 3
    println(a + b + c)    // prints: 6
}
```

## 1.4 Identifiers

### unicode-identifiers

Section: [1.4](../01-lexical-structure.md#14-identifiers).

```kotlin
fun main() {
    val π = 3.14159
    val 名前 = "garlic"
    val _count = 1
    println("$名前 $π $_count")      // prints: garlic 3.14159 1
}
```

### quoted-underscore

Section: [1.4](../01-lexical-structure.md#14-identifiers), rule 2.

```kotlin
fun main() {
    val `_` = 3        // OK: a quoted identifier
    println(`_`)       // prints: 3
}
```

### underscore-only

Section: [1.4](../01-lexical-structure.md#14-identifiers), rule 2.

```kotlin
fun main() {
    val _ = 1          // error: "_" is not an identifier, and a variable needs a name
    val __ = 2         // error
}
```

### hard-keyword-as-name

Section: [1.4](../01-lexical-structure.md#14-identifiers), rules 1 and 3.

```kotlin
fun main() {
    val when = 1       // error: a hard keyword
    val `when` = 1     // OK
    println(`when`)
}
```

### quoted-same-as-plain

Section: [1.4](../01-lexical-structure.md#14-identifiers), rule 4.

```kotlin
fun main() {
    val count = 1
    println(`count`)   // prints: 1
}
```

### quoted-forbidden-characters

Section: [1.4](../01-lexical-structure.md#14-identifiers), rule 5.

```kotlin
fun `a b`() { }        // OK: a space is permitted
fun `a.b`() { }        // error
fun `a:b`() { }        // error
fun `a<b`() { }        // error
```

### dollar-in-name

Section: [1.4](../01-lexical-structure.md#14-identifiers). `$` is not a letter_continue character.

```kotlin
fun main() {
    val a$b = 1        // error: "$" cannot begin a token
    val `a$b` = 1      // OK
}
```

## 1.5 Semicolons

### explicit-semicolons

Section: [1.5.1](../01-lexical-structure.md#151-explicit-semicolons), [1.5.2](../01-lexical-structure.md#152-automatic-semicolon-insertion).

```kotlin
fun main() {
    val a = 1; val b = 2
    println(a + b);      // prints: 3
    ;
}
```

### chain-on-next-line

Section: [1.5.2](../01-lexical-structure.md#152-automatic-semicolon-insertion), [1.5.3](../01-lexical-structure.md#153-consequences-informative).

```kotlin
fun main() {
    val xs = listOf(3, -1, 2)
    val ys = xs
        .filter { it > 0 }
        .map { it * 2 }
    val n: Int? = null
    val m = n
        ?: 0
    val ok = ys.isNotEmpty()
        && m == 0
    println("$ys $m $ok")      // prints: [6, 4] 0 true
}
```

### operator-at-line-end

Section: [1.5.3](../01-lexical-structure.md#153-consequences-informative).

```kotlin
fun main() {
    val a = 1
    val b = 2
    val sum = a +
        b                  // OK
    val gt = (a >
        b)                 // OK: inside parentheses
    val bad = a >
        b                  // error: a semicolon is inserted after ">"
}
```

### operator-at-line-start

Section: [1.5.3](../01-lexical-structure.md#153-consequences-informative). A line that begins with `+` or `-` is a new statement, which is an error because its value is not used.

```kotlin
fun main() {
    val a = 1
    val b = 2
    val x = a
        + b                // error: "+ b" is an expression statement whose value is not used
}
```

### no-insertion-in-brackets

Section: [1.5.2](../01-lexical-structure.md#152-automatic-semicolon-insertion), rule 1.

```kotlin
fun add(
    a: Int,
    b: Int
): Int = a + b

fun main() {
    val xs = listOf(
        1,
        2
    )
    println(add(
        xs[0],
        xs[1]
    ))                     // prints: 3
    println("${
        xs.size
    }")                    // prints: 2
}
```

### insertion-in-lambda-in-parentheses

Section: [1.5.2](../01-lexical-structure.md#152-automatic-semicolon-insertion), rule 1. Inside `{ }` within parentheses, semicolons are inserted again.

```kotlin
fun main() {
    val xs = listOf(1, 2, 3)
    println(xs.map({
        val d = it * 2
        d + 1
    }))                    // prints: [3, 5, 7]
}
```

### else-on-next-line

Section: [1.5.3](../01-lexical-structure.md#153-consequences-informative).

```kotlin
fun main() {
    val x = 1
    if x > 0 {
        println("positive")
    }
    else {                 // error: a semicolon is inserted after "}"
        println("other")
    }
}
```

### brace-on-next-line

Section: [1.5.3](../01-lexical-structure.md#153-consequences-informative).

```kotlin
fun f(): Int
{                          // error: a semicolon is inserted after "Int"
    return 1
}
```

### return-at-line-end

Section: [1.5.3](../01-lexical-structure.md#153-consequences-informative).

```kotlin
fun f(): Int {
    return
        1                  // error: "return" has no value in a function that returns Int
}
```

### annotation-on-own-line

Section: [1.5.3](../01-lexical-structure.md#153-consequences-informative).

```kotlin
@Deprecated
fun f() { }

fun main() { f() }
```

### type-at-line-end

Section: [1.5.2](../01-lexical-structure.md#152-automatic-semicolon-insertion), rule 2. Lines that end with `>`, `?`, or `*` get a semicolon.

```kotlin
import java.util.*

fun main() {
    val m: Map<String, Int> = mapOf("a" to 1)
    var s: String? = null
    println("$m $s")     // prints: {a=1} null
}
```

### label-before-loop

Section: [1.5.2](../01-lexical-structure.md#152-automatic-semicolon-insertion), [1.7.3](../01-lexical-structure.md#173-labels-and-annotations). A label is not in the list of rule 2, so no semicolon follows it.

```kotlin
fun main() {
    outer@
    for i in 0 ..< 3 {
        if i == 1 { break@outer }
        println(i)         // prints: 0
    }
}
```

## 1.6 Keywords

### reserved-try

Section: [1.6.1](../01-lexical-structure.md#161-hard-keywords).

```kotlin
fun main() {
    val try = 1            // error: "try" is a hard keyword
    val catch = 2          // error
}
```

### soft-keywords-as-names

Section: [1.6.2](../01-lexical-structure.md#162-soft-keywords).

```kotlin
fun main() {
    val data = 1
    val open = 2
    val test = 3
    val value = data + open + test
    println(value)         // prints: 6
}
```

## 1.7 Operators and punctuation

### bitwise-operator-words

Section: [1.7](../01-lexical-structure.md#17-operators-and-punctuation), note 1, and [1.7.1](../01-lexical-structure.md#171-bitwise-operators).

```kotlin
fun main() {
    val a = 6
    val b = 3
    println(a and b)       // prints: 2
}
```

### no-single-ampersand

Section: [1.7](../01-lexical-structure.md#17-operators-and-punctuation), note 1, and [1.7.1](../01-lexical-structure.md#171-bitwise-operators).

```kotlin
fun main() {
    val a = 6
    val b = 3
    println(a & b)         // error: "&" is not a token
    println(a | b)         // error: "|" is not a token
    println(a << 1)        // error: use "shl"
}
```

### as-question-mark

Section: [1.7](../01-lexical-structure.md#17-operators-and-punctuation), note 3.

```kotlin
fun main() {
    val a: Any = "x"
    val s = a as? String   // OK
    val t = a as ? String  // error: "as" and "?" are separate tokens
}
```

### nested-type-arguments

Section: [1.7.1](../01-lexical-structure.md#171-bitwise-operators).

```kotlin
fun main() {
    val xss: List<List<Int>> = listOf(listOf(1))
    println(xss)           // prints: [[1]]
}
```

### elvis-after-propagation

Section: [1.7.2](../01-lexical-structure.md#172-ambiguity-with-).

```kotlin
fun parse(s: String): Result<Int, String> = if s == "1" { Ok(1) } else { Err(s) }

fun f(s: String): Result<String, String> {
    val t = parse(s)?.toString()    // "?." is one token: propagates an Err, then calls toString
    return Ok(t)
}

fun g(r: Result<Int?, String>): Result<Int, String> {
    val n = (r?) ?: 0               // postfix "?", then "?:"
    return Ok(n)
}
```

### labels

Section: [1.7.3](../01-lexical-structure.md#173-labels-and-annotations).

```kotlin
fun main() {
    val xs = listOf(1, 0, 2)
    xs.forEach lit@{
        if it == 0 { return@lit }
        println(it)        // prints: 1 | 2
    }
}
```

### adjacent-annotations

Section: [1.7.3](../01-lexical-structure.md#173-labels-and-annotations). An identifier directly after `@` or `.` does not form a label.

```kotlin
@Deprecated@Suppress("unused") fun f(): Int = 1
@java.lang.Deprecated@Suppress("unused") fun g(): Int = 2

fun main() {
    println(f() + g())     // prints: 3
}
```

### whitespace-before-a-label-reference

Section: [1.7.3](../01-lexical-structure.md#173-labels-and-annotations).

```kotlin
fun main() {
    for i in 0 ..< 1 {
        break @lit         // error: "@lit" begins an annotation
    }
}
```

## 1.8 Literals

### integer-literals

Section: [1.8.2](../01-lexical-structure.md#182-integer-literals).

```kotlin
fun main() {
    println(1_000_000)     // prints: 1000000
    println(0xFF)          // prints: 255
    println(0b1010)        // prints: 10
}
```

### bad-underscores

Section: [1.8.1](../01-lexical-structure.md#181-common-rules-for-numeric-literals), rule 1.

```kotlin
fun main() {
    val a = 1__000         // error
    val b = 0x_FF          // error
    val c = 1_             // error
    val d = 1_.5           // error
    val e = 1._5           // error
}
```

### leading-zeros

Section: [1.8.1](../01-lexical-structure.md#181-common-rules-for-numeric-literals), rule 2.

```kotlin
fun main() {
    val a = 0              // OK
    val b = 0.5            // OK
    val c = 007            // error
    val d = 00.5           // error
}
```

### letter-after-literal

Section: [1.8.1](../01-lexical-structure.md#181-common-rules-for-numeric-literals), rule 3, and [1.8.2](../01-lexical-structure.md#182-integer-literals), rule 2.

```kotlin
fun main() {
    val a = 123L           // error: Int is already 64-bit
    val b = 1u             // error: there are no unsigned types
    val c = 1.5foo         // error
    val d = 1e             // error
    val e = 1.toString()   // OK: "1", ".", "toString"
}
```

### bigint-literals

Section: [1.8.3](../01-lexical-structure.md#183-bigint-literals).

```kotlin
fun main() {
    val a = 123456789012345678901234567890n
    val b = 0xFFn
    println(a + b)         // prints: 123456789012345678901234568145
}
```

### float-literals

Section: [1.8.4](../01-lexical-structure.md#184-floating-point-literals).

```kotlin
fun main() {
    val a = 3.14           // Double
    val b = 1e9            // Double
    val c = 2.5f           // Float
    val d = 1f             // Float
    val e = .5             // error
    val f = 1e400          // error: rounds to infinity
    val g = 1e-400         // error: a nonzero literal that rounds to zero
}
```

### ranges-of-literals

Section: [1.8.5](../01-lexical-structure.md#185-interaction-with-range-operators-informative).

```kotlin
fun main() {
    for i in 0..2 { println(i) }       // prints: 0 | 1 | 2
    val n = 2
    for i in 0..<n { println(i) }      // prints: 0 | 1
}
```

### char-literals

Section: [1.8.6](../01-lexical-structure.md#186-character-literals).

```kotlin
fun main() {
    val a = 'a'
    val b = 'A'
    val c = '\u{3C0}'
    val d = '\uD800'       // OK: a lone surrogate
    val e = '😀'           // error: two UTF-16 code units
    val f = '\u{1F600}'    // error: two UTF-16 code units
    val g = '\u{D800}'     // error: a surrogate is not a scalar value
    val h = '\0'           // error: not an escape
    val i = ''             // error: empty
}
```

### string-literals

Section: [1.8.7](../01-lexical-structure.md#187-string-literals).

```kotlin
fun main() {
    println("a\tb")                 // prints: a<TAB>b
    println("""a\tb""")             // prints: a\tb
    println("""abc"""""")           // prints: abc"""
    println("\u{1F600}".length)     // prints: 2
}
```

### line-terminator-in-an-escaped-string

Section: [1.8.7](../01-lexical-structure.md#187-string-literals).

```kotlin
fun main() {
    val s = "line
    break"                          // error: an escaped string cannot contain a line terminator
}
```

### templates

Section: [1.8.8](../01-lexical-structure.md#188-string-templates).

```kotlin
fun main() {
    val name = "garlic"
    println("$name.length")         // prints: garlic.length
    println("${name.length}")       // prints: 6
    println("cost: $5")             // prints: cost: $5
    println("\$name")               // prints: $name
    println("""${"$"}name""")       // prints: $name
}
```

### invalid-templates

Section: [1.8.8](../01-lexical-structure.md#188-string-templates).

```kotlin
fun main() {
    println("$if")                  // error: a hard keyword
    println("${}")                  // error: no expression
}
```
