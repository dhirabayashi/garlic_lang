package garlic.compiler.cases

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** 期待値は docs/spec/cases/README.md の書式の説明から導いた。 */
class CaseReaderTest {
    private fun case(garlic: String, before: String = "", after: String = ""): SpecCase {
        val markdown = "# Cases\n\n## 1.1 A\n\n### a-case\n\nSection: [1.1](x).\n\n" +
            "$before```kotlin\n$garlic\n```\n$after"
        return CaseReader.read("01-a.md", markdown).single()
    }

    @Test
    fun `名前と位置を読む`() {
        val c = case("fun main() { }")
        assertEquals("01-a/a-case", c.id)
        assertEquals(5, c.line)
        assertEquals("case.grlc", c.garlic.path)
        assertEquals("fun main() { }\n", c.garlic.text)
        assertEquals(10, c.garlic.mdLine)
        assertEquals(Expectations(), c.garlic.expected)
    }

    @Test
    fun `複数の事例を分け、事例でない節は読まない`() {
        val markdown = """
            ## 1.1 A
            ### one
            ```kotlin
            val a = 1
            ```
            ### two
            ```kotlin
            val b = 2
            ```
            ## Rules covered
            | Rule | Cases |
        """.trimIndent()
        assertEquals(listOf("one", "two"), CaseReader.read("01-a.md", markdown).map { it.name })
    }

    @Test
    fun `コードの中の見出しに似た行は見出しではない`() {
        val c = case("val s = \"\"\"\n### not-a-case\n\"\"\"")
        assertEquals("val s = \"\"\"\n### not-a-case\n\"\"\"\n", c.garlic.text)
    }

    @Test
    fun `error の行を読む`() {
        val c = case("val a = 1   // OK\nval b = 007 // error\nval c = 1_  // error: why\nval d = 2 // errors")
        assertEquals(setOf(2, 3), c.garlic.expected.errors)
    }

    @Test
    fun `prints は行末までで、縦棒で行に分ける`() {
        val c = case(
            "fun main() { println(\"// x\") // prints: // x\nf() // prints: 1 | 2\n" +
                "g() // prints: a|b<TAB>c\nh() // prints:  a<U+00A0>b \n}",
        )
        assertEquals(
            mapOf(1 to listOf("// x"), 2 to listOf("1", "2"), 3 to listOf("a|b\tc"), 4 to listOf(" a\u00A0b ")),
            c.garlic.expected.prints,
        )
    }

    @Test
    fun `panics と fails を読む`() {
        assertEquals(2, case("fun main() {\n    f() // panics: why\n}").garlic.expected.panics)
        assertNull(case("fun main() { }").garlic.expected.panics)
        assertEquals(setOf(1), case("test \"a\" { // fails\n}").garlic.expected.fails)
        assertEquals(emptySet(), case("// fails with an exception").garlic.expected.fails)
        val e = assertFailsWith<IllegalArgumentException> { case("f() // panics\ng() // panics") }
        assertEquals("01-a.md:11: // panics が 2 つ以上ある", e.message)
    }

    @Test
    fun `文字の記法を展開する`() {
        assertEquals("val\u00A0b\n", case("val<U+00A0>b").garlic.text)
        assertEquals("\"\uD83D\uDE00\"\n", case("\"<U+1F600>\"").garlic.text)
        // <TAB> を展開するのは prints の中だけ
        assertEquals("List<TAB>\n", case("List<TAB>").garlic.text)
    }

    @Test
    fun `ファイル先頭の BOM と CR LF`() {
        val bom = "// (the file starts with U+FEFF)"
        assertEquals("\uFEFF$bom\nval a = 1\n", case("$bom\nval a = 1").garlic.text)
        val crlf = "// (the lines of this file end with CR LF)"
        assertEquals("$crlf\r\nval a = 1\r\n", case("$crlf\nval a = 1").garlic.text)
    }

    @Test
    fun `Java のブロックを前後に分け、前のブロックの印は読まない`() {
        val c = case(
            "fun f() { }",
            before = "```java\n// file: p/A.java\nclass A { } // error\n```\n\n",
            after = "\n```java\n// file: B.java\nclass B { } // error\n```\n",
        )
        assertEquals("p/A.java", c.javaBefore.single().path)
        assertEquals(Expectations(), c.javaBefore.single().expected)
        assertEquals("B.java", c.javaAfter.single().path)
        assertEquals(setOf(2), c.javaAfter.single().expected.errors)
    }

    @Test
    fun `印や記法の書き間違いは例外になる`() {
        val sources = listOf(
            "f() // Error: why",
            "f() //error",
            "fun main() { } // prints 1",
            "val<U+00a0>b = 1",
            "// (the file begins with U+FEFF)",
            "fun main() { f() // prints: 1\ng() // error\n}",
            "f() // panics\ng() // error",
            "f() // prints: 1",
        )
        for (source in sources) {
            assertFailsWith<IllegalArgumentException>(source) { case(source) }
        }
    }

    @Test
    fun `書式の誤りは例外になる`() {
        fun fails(markdown: String) {
            assertFailsWith<IllegalArgumentException> { CaseReader.read("01-a.md", markdown) }
        }
        fails("### no-block\n")
        fails("### two-blocks\n```kotlin\n```\n```kotlin\n```\n")
        fails("### not-closed\n```kotlin\nval a = 1\n")
        fails("### other-kind\n```kotlin\n```\n```text\n```\n")
        fails("### no-file\n```java\nclass A { }\n```\n```kotlin\n```\n")
        fails("```kotlin\n```\n")
    }
}
