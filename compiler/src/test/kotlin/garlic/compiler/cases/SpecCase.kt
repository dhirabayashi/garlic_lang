package garlic.compiler.cases

/**
 * 仕様書の事例 1 つ。書式は docs/spec/cases/README.md にある。
 *
 * @property file 事例集のファイル名(例: `01-lexical-structure.md`)
 * @property line 見出しの行番号(1 始まり)
 * @property javaBefore Garlic より先に javac でコンパイルするファイル。印は読まない
 * @property javaAfter Garlic の後に javac でコンパイルするファイル
 */
data class SpecCase(
    val file: String,
    val line: Int,
    val name: String,
    val javaBefore: List<CaseSource>,
    val garlic: CaseSource,
    val javaAfter: List<CaseSource>,
) {
    /** 事例集全体で一意な名前(例: `01-lexical-structure/bom-at-start`) */
    val id: String get() = "${file.removeSuffix(".md")}/$name"
}

/**
 * 事例に含まれるソースファイル 1 つ。
 *
 * @property path ファイルのパス(Garlic は `case.grlc`)
 * @property text ファイルの中身。`<U+XXXX>` などの記法は展開してある
 * @property mdLine [text] の 1 行目が、事例集のファイルの何行目にあるか
 */
data class CaseSource(
    val path: String,
    val text: String,
    val mdLine: Int,
    val expected: Expectations,
)

/** ソースのコメントに書かれた期待値。行番号はソースの中で数え、1 から始まる。 */
data class Expectations(
    /** `// error` の付いた行 */
    val errors: Set<Int> = emptySet(),
    /** `// prints:` の付いた行と、その行が出力する行の並び */
    val prints: Map<Int, List<String>> = emptyMap(),
    /** `// panics` の付いた行 */
    val panics: Int? = null,
    /** `// fails` の付いた行(失敗するテストの 1 行目) */
    val fails: Set<Int> = emptySet(),
)
