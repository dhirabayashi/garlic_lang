# 1. Lexical structure

This chapter specifies how the source text of a Garlic program is divided into tokens.

## 1.1 Source text

A Garlic source file is a sequence of Unicode code points encoded in UTF-8. A source file that is not well-formed UTF-8 is a compile-time error.

If the first code point of a source file is U+FEFF (BYTE ORDER MARK), it is ignored. A U+FEFF anywhere else is a compile-time error unless it appears inside a string literal, a character literal, or a comment.

In this specification, *character* means a Unicode code point unless stated otherwise.

### 1.1.1 Line terminators

A *line terminator* is one of:

- U+000A (LINE FEED, LF)
- U+000D (CARRIAGE RETURN, CR) not followed by U+000A
- U+000D followed by U+000A (CR LF), which counts as a single line terminator

```
newline = /* LF | CR | CR LF, as defined above */ .
```

Line terminators are significant: they can cause semicolons to be inserted (see [1.5](#15-semicolons)).

### 1.1.2 Character classes

The following character classes are used in this chapter.

```
letter_start    = /* a code point with the Unicode property XID_Start */ .
letter_continue = /* a code point with the Unicode property XID_Continue */ .
decimal_digit   = "0" … "9" .
nonzero_digit   = "1" … "9" .
binary_digit    = "0" | "1" .
hex_digit       = "0" … "9" | "A" … "F" | "a" … "f" .
```

`XID_Start` and `XID_Continue` are defined by [Unicode Standard Annex #31](https://www.unicode.org/reports/tr31/). An implementation MUST use Unicode 15.1 or later, and MUST document which version it uses.

Implementation note (informative): Java's `Character.isUnicodeIdentifierStart` and `Character.isUnicodeIdentifierPart` are based on `ID_Start` and `ID_Continue`, not on the `XID_` variants, and `isUnicodeIdentifierPart` also accepts ignorable format characters. An implementation that uses them MUST correct for these differences.

## 1.2 Tokens

The source text is divided into a sequence of *tokens*. There are six kinds of tokens:

- identifiers ([1.4](#14-identifiers))
- keywords ([1.6](#16-keywords))
- labels and label references ([1.7.3](#173-labels-and-annotations))
- operators and punctuation ([1.7](#17-operators-and-punctuation))
- literals ([1.8](#18-literals))
- semicolons, explicit or inserted ([1.5](#15-semicolons))

*Whitespace* and *comments* are not tokens. They separate tokens, and are otherwise ignored, except that a line terminator, or a comment containing a line terminator, can cause a semicolon to be inserted.

Whitespace is any sequence of the following characters:

- U+0020 (SPACE)
- U+0009 (CHARACTER TABULATION)
- U+000C (FORM FEED)
- line terminators

When dividing the source text into tokens, the next token is the longest sequence of characters that forms a valid token (*longest match*). There are exactly two exceptions:

1. `!in` and `!is` are tokens only when not immediately followed by a letter_continue character ([1.7](#17-operators-and-punctuation)).
2. The end of a raw string is determined by the rule in [1.8.7](#187-string-literals).

A character that cannot begin any token, and is not part of whitespace or a comment, is a compile-time error.

## 1.3 Comments

There are two forms of comments.

- A *line comment* starts with `//` and stops at the end of the line. The line terminator is not part of the comment.
- A *block comment* starts with `/*` and ends with the matching `*/`. Block comments nest: each `/*` inside a block comment must be closed by its own `*/`. An unterminated block comment is a compile-time error.

Inside a block comment, only the sequences `/*` and `*/` are recognized. Quotes, `//`, and all other characters have no special meaning. For example, `/* "*/" */` is the comment `/* "*/` followed by `" */`, which begins a string literal.

A comment cannot start inside a string literal, a character literal, or a line comment.

A block comment that starts with `/**` is a *documentation comment*. Lexically it is an ordinary block comment. Its meaning is specified by the documentation tooling, not by this specification.

For the purpose of semicolon insertion, a block comment that contains one or more line terminators acts like a line terminator. Any other comment acts like a space.

```kotlin
/* outer /* inner */ still a comment */
val x = 1 // line comment
```

## 1.4 Identifiers

An identifier names an entity such as a variable, function, class, or package.

```
identifier         = plain_identifier | quoted_identifier .
plain_identifier   = ( letter_start | "_" ) { letter_continue } .
quoted_identifier  = "`" quoted_character { quoted_character } "`" .
quoted_character   = /* any code point except "`", `\`, and line terminators */ .
```

Rules:

1. A plain identifier MUST NOT be a hard keyword ([1.6.1](#161-hard-keywords)).
2. A sequence of characters matching `plain_identifier` that consists only of `_` characters is not an identifier. `_` alone is a reserved token ([1.7](#17-operators-and-punctuation)), and `__`, `___`, and so on are compile-time errors.
3. A quoted identifier MAY be a hard keyword or consist only of `_` characters, and MAY contain any `quoted_character`, subject to rule 5. It denotes the identifier whose name is the characters between the back quotes. For example, `` `when` `` names a method called `when` in a Java class.
4. A quoted identifier and a plain identifier with the same name denote the same identifier: `` `count` `` and `count` are the same name.
5. A quoted identifier MUST NOT contain any of the characters `.`, `;`, `[`, `]`, `/`, `<`, `>`, and `:`. The JVM forbids `.`, `;`, `[`, and `/` in names, and forbids `<` and `>` in method names ([JVMS §4.2.2](https://docs.oracle.com/javase/specs/jvms/se25/html/jvms-4.html#jvms-4.2.2)). `]` and `:` are not restricted by the JVM, but are forbidden in Garlic for consistency with Kotlin. Using any of these characters is a compile-time error.
6. Identifiers are compared code point by code point. No Unicode normalization is applied.

`$` is not a `letter_continue` character. A Java name containing `$` (for example a field named `$jacocoData`) must be written as a quoted identifier.

```kotlin
val π = 3.14159
val 名前 = "garlic"
javaObject.`when`(event)     // calling a Java method named "when"
```

## 1.5 Semicolons

Statements and declarations are separated by semicolons. Most semicolons are not written in the source, but inserted automatically when the source text is divided into tokens.

### 1.5.1 Explicit semicolons

The token `;` is an explicit semicolon. It may be used to put several statements on one line.

```kotlin
ms.add(3); ms.add(3)
```

### 1.5.2 Automatic semicolon insertion

While dividing the source text into tokens, the implementation keeps a stack of open brackets:

- `(`, `[`, and `{` are pushed, and the matching `)`, `]`, and `}` are popped.
- `${` in a string literal pushes a template entry, which is popped by the matching `}` ([1.8.8](#188-string-templates)).

When the implementation reaches a line terminator (or a block comment acting like one), it inserts a semicolon token immediately after the last token on that line if and only if all of the following hold:

1. The bracket stack is empty, or its top is `{`. In other words, line terminators directly inside `( )`, `[ ]`, or a template `${ }` never cause insertion.
2. The last token on the line is one of the following:
    - an identifier
    - a literal (integer, `BigInt`, floating-point, character, or string)
    - one of the keywords `true`, `false`, `null`, `this`, `super`, `return`, `break`, `continue`
    - the keyword `class` immediately preceded by the token `::` (as in `String::class`)
    - a label reference ([1.7.3](#173-labels-and-annotations))
    - one of the tokens `)`, `]`, `}`, `>`, `*`, `?`, `!!`, `++`, `--`
3. The first token after the line terminator, skipping whitespace, comments, and further line terminators, is not one of the *continuation tokens*: `.`, `?.`, `?:`, `&&`, `||`.

At the end of the source file, a semicolon is inserted after the last token if conditions 1 and 2 hold.

An inserted semicolon and an explicit semicolon may be adjacent (for example a line ending in `x` followed by a line containing only `;`). The grammar permits empty statements ([2.1.1](02-syntax.md#211-separated-lists)), so this is not an error.

### 1.5.3 Consequences (informative)

The following consequences apply to code outside `( )`, `[ ]`, and template `${ }`, where line terminators do not cause insertion.

- A method chain can be continued on the next line by starting that line with a continuation token such as `.` or `?.`:

  ```kotlin
  val names = users
      .filter { it.active }
      .map { it.name }
  ```

- A binary expression can be split after an operator, except after `>` and `*`. Because `>` ends a type such as `Map<String, Int>` and `*` ends a wildcard import, a line ending with `>` or `*` gets a semicolon unless the next line begins with a continuation token. Split such expressions before a continuation token, or inside parentheses:

  ```kotlin
  val ok = a +
      b                     // OK: no semicolon after "+"
  val big = (a >
      b)                    // OK: inside parentheses
  val bad = a >
      b                     // error: "val bad = a >" is incomplete
  ```

- A line that begins with a binary operator that is not a continuation token, such as `+` or `-`, starts a new statement. The value of `val x = a` followed by a line `+ b` is `a`, and `+ b` is a separate expression statement. Because an expression statement whose value is not used is a compile-time error (chapter 6), this mistake is always reported.
- Arguments and parameters can span several lines without trailing commas.
- `else` must be on the same line as the `}` that precedes it, and the `while` of a `do`-`while` statement must be on the same line as the `}` of its body. Otherwise a semicolon is inserted after `}` and the program is a compile-time error.

  ```kotlin
  if x > 0 {
      println("positive")
  } else {                  // OK
      println("other")
  }
  ```

- The `{` that begins the body of `if`, `for`, `while`, `when`, a function, or a class must be on the same line as the end of its header. Otherwise a semicolon is inserted before it.
- `return` at the end of a line returns no value. The expression on the next line is a separate statement.
- An annotation on its own line is followed by an inserted semicolon (for example after `@BufferedOutput` or after `@Suppress("x")`). The grammar permits semicolons between annotations and the declaration they annotate ([2.3](02-syntax.md#23-annotations-and-modifiers)).

**[Provisional]** The set of continuation tokens and the treatment of `>` and `*` were reviewed against the grammar in [2.8](02-syntax.md#28-interaction-with-semicolon-insertion-informative), and are retained for now.

## 1.6 Keywords

### 1.6.1 Hard keywords

Hard keywords are reserved and cannot be used as plain identifiers anywhere.

```
as        break     class     continue  do        else      false
for       fun       if        import    in        interface is
null      object    package   return    super     this      true
val       var       when      while
catch     finally   throw     try
```

`catch`, `finally`, `throw`, and `try` are reserved even though Garlic has no `try` statement and no `throw` statement. A conforming implementation SHOULD report a use of them with a message that explains the Garlic alternative (`catching`, `use`, `panic`; see chapter 9).

`object` is reserved even though object declarations are not yet part of the language.

### 1.6.2 Soft keywords

Soft keywords have a special meaning only in specific syntactic positions, and are ordinary identifiers elsewhere. Their positions are specified in chapters 2 and 7.

```
abstract    companion   const       constructor data        enum
file        get         infix       init        inline      internal
open        operator    out         override    private     protected
public      reified     sealed      set         test        vararg
where
```

**[Provisional]** This list contains the soft keywords used by chapters 2 and 7, and `companion`, which is reserved for companion objects ([Open], [2.9](02-syntax.md#29-constructs-not-in-the-grammar-informative)). Soft keywords for other features that are not yet part of the language, such as Kotlin's `by` and `field`, will be added when the features are decided. A soft keyword in this list does not by itself mean that the corresponding feature is part of the language.

**[Open]** `go`, `defer`, and `select` are candidates for soft keywords, pending the decisions on concurrency and `defer` (see `docs/PLAN.md`).

## 1.7 Operators and punctuation

The following character sequences are operator and punctuation tokens.

```
+     -     *     /     %
&+    &-    &*
=     +=    -=    *=    /=    %=    &+=   &-=   &*=
++    --
==    !=    ===   !==   <     <=    >     >=
&&    ||    !     !in   !is
!!    ?     ?.    ?:    as?
.     ..    ..<   ::
,     :     ->    @     _
(     )     [     ]     {     }
```

The semicolon `;` is also a token, but belongs to the semicolon kind ([1.5](#15-semicolons)).

Notes:

1. `&` alone is not a token. A token beginning with `&` MUST be one of `&&`, `&+`, `&-`, `&*`, `&+=`, `&-=`, and `&*=`.
2. `!in` and `!is` are single tokens only when the character after `in` or `is` is not a letter_continue character. For example, `!inside` is the token `!` followed by the identifier `inside`.
3. `as?` is a single token. No whitespace is allowed between `as` and `?`.
4. `_` is a reserved token used for unused lambda parameters, destructuring entries, `for` variables, and setter parameters ([2.4.3](02-syntax.md#243-properties-and-local-variables), [2.6.11](02-syntax.md#2611-lambdas-and-anonymous-functions)).

### 1.7.1 Bitwise operators

Bitwise and shift operations are written with infix functions (`and`, `or`, `xor`, `inv()`, `shl`, `shr`, `ushr`), not with operator tokens.

- `|`, `^`, and `~` are not tokens. Using them is a compile-time error, and a conforming implementation SHOULD name the infix function to use.
- `<<`, `>>`, and `>>>` are not tokens either, but `<` and `>` are. These sequences are therefore tokenized as two or three separate `<` or `>` tokens, because `>>` also closes nested type arguments, as in `List<List<Int>>`. A conforming implementation SHOULD detect an attempted shift during syntax analysis (for example two adjacent `>` tokens in an expression position) and name the infix function to use.

### 1.7.2 Ambiguity with `?`

`?` is used both as the nullable-type marker (`String?`) and as the postfix error-propagation operator (`readFile(path)?`).

By longest match, `?.` and `?:` are always single tokens. Therefore `x?.y` is a safe call or a propagation followed by member access (chapter 5), never `x?` followed by `.y`. To apply postfix `?` and then use `?:`, write parentheses: `(x?) ?: y`. The same applies before `..` and `..<`: `x?..y` begins with `?.`, and is a syntax error. Write `x? .. y`.

### 1.7.3 Labels and annotations

The character `@` has three uses, distinguished by the whitespace around it.

```
label            = plain_identifier "@" .        /* no whitespace between */
label_reference  = "@" plain_identifier .        /* no whitespace between */
```

- A plain identifier immediately followed by `@` (no whitespace) forms a *label* token, which defines a label: `outer@ for i in 0 ..< n { ... }`. This does not apply if the identifier is immediately preceded by one of the tokens `@`, `.`, and `:` (no whitespace), because it is then part of an annotation name. Therefore `@A@B fun f() { }` has the two annotations `@A` and `@B`, as in Kotlin.
- Immediately after one of the keywords `break`, `continue`, `return`, `this`, and `super`, an `@` immediately followed by a plain identifier (no whitespace on either side of `@`) forms a *label reference* token: `break@outer`, `this@Outer`.
- In all other positions, `@` begins an annotation: `@BufferedOutput`, `@file:Suppress("unused")`. In particular, `break @outer` (with a space) is `break` followed by an annotation, which is a compile-time error.

## 1.8 Literals

### 1.8.1 Common rules for numeric literals

Integer, `BigInt`, and floating-point literals are *numeric literals*. For all of them:

1. A single `_` may appear only between two digits. Two or more `_` in a row, a `_` directly after a prefix (`0x_FF`), a `_` next to `.` or an exponent marker (`1_.5`, `1._5`, `1_e3`), and a trailing `_` (`1_`, `1.0_`) are compile-time errors.
2. The integer part of a decimal literal, and of a floating-point literal, is either `0` or starts with a nonzero digit. `007`, `00.5`, `007.5`, `007e2`, and `007f` are compile-time errors. There are no octal literals.
3. After the longest numeric literal has been matched, the next character MUST NOT be a letter_continue character. For example, `12abc`, `123nabc`, `1.5foo` (which would otherwise be `1.5f` followed by `oo`), and `1e` are compile-time errors.
4. A numeric literal has no sign. `-1` is the unary operator `-` applied to the literal `1`.

### 1.8.2 Integer literals

```
int_literal     = decimal_literal | hex_literal | binary_literal .
decimal_literal = "0" | nonzero_digit [ [ "_" ] decimal_digits ] .
decimal_digits  = decimal_digit { [ "_" ] decimal_digit } .
hex_literal     = "0" ( "x" | "X" ) hex_digit { [ "_" ] hex_digit } .
binary_literal  = "0" ( "b" | "B" ) binary_digit { [ "_" ] binary_digit } .
```

Rules:

1. A hexadecimal or binary literal MUST have at least one digit after its prefix. `0x` alone is a compile-time error.
2. Garlic has no integer type suffixes except `n` ([1.8.3](#183-bigint-literals)). An integer literal immediately followed by `L`, `l`, `u`, or `U` is a compile-time error under rule 3 of [1.8.1](#181-common-rules-for-numeric-literals). A conforming implementation SHOULD explain that `Int` is already 64-bit and that Garlic has no unsigned types.

The type and range of an integer literal are specified in chapter 4. Lexically, an integer literal may denote any non-negative integer.

```kotlin
0    42    1_000_000    0xFF_EC_DE_5E    0b1010_0101
```

### 1.8.3 BigInt literals

```
bigint_literal = int_literal "n" .
```

An integer literal immediately followed by `n` (no whitespace) is a `BigInt` literal. It may denote any non-negative integer, regardless of size.

```kotlin
123456789012345678901234567890n    0xFFFF_FFFF_FFFF_FFFF_FFFFn
```

### 1.8.4 Floating-point literals

```
float_literal = decimal_literal "." decimal_digits [ exponent ] [ float_suffix ]
              | decimal_literal exponent [ float_suffix ]
              | decimal_literal float_suffix .
exponent      = ( "e" | "E" ) [ "+" | "-" ] decimal_digits .
float_suffix  = "f" | "F" .
```

Rules:

1. A floating-point literal MUST have at least one digit before and after the `.`. `.5` and `5.` are not floating-point literals.
2. Without a suffix, a floating-point literal has type `Double`. With the suffix `f` or `F`, it has type `Float`.
3. The value is obtained by rounding the exact decimal value to the nearest representable value of its type, ties to even (IEEE 754 round-to-nearest). A literal whose rounded value is infinite is a compile-time error. A nonzero literal whose rounded value is zero is a compile-time error.

```kotlin
3.14    0.5    1e9    6.022e23    1.5e-3    2.5f    1e3f
```

### 1.8.5 Interaction with range operators (informative)

A floating-point literal requires a digit after the `.`, so `0.` is not a token. Therefore longest match alone tokenizes `0..5` as `0`, `..`, `5`, and `0..<n` as `0`, `..<`, `n`. No special rule is needed.

### 1.8.6 Character literals

```
char_literal  = "'" ( char_content | escape ) "'" .
char_content  = /* any code point except "'", `\`, and line terminators */ .
escape        = `\` ( "t" | "b" | "n" | "r" | "'" | `"` | `\` | "$" )
              | `\` "u" hex_digit hex_digit hex_digit hex_digit
              | `\` "u" "{" hex_digit [ hex_digit [ hex_digit [ hex_digit [ hex_digit [ hex_digit ] ] ] ] ] "}" .
```

| Escape | Meaning |
| --- | --- |
| `\t` | U+0009 (tab) |
| `\b` | U+0008 (backspace) |
| `\n` | U+000A (line feed) |
| `\r` | U+000D (carriage return) |
| `\'` | `'` |
| `\"` | `"` |
| `\\` | `\` |
| `\$` | `$` |
| `\uXXXX` | the UTF-16 code unit with hexadecimal value XXXX (exactly 4 digits) |
| `\u{X…}` | the code point with hexadecimal value X… (1 to 6 digits) |

Any other character after `\` is a compile-time error.

Rules for the two Unicode escapes:

1. `\uXXXX` may denote any UTF-16 code unit, including a lone surrogate (U+D800 to U+DFFF).
2. `\u{X…}` MUST denote a Unicode scalar value: at most U+10FFFF, and not a surrogate. Use `\uXXXX` to write a lone surrogate.

A character literal has type `Char`, which is a UTF-16 code unit (chapter 3). Therefore a character literal MUST denote exactly one UTF-16 code unit:

- A code point outside the Basic Multilingual Plane (for example most emoji, which need two code units), written directly or with `\u{X…}`, is a compile-time error in a character literal.
- `'\u{41}'` is the same as `'A'`.

```kotlin
'a'    'π'    '\n'    '\u0041'    '\u{3C0}'
```

### 1.8.7 String literals

There are two forms of string literals.

**Escaped strings** are enclosed in `"`. Their literal text MUST NOT contain a line terminator. They may contain the escapes listed in [1.8.6](#186-character-literals) and string templates ([1.8.8](#188-string-templates)).

**Raw strings** are enclosed in `"""`. They may span several lines. Escapes are not recognized in raw strings: `\n` in a raw string is the two characters `\` and `n`. Raw strings may contain string templates.

The end of a raw string is determined as follows. Scanning the literal text after the opening `"""` (but not the inside of templates), find the first run of three or more consecutive `"` characters. If the run has N characters, the first N − 3 belong to the string content and the last three end the string. For example, `"""abc""""""` has the content `abc"""`.

Line terminators in the literal text of a raw string are normalized: each CR LF and each lone CR becomes a single LF (U+000A), as in Java text blocks. Therefore the value of a raw string does not depend on the line terminators of the source file. To include a CR in a raw string, use a template such as `${"\r"}`.

```kotlin
"Hello, world\n"
"""
    multi-line
    text with "quotes" and \backslashes\
"""
```

A string literal has type `String`. Its value is a sequence of UTF-16 code units: each code point in the literal text is encoded as one or two UTF-16 code units, each `\uXXXX` escape contributes one code unit, and each `\u{X…}` escape contributes one or two code units.

### 1.8.8 String templates

A string literal may contain *templates*, which embed the value of an expression.

- `$` followed by a plain identifier embeds the value of that identifier. The identifier is the longest match of `plain_identifier`. `"$name.length"` embeds `name` followed by the text `.length`.
- `$` followed by the keyword `this` embeds the value of `this`: `"$this"`.
- `$` followed by a plain identifier that is a hard keyword other than `this` (for example `"$if"`), or that consists only of `_` characters (for example `"$_"`), is a compile-time error. Write `\$` (in escaped strings) or `${...}` instead.
- `${` starts an embedded expression, which ends at the matching `}`. The expression is tokenized by the rules of this chapter, including nested string literals and nested templates. The expression may contain line terminators, even in an escaped string; they do not cause semicolon insertion ([1.5.2](#152-automatic-semicolon-insertion)).
- `$` followed by any other character (not a letter_start character, `_`, or `{`) is a literal `$` character.
- In an escaped string, `\$` is a literal `$`. In a raw string, a literal `$` immediately followed by an identifier or `{` can be written as `${"$"}`.

```kotlin
"Hello, $name!"
"failed: ${r.error}"
"${xs.joinToString(", ")}"
```

The value and type rules of templates are specified in chapter 5.

### 1.8.9 Boolean and null literals

`true` and `false` are literals of type `Boolean`. `null` is the null literal. They are hard keywords.

## 1.9 Diagnostics for common mistakes (informative)

Because Garlic resembles Kotlin, programmers and tools are likely to write Kotlin constructs by mistake. A conforming implementation SHOULD give targeted error messages for at least the following:

| Input | Message should explain |
| --- | --- |
| `123L` | `Int` is already 64-bit; remove `L` |
| `123u`, `123U` | Garlic has no unsigned types |
| `try`, `catch`, `finally`, `throw` | use `catching`, `use`, or `panic` (chapter 9) |
| `\|`, `^`, `~` | use `or`, `xor`, `inv()` |
| `<<`, `>>`, `>>>` in an expression | use `shl`, `shr`, `ushr` |
| `}` followed by `else` on the next line | `else` must be on the same line as `}` |
| a line starting with `+` or `-` after a complete expression | the line is a separate statement; put the operator at the end of the previous line |
