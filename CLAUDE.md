# CLAUDE.md

このリポジトリでは、JVM 言語 Garlic のコンパイラと標準ライブラリを開発する。言語仕様は `docs/spec/`、設計の理由と計画は `docs/PLAN.md` にある。

## 現状

- 言語仕様書は全 10 章の草案があり、事例集(`docs/spec/cases/`)もある。標準ライブラリの仕様はまだない
- 実装はフェーズ 1 の途中(`docs/PLAN.md` 第 11 章)。コンパイラは `compiler/` にあり、字句解析と構文解析(どちらも `garlic.compiler.syntax`)は仕様書の文法全体を読める。型検査(`check`)とバイトコードの出力(`codegen`)は、トップレベルの関数(既定値・`vararg`・型引数・レシーバのないもの)と `return`、`Int`・`Boolean`・`String` と、それらの配列(ゼロ値で初期化する `Array<T>(n)`、添字、`size`)の引数とローカル変数、`Int` の四則演算、文字列テンプレートと連結、比較、範囲を直接書いた `in`、論理演算、代入、`if`、`when`(`is` の条件を除く)、配列か範囲を回す `for`、`while`、`do`-`while`、`break`、`continue`、`println` だけに対応し、`garlic run`(`cli`)で実行できる。警告は `docs/WARNINGS.md` にある 3 種類だけを出し、`@Suppress` にはまだ対応していない
- コンパイラは Kotlin(JDK 25)で書き、ビルドは Gradle(`./gradlew build`、テストは `./gradlew test`)。`./gradlew installDist` で `compiler/build/install/garlic/bin/garlic` ができる(実行にも JDK 25 が要る)
- Java との速度の比較は `benchmark/` にある(JMH)。`./gradlew :benchmark:jmh` で計測し、結果を `docs/BENCHMARKS.md` に記録する。計測中は、ほかの重い処理を動かさない
- ライセンスは Apache-2.0

## 最初に読むもの

- 言語仕様に関わる作業の前に、仕様書(`docs/spec/`)の該当する章と、その事例集(`docs/spec/cases/`)を読む
- 設計の理由、標準ライブラリ、ツール、ロードマップは、`docs/PLAN.md` の該当する章を読む。仕様書と食い違うときは仕様書に従う
- 仕様書で [Open]、PLAN.md で「仮」「未決」「検討中」と書かれた仕様は、確定していない。実装で必要になったら、自分で決めずにユーザーに確認する

## Garlic は Kotlin ではない

Garlic は Kotlin に似ているが、次の点が違う。Garlic のコード(標準ライブラリ、テスト、サンプル)を書くときは、Kotlin の書き方を持ち込まない。

**構文**

- `if`・`for`・`while`・`when` の条件に括弧を付けない。本体の波括弧は 1 行でも省略しない(`if x > 0 { ... }`、`when x { ... }`)
- 初期化文付き `if` がある(`if val v = users.get(id); v != null { ... }`)
- 条件式の中では、括弧で囲まない限り末尾ラムダを書けない(`if (xs.any { it > 0 }) { ... }`)
- `try` / `catch` / `finally` / `throw` はない。続行不能は `panic(message)`、後始末は `use { }`
- ビット演算は `and` / `or` / `xor` / `shl` / `shr` / `ushr`。`&` 単独の演算子はない
- 文の区切りは Go と同じ自動セミコロン挿入。`else` と `do-while` の `while` は `}` と同じ行に、本体の `{` はヘッダと同じ行に書く。行末が `>` や `*` の二項演算は次の行に続けられない(詳細は `docs/spec/01-lexical-structure.md`)
- 符号なし整数型(`UInt` 等)はない。`Char` は UTF-16 の 1 単位
- 値を使わない式の文はコンパイルエラー(行頭の `+ b` は前の行の続きにならず、エラーになる)

**型**

- `Int` は 64bit(JVM の `long`)。32bit は `Int32`。整数リテラルに `L` 接尾辞は付けない
- `Int` → `Int32` は `toInt32()` で明示する(範囲外なら panic)。`Int32` → `Int` は暗黙
- 算術のオーバーフローは panic。意図的な桁あふれは `&+` / `&-` / `&*`
- 配列は `Array<T>` だけ。`IntArray` などはない。`Array<Int>` は `long[]` でボクシングしない
- 多倍長整数は `BigInt`。リテラルは接尾辞 `n`(`123n`)

**null 安全と Java 相互運用**

- プラットフォーム型(`T!`)はない。アノテーションのない Java の値は `T?`
- Java のコレクション型は完全修飾名(`java.util.List`)で書く。`List` は Garlic の組み込み型

**エラー処理**

- 回復可能な失敗は `Result<T, E>` で返す。伝搬は後置 `?`、変換は `else` 句
- Java の例外は `catching<E> { ... }` で `Result` に変換する

**コレクション**

- Map の添字読み取りは、キーがなければ null ではなくゼロ値を返す(`count[w]++` が書ける)
- 基本型の要素について `T?` を返すメソッド(`getOrNull`、`firstOrNull`、基本型の値の `get` 等)はない。`getOrElse` 等を使う
- List の範囲外の添字は panic
- 二分探索は `lowerBound` / `upperBound` / `partitionPoint`。Kotlin の `binarySearch` のような負の戻り値はない

## 作業のルール

- **1 回の作業は 1 つの機能に絞る**。始める前に、その機能について仕様書と PLAN.md で決まっていない点を列挙し、ユーザーに確認する
- **テストの期待値を勝手に変えない**。テストが失敗したら、まず実装を疑う。期待値(ゴールデンテストの出力を含む)を変えるときは、理由を示してユーザーの承認を得る
- **実装の出力をそのまま期待値にしない**。期待値は仕様書と事例集から導く。仕様書にまだない範囲(標準ライブラリなど)は PLAN.md から導く
- **組み合わせの経路をテストする**。オーバーフロー検査、64bit の添字の変換、null 性の検査は、通常の式だけでなく複合代入(`+=`、`m[key]++`)、添字、分割代入、ラムダの中などの経路でも効いているかを確かめる
- **性能の主張は計測で裏付ける**。「最適化した」と書くときは、JMH の結果か生成したバイトコードを示す
- **新しい API は確かめてから使う**。ClassFile API(`java.lang.classfile`、JDK 24 で正式化)は学習データが少ない。メソッドの有無と引数は JDK 25 のドキュメントかソースで確認する
- **仕様を決めたら仕様書と PLAN.md に記録する**。規則は仕様書に書き、ユーザーと合意した事項は「決定」として日付付きで未決事項の一覧に記録する(決定も後で見直す可能性がある)

## ドキュメント

- ドキュメントは日本語の Markdown でリポジトリ内に書く(`docs/` 以下)。ただし言語仕様書(`docs/spec/`)は英語で書く
- 言語仕様書は規範的な文書であり、PLAN.md より優先する。記法と状態の印(Provisional / Open)は `docs/spec/README.md` に従う
- PLAN.md の章の構成: 概要、設計原則、構文、型、null 安全と Java 相互運用、エラー処理、並行処理、標準ライブラリ、ツール、実装アーキテクチャ、ロードマップ、未決事項とリスク
