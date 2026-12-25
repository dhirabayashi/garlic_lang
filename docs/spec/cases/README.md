# Cases

Each file in this directory collects example programs for one chapter of the specification. The cases check the rules against ordinary code, which they must accept, and against mistakes, which they must reject. They are written before or together with the rules, and are to be used as tests of the compiler.

## Format

Each case is a level-3 heading with a name, a line `Section:` that links to the rules it checks, and one code block.

- A line with the comment `// error` or `// error: …` MUST be rejected with a compile-time error. A conforming implementation reports an error on that line, or, for an error that spans several lines, on one of them. If there is any such line, the program as a whole is rejected.
- A code block without `// error` MUST be accepted. If it has a `main` function, `// prints: …` shows the output of the line: everything after `prints: ` up to the end of the line. If the line is executed several times or prints several lines, the lines of output are separated by ` | `. `// panics` marks the line that panics. Warnings are permitted.
- Every other comment is explanation.
- `<U+XXXX>` stands for the single character with that code point. It is used for characters that would be invisible or ambiguous in this document, such as U+FEFF and U+00A0.
- `<TAB>` in a `// prints:` comment stands for U+0009.

A case only uses constructs that are part of the language. A case that needs an undecided rule is not written until the rule is decided.

The files are named after the chapters:

| Chapter | Cases |
| --- | --- |
| 1 | [01-lexical-structure.md](01-lexical-structure.md) |
| 2 | [02-syntax.md](02-syntax.md) |
| 3 | [03-types.md](03-types.md) |
| 4 | [04-conversions.md](04-conversions.md) |
| 5 | [05-expressions.md](05-expressions.md) |
| 6 | [06-statements.md](06-statements.md) |
| 7 | [07-declarations.md](07-declarations.md) (7.1 to 7.6) |
