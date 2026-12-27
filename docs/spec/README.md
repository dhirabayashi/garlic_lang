# The Garlic Language Specification

Status: **Draft**. This document is being written chapter by chapter. Chapters marked *Not started* are placeholders. *Draft* chapters are normative but may still change.

This is the normative specification of the Garlic programming language. The design rationale and project plan live in [`docs/PLAN.md`](../PLAN.md) (Japanese). Where this specification and the plan disagree, this specification takes precedence once the relevant chapter is no longer *Not started*.

## Chapters

| # | Chapter | File | Status |
| --- | --- | --- | --- |
| 1 | Lexical structure | [01-lexical-structure.md](01-lexical-structure.md) | Draft |
| 2 | Syntax (grammar) | [02-syntax.md](02-syntax.md) | Draft |
| 3 | Types | [03-types.md](03-types.md) | Draft |
| 4 | Conversions and arithmetic | [04-conversions.md](04-conversions.md) | Draft |
| 5 | Expressions | [05-expressions.md](05-expressions.md) | Draft |
| 6 | Statements and control flow | [06-statements.md](06-statements.md) | Draft |
| 7 | Declarations | [07-declarations.md](07-declarations.md) | Draft |
| 8 | Null safety and Java interoperability | [08-java-interop.md](08-java-interop.md) | Draft |
| 9 | Error handling | [09-error-handling.md](09-error-handling.md) | Draft |
| 10 | Program execution | [10-program-execution.md](10-program-execution.md) | Draft (tests are missing) |

The terms that the chapters define are listed in [terms.md](terms.md). Example programs that the chapters must accept or reject are collected in [cases/](cases/README.md).

The standard library is specified separately, under `docs/spec/stdlib/` (not started).

## Conventions

### Requirement keywords

The key words "MUST", "MUST NOT", "REQUIRED", "SHALL", "SHALL NOT", "SHOULD", "SHOULD NOT", "RECOMMENDED", "MAY", and "OPTIONAL" in this specification are to be interpreted as described in [RFC 2119](https://www.rfc-editor.org/rfc/rfc2119) and [RFC 8174](https://www.rfc-editor.org/rfc/rfc8174) when, and only when, they appear in all capitals.

Requirements apply to a *conforming implementation* (a compiler and runtime for Garlic). A program that violates a rule stated as "it is a compile-time error" MUST be rejected by a conforming implementation.

### Status markers

Individual rules MAY carry one of the following markers. A rule without a marker is normative.

- **[Provisional]**: The rule is normative for now, but is expected to be reviewed. Implementations MUST follow it until it changes.
- **[Open]**: The behavior is not yet decided. Implementations MUST NOT rely on any particular behavior, and SHOULD reject the construct with a compile-time error until the rule is decided.

### Grammar notation

Syntax is specified using Extended Backus-Naur Form (EBNF) in the following notation:

```
Production  = production_name "=" [ Expression ] "." .
Expression  = Term { "|" Term } .
Term        = Factor { Factor } .
Factor      = production_name | token [ "…" token ] | Group | Option | Repetition .
Group       = "(" Expression ")" .
Option      = "[" Expression "]" .
Repetition  = "{" Expression "}" .
```

- `|` is alternation, `()` is grouping, `[]` is option (0 or 1 times), and `{}` is repetition (0 or more times).
- Lexical tokens are enclosed in double quotes `""` or back quotes ``` `` ```. There are no escapes inside the quotes: the characters between the quotes stand for themselves. A token that contains `"` or `\` is therefore written in back quotes (`` `"` ``, `` `\` ``), and a token that contains a back quote is written in double quotes (`` "`" ``).
- `/* ... */` inside a production is an informal description in English of a set of characters or tokens, used where EBNF would be impractical (for example `/* any code point except line terminators */`).
- `a … b` denotes the set of characters from `a` through `b` as alternatives.
- Production names for lexical tokens start with a lowercase letter (`identifier`). Production names for syntactic constructs start with an uppercase letter (`Expression`).

### Examples

Code examples are informative, not normative. Comments of the form `// error: ...` mark code that MUST be rejected with a compile-time error. `...` in an example stands for omitted code and is not Garlic syntax.
