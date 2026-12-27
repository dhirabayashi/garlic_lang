# Terms

This list names the section that defines each term of the specification. A term is defined where it is written in italics. The list is informative: the definitions themselves are in the chapters.

`tools/check_terms.py` checks that this list and the chapters agree. Run it from `docs/` after changing a definition: `python3 spec/tools/check_terms.py`. `tools/check_links.py` checks the links between the chapters in the same way.

| Term | Defined in | Notes |
| --- | --- | --- |
| `Result` type | [3.7](03-types.md#37-result) |  |
| applicable | [5.5.3](05-expressions.md#553-applicable-candidates) |  |
| assignable | [5.1.3](05-expressions.md#513-expected-types) |  |
| at least as specific | [5.5.4](05-expressions.md#554-the-most-specific-candidate) |  |
| backing field | [7.6.1](07-declarations.md#761-backing-fields-and-accessors) |  |
| block comment | [1.3](01-lexical-structure.md#13-comments) |  |
| built-in type names | [7.2.3](07-declarations.md#723-imports) |  |
| can have subtypes | [8.4.7](08-java-interop.md#847-types-in-java) | for wildcards in Java types |
| capture | [3.8.3](03-types.md#383-projections) |  |
| captured type | [3.8.3](03-types.md#383-projections) |  |
| character | [1.1](01-lexical-structure.md#11-source-text) |  |
| checked exception | [9.4.2](09-error-handling.md#942-checked-exceptions) |  |
| comments | [1.2](01-lexical-structure.md#12-tokens) |  |
| common supertype | [3.13](03-types.md#313-common-supertype) |  |
| completes abruptly | [5.1.1](05-expressions.md#511-order-of-evaluation) |  |
| completes normally | [5.1.1](05-expressions.md#511-order-of-evaluation) |  |
| components | [7.8](07-declarations.md#78-data-classes) | of a data class |
| condition mode | [2.7.1](02-syntax.md#271-condition-mode) |  |
| constant | [7.6.3](07-declarations.md#763-constants) |  |
| constant expression | [7.6.3](07-declarations.md#763-constants) |  |
| contained | [3.12](03-types.md#312-subtyping) |  |
| continuation tokens | [1.5.2](01-lexical-structure.md#152-automatic-semicolon-insertion) |  |
| contravariant | [3.8.2](03-types.md#382-declaration-site-variance) |  |
| covariant | [3.8.2](03-types.md#382-declaration-site-variance) |  |
| data class | [7.8](07-declarations.md#78-data-classes) |  |
| default package | [7.1.2](07-declarations.md#712-packages) |  |
| definitely assigned | [6.2.3](06-statements.md#623-definite-assignment) |  |
| definitely unassigned | [6.2.3](06-statements.md#623-definite-assignment) |  |
| disjoint | [5.8.1](05-expressions.md#581--and-) |  |
| documentation comment | [1.3](01-lexical-structure.md#13-comments) |  |
| effective visibility | [7.3](07-declarations.md#73-visibility) |  |
| entries | [7.10](07-declarations.md#710-enum-classes) | of an enum class |
| entry point | [10.1.3](10-program-execution.md#1013-the-jvm-method) | of a program |
| erased type | [3.11](03-types.md#311-erasure-and-runtime-types) |  |
| error type | [9.1.1](09-error-handling.md#911-success-type-and-error-type) | of a `Result` type |
| exhaustive | [5.12.2](05-expressions.md#5122-exhaustiveness) |  |
| expected type | [5.1.3](05-expressions.md#513-expected-types) |  |
| expose | [7.3](07-declarations.md#73-visibility) |  |
| expression statement | [6.3.1](06-statements.md#631-permitted-expressions) |  |
| extension function | [7.5.2](07-declarations.md#752-extension-functions) |  |
| fails | [10.4.2](10-program-execution.md#1042-executing-tests) | of a test |
| file class | [8.4.1](08-java-interop.md#841-file-classes) |  |
| final | [7.7.1](07-declarations.md#771-kinds-of-classes) |  |
| fits | [4.1](04-conversions.md#41-terms) |  |
| fixed-width | [4.1](04-conversions.md#41-terms) |  |
| floating-point types | [4.1](04-conversions.md#41-terms) |  |
| getter | [7.6.1](07-declarations.md#761-backing-fields-and-accessors) |  |
| handled | [9.4.2](09-error-handling.md#942-checked-exceptions) | a checked exception |
| hides | [6.2.2](06-statements.md#622-scope) | one declaration hides another |
| in | [3.8.2](03-types.md#382-declaration-site-variance) | an *in* position, for variance |
| inlined parameters | [7.5.6](07-declarations.md#756-inline-functions) |  |
| integer literal expression | [4.2.1](04-conversions.md#421-literal-expressions) |  |
| integer types | [4.1](04-conversions.md#41-terms) |  |
| intersection type | [3.10](03-types.md#310-intersection-types) |  |
| invariant | [3.8.2](03-types.md#382-declaration-site-variance) |  |
| iterator | [6.5.1](06-statements.md#651-for) |  |
| Java declaration | [8.1.1](08-java-interop.md#811-java-declarations) |  |
| Java getter | [8.2.4](08-java-interop.md#824-getters-and-setters) |  |
| JVM name | [8.4.3](08-java-interop.md#843-functions-and-constructors) |  |
| JVM signature | [3.11](03-types.md#311-erasure-and-runtime-types) |  |
| JVM getter | [8.4.4](08-java-interop.md#844-properties) |  |
| JVM setter | [8.4.4](08-java-interop.md#844-properties) |  |
| label | [1.7.3](01-lexical-structure.md#173-labels-and-annotations) |  |
| label reference | [1.7.3](01-lexical-structure.md#173-labels-and-annotations) |  |
| line comment | [1.3](01-lexical-structure.md#13-comments) |  |
| line terminator | [1.1.1](01-lexical-structure.md#111-line-terminators) |  |
| local class | [7.7.1](07-declarations.md#771-kinds-of-classes) |  |
| longest match | [1.2](01-lexical-structure.md#12-tokens) |  |
| main function | [10.1.1](10-program-execution.md#1011-the-function-main) |  |
| maximal | [4.2.1](04-conversions.md#421-literal-expressions) | a maximal integer literal expression |
| module | [7.1.1](07-declarations.md#711-modules) |  |
| most specific | [5.5.4](05-expressions.md#554-the-most-specific-candidate) |  |
| nested class | [7.7.1](07-declarations.md#771-kinds-of-classes) |  |
| non-null | [3.3](03-types.md#33-nullable-types) |  |
| non-null part | [3.3](03-types.md#33-nullable-types) |  |
| null-marked | [8.1.6](08-java-interop.md#816-null-marked-code) |  |
| nullable | [3.3](03-types.md#33-nullable-types) |  |
| nullness annotation | [8.1.4](08-java-interop.md#814-nullness-annotations) |  |
| numeric literals | [1.8.1](01-lexical-structure.md#181-common-rules-for-numeric-literals) |  |
| numeric types | [4.1](04-conversions.md#41-terms) |  |
| open | [7.7.5](07-declarations.md#775-overriding) | of a member. An open class is one declared `open` |
| operation type | [4.5.1](04-conversions.md#451-operand-types-and-result-types) |  |
| out | [3.8.2](03-types.md#382-declaration-site-variance) | an *out* position, for variance |
| overflows | [4.5.2](04-conversions.md#452-integer-arithmetic) |  |
| overrides | [7.7.5](07-declarations.md#775-overriding) |  |
| panic | [9.2.1](09-error-handling.md#921-the-effect-of-a-panic) |  |
| passes | [10.4.2](10-program-execution.md#1042-executing-tests) | of a test |
| plain | [2.1](02-syntax.md#21-notation-and-terminals) | a plain identifier, as opposed to a quoted one |
| parameter position | [8.4.7](08-java-interop.md#847-types-in-java) | for wildcards in Java types |
| position | [8.1.3](08-java-interop.md#813-nullness) | of a type in a Java declaration |
| possibly primitive | [3.1.1](03-types.md#311-primitive-and-reference-types) |  |
| primary constructor | [7.7.2](07-declarations.md#772-constructors) |  |
| primitive types | [3.1.1](03-types.md#311-primitive-and-reference-types) |  |
| projection | [3.8.3](03-types.md#383-projections) |  |
| reached | [6.1.2](06-statements.md#612-reachability) | a point of the program that can be reached |
| reference type | [3.1.1](03-types.md#311-primitive-and-reference-types) |  |
| runtime-available | [3.11](03-types.md#311-erasure-and-runtime-types) |  |
| safe call | [5.4.2](05-expressions.md#542-) |  |
| scope | [7.2.1](07-declarations.md#721-scopes) | the scope of local declarations is given in [6.2.2](06-statements.md#622-scope) |
| secondary constructors | [7.7.2](07-declarations.md#772-constructors) |  |
| setter | [7.6.1](07-declarations.md#761-backing-fields-and-accessors) |  |
| smart cast | [5.10.1](05-expressions.md#5101-principle) |  |
| stable | [5.10.2](05-expressions.md#5102-stable-values) | an expression to which smart casts apply |
| success type | [9.1.1](09-error-handling.md#911-success-type-and-error-type) | of a `Result` type |
| superclass | [7.7.4](07-declarations.md#774-supertypes) |  |
| synthetic property | [8.2.4](08-java-interop.md#824-getters-and-setters) |  |
| target | [6.5.3](06-statements.md#653-break-and-continue) | of `break` and `continue`. The target of an assignment ([6.4.1](06-statements.md#641-targets)) is the left side |
| templates | [1.8.8](01-lexical-structure.md#188-string-templates) | string templates |
| testable | [3.11.1](03-types.md#3111-type-tests) |  |
| tokens | [1.2](01-lexical-structure.md#12-tokens) |  |
| top nesting level | [2.7.1](02-syntax.md#271-condition-mode) |  |
| unchecked | [5.9.2](05-expressions.md#592-as) |  |
| upper bounds | [3.8.1](03-types.md#381-type-parameters-and-bounds) |  |
| used as a statement | [5.11](05-expressions.md#511-if-expressions) |  |
| used as an expression | [5.11](05-expressions.md#511-if-expressions) |  |
| whitespace | [1.2](01-lexical-structure.md#12-tokens) |  |
| with a backing field | [7.6.1](07-declarations.md#761-backing-fields-and-accessors) |  |
| without a backing field | [7.6.1](07-declarations.md#761-backing-fields-and-accessors) |  |
| zero value | [3.9](03-types.md#39-zero-values) |  |
