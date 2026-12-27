# Cases

Each file in this directory collects example programs for one chapter of the specification. The cases check the rules against ordinary code, which they must accept, and against mistakes, which they must reject. They are written before or together with the rules, and are to be used as tests of the compiler.

## Format

Each case is a level-3 heading with a name, a line `Section:` that links to the rules it checks, and one code block of Garlic, marked `kotlin`. The Garlic file is named `case.grlc`, so that its file class is `CaseGarlic` ([8.4.1](../08-java-interop.md#841-file-classes)).

A case can also have code blocks of Java, marked `java`, before the Garlic block. Each begins with a line `// file: ` and the path of the file, such as `// file: p/Names.java`. The Java files are compiled with `javac` before the Garlic file, and their classes are on the class path of the Garlic file. The annotations of JSpecify (`org.jspecify.annotations`), JetBrains (`org.jetbrains.annotations`), and JSR-305 (`javax.annotation`) are on the class path of both. The comments described below do not apply to these blocks.

A case can also have code blocks of Java after the Garlic block, to check how Java sees Garlic declarations. They have the same form, and are compiled with `javac` after the Garlic file, with its classes on the class path. The comments described below apply to them too: `javac` MUST reject each line with `// error`, and `// prints:` shows the output of the method `main` of the Java class that has one. Such a case has no `main` function in the Garlic block. `// error` is permitted in at most one of these blocks, and then no block has `// prints:` or `// panics`, because the program as a whole is rejected. It is not permitted in the Garlic block, because the Java files after it could then not be compiled.

- A line with the comment `// error` or `// error: …` MUST be rejected with a compile-time error. A conforming implementation reports an error on that line, or, for an error that spans several lines, on one of them. If there is any such line, the program as a whole is rejected.
- A code block without `// error` MUST be accepted. If it has a `main` function, `// prints: …` shows the output of the line: everything after `prints: ` up to the end of the line. If the line is executed several times or prints several lines, the lines of output are separated by ` | `. The lines of output appear in the order in which the program is executed, which can differ from the order of the comments. Only output to `System.out` counts, and `// panics` marks the line that panics. Warnings are permitted.
- Every other comment is explanation.
- `<U+XXXX>` stands for the single character with that code point. It is used for characters that would be invisible or ambiguous in this document, such as U+FEFF and U+00A0.
- `<TAB>` in a `// prints:` comment stands for U+0009.
- The comment `// (the file starts with U+FEFF)` means that U+FEFF precedes the first line of the block, and `// (the lines of this file end with CR LF)` means that every line of the block ends with CR LF. In all other blocks, every line ends with LF.

A program is started without command-line arguments. A Garlic block without a `main` function that contains test declarations is executed as a run of its tests ([10.4.2](../10-program-execution.md#1042-executing-tests)), unless Java blocks follow it. In all other cases, the file is compiled as for a normal build, and its tests are not executed. `// prints: …` shows the output of the tests themselves, without that of the implementation, and `// fails` on the first line of a test means that the test fails. All other tests pass.

A case only uses constructs that are part of the language. A case that needs an undecided rule is not written until the rule is decided.

## Rules covered

From chapter 8 on, each case file ends with the section `## Rules covered`, which is written before the cases. It lists every rule of the chapter: each sentence with MUST, MUST NOT, or SHOULD, each numbered rule, and each row of a table that states a rule. Each row of the table names the cases that check the rule, or says why there are none:

| Rule | Cases |
| --- | --- |
| 8.1 rule 2: a short statement of the rule | `case-name`, `other-case` |
| 8.1 rule 3: a short statement of the rule | not checked: needs two modules |

Every case of the file is listed in at least one row. A rule is listed as not checked only if no single program can check it, for example because it needs several files or modules, or because it is a warning, which a case cannot require.

## Checks

Run these from `docs/` after changing a case file:

- `python3 spec/tools/check_cases.py` checks the format above: the names, the `Section:` lines, the comments, and the table of rules covered
- `python3 spec/tools/check_links.py` checks the links

The files are named after the chapters:

| Chapter | Cases |
| --- | --- |
| 1 | [01-lexical-structure.md](01-lexical-structure.md) |
| 2 | [02-syntax.md](02-syntax.md) |
| 3 | [03-types.md](03-types.md) |
| 4 | [04-conversions.md](04-conversions.md) |
| 5 | [05-expressions.md](05-expressions.md) |
| 6 | [06-statements.md](06-statements.md) |
| 7 | [07-declarations.md](07-declarations.md) |
| 8 | [08-java-interop.md](08-java-interop.md) |
| 9 | [09-error-handling.md](09-error-handling.md) |
| 10 | [10-program-execution.md](10-program-execution.md) |
