# Garlic 言語 計画書

作成日: 2026-12-12 / ステータス: たたき台

本書で「決定」としている事項も含め、すべての内容は今後の検討で見直す可能性がある。

## 1. 概要

Garlic は Kotlin をベースにした JVM 言語である。Kotlin の書き心地を引き継ぎつつ、次の 3 点で差別化する。

1. **Java 相互運用時の null 安全性を厳格にする**(プラットフォーム型を持たない)
2. **制御構文に Go 風の書き方を部分的に取り入れる**(初期化文付き `if` など)
3. **競技プログラミング由来のマニアックなアルゴリズム・データ構造を標準ライブラリに持つ**

JVM を選ぶ理由は、GC・JIT・既存ライブラリ資産をそのまま使えるからであり、プラットフォームを自作するコストを避けるためである。

### 当面の非目標

- Kotlin とのソース互換・バイナリ互換
- Android、Kotlin Multiplatform、JS/Native ターゲット
- コルーチン、マクロ、アノテーション処理などの大型機能
- 符号なし整数型(Kotlin の `UInt`・`ULong` 等)。符号なしとして扱いたい場面は `ushr` や `toUnsignedString()` 等のメソッドで対応する

## 2. 設計原則

迷ったら Kotlin と同じにする。変えるのは次の表の点に絞り、理由のない違いは増やさない。細かな違いは、仕様書の各章に書く。

| 領域 | Kotlin から引き継ぐもの | Garlic で変えるもの |
| --- | --- | --- |
| 型システム | `T` / `T?`、スマートキャスト、ジェネリクス、型推論 | プラットフォーム型(`T!`)を廃止、`Int` を 64bit にする、算術のオーバーフローを panic にする、配列を `Array<T>` に統一する |
| 宣言 | `val` / `var`、`fun`、`class`、`data class`、`sealed class`、拡張関数、`operator fun` による演算子オーバーロード | `object`・`companion`・委譲は後回し。それまで `Int.MAX_VALUE` や `Stdin` のような名前空間は、コンパイラの組み込みとして提供する |
| 制御構文 | `when`、式としての `if`、ラムダ | `if` / `for` / `while` / `when` の括弧なし・波括弧必須、初期化文付き `if` |
| エラー処理 | 例外の仕組み自体(JVM 互換のため) | 回復可能な失敗は `Result` で返す。`try` / `catch` 構文を廃止 |
| 標準ライブラリ | コレクション等の基本 API | Go 風のコレクション(Map のゼロ値、ボクシングなし)、競プロ由来のデータ構造・アルゴリズムを同梱 |

原則:

- **驚き最小**: Kotlin ユーザーが読んで意味を推測できる構文にする
- **境界で厳格に**: null の曖昧さは Java との境界で必ず明示させる
- **小さく始める**: 最小の言語核を動かしてから機能を足す
- **エラーメッセージで助ける**: Elm や Rust のように、コンパイルエラーでは原因の箇所を示し、直し方の候補を出す

## 3. 構文(Go 風の取り込み)

取り込むのは「括弧なし・波括弧必須」と「初期化文付き `if`」の 2 点。括弧の省略は `if` だけでなく `for`・`while`・`do-while`・`when` のすべてに適用する。Go と違って `while` は廃止せず、Kotlin と同じくループは `for` と `while` の両方を持つ。Go の型システムやインターフェースは取り込まない。

```kotlin
// 条件に括弧は不要、本体の波括弧は必須(1 行でも省略不可)
if x > 0 {
    println("positive")
}

// 初期化文付き if: スコープは if/else の中だけ。スマートキャストも効く
if val v = users.get(id); v != null {
    println(v.name)  // v は非 null として扱える
} else {
    println("missing")
}

// for も括弧なし。範囲やコレクションの反復に使う
for i in 0 ..< n { }
for (i, a) in arr.withIndex() { }   // この括弧は分割代入のもの。オブジェクトを作らない添字ループに変換される

// while / do-while も括弧なし。Go と違って while は残す
while l < r { }
while true { }                      // 無限ループ
do {
    x = next(x)
} while x != 0

// when も括弧なし
when x {
    0 -> println("zero")
    else -> println("other")
}

// 式としての if は Kotlin 同様に残す
val sign = if x >= 0 { 1 } else { -1 }
```

### 条件式の中の末尾ラムダ

括弧を省略すると、条件式の後ろの `{` が本体の始まりなのか、末尾ラムダの始まりなのか区別できない(`while dq.isNotEmpty() { ... }` は「`isNotEmpty` にラムダを渡す呼び出し」とも読める)。そこで Swift と同じく、`if`・`while`・`do-while`・`for`・`when` の条件式(`when` の対象、初期化文付き `if` の初期化文を含む)では、括弧で囲まない限り末尾ラムダを書けないことにする。条件式の後ろに来る最初の `{` は、常に本体の始まりとして解析する。

```kotlin
if xs.any { it > 0 } { }      // コンパイルエラー
if (xs.any { it > 0 }) { }    // 括弧で囲めば書ける
if xs.any({ it > 0 }) { }     // ラムダを括弧の中で渡してもよい
```

### 検討中の候補

- `defer`: スコープ終了時の後処理。JVM では `try/finally` に落とせる
- 多値返却: `fun divmod(a: Int, b: Int): (Int, Int)` のようなタプル型
- `:=` による宣言: `x := 3` を `val x = 3` の省略形にするか

## 4. 型

基本型・文字列・配列・多倍長整数の仕様をまとめる。コレクションは標準ライブラリの章で扱う。

### 整数型

`Int` は 64bit 整数(JVM の `long`)とし、整数リテラルの既定の型も `Int` にする。32bit 整数は別の型 `Int32` として持つ。Go の `int` に近い考え方で、日常的なコードでオーバーフローを意識しなくて済むようにする。

| Garlic の型 | JVM の型 | 用途 |
| --- | --- | --- |
| `Int` | `long` | 既定の整数型。リテラル、ループ変数、`size` などの戻り値 |
| `Int32` | `int` | Java の `int` との対応、メモリを節約したい配列 |
| `Array<Int>` | `long[]` | 既定の整数配列(下記「配列」を参照) |
| `Array<Int32>` | `int[]` | 明示的に選ぶ 32bit 配列 |

```kotlin
val n = 10_000_000_000   // Int(64bit)。L 接尾辞は不要
val xs = Array<Int>(5)   // 要素が 64bit の配列(long[])
val m: Int = list.size() // Java の int(Int32)は Int が求められる場所で暗黙に拡張される
```

境界での変換規則:

- **型の対応と数値の変換は分けて定義する**: Java の `int` は、引数でも戻り値でも型としては常に `Int32` に対応する。`Int` への変換は、次の拡張の規則によって式の中で行われる
- **`Int32` → `Int`(拡張)**: 情報が失われないので、`Int` が求められる場所(`Int` 型の変数・引数への代入、`Int` との混合算術)では暗黙に変換する。`val m = list.size()` のように型を書かない場合、`m` の型は `Int32` になる
- この規則により、Java の `int` を別の Java の `int` 引数に渡す式は変換なしで書ける。`list.get(list.size() - 1)` では `list.size() - 1` が `Int32` のままなので、そのまま `get` に渡せる
- **`Int` → `Int32`(縮小)**: 暗黙には行わず、`toInt32()` で明示させる。`toInt32()` は範囲外なら例外を投げるチェック付き変換(`Math.toIntExact` 相当)とする。Java の `int` 引数に渡すときも同じで、`list.get(i.toInt32())` のように書く。境界で厳格にするという設計原則に合わせた判断である
- **書きにくさの緩和**: よく使う Java API(`List.get`、`String.substring` 等)には、`Int` を受け取る拡張関数を標準ライブラリで用意し、日常のコードで `toInt32()` を書く場面を減らす
- **配列の添字**: JVM の配列は `int` で添字を指定するため、`Int` の添字はコンパイラがチェック付きで 32bit に変換する。配列の長さの上限(約 21 億)は JVM の制約として受け入れる

**`Int32` のリテラルと算術(仮)**

- 型が `Int32` と分かっている場所では、整数リテラルは `Int32` になる。範囲外の値はコンパイルエラーにする(`BigInt` のリテラルと同じ考え方)
- `Int32` 同士の算術の結果は `Int32`(オーバーフロー検査付き)
- `Int32` と `Int` を混ぜた算術では、`Int32` が `Int` に暗黙に拡張され、結果は `Int` になる
- `Array<Int32>` に対する `a[i] += 1` は、`a[i] + 1` が `Int32` になるのでそのまま書ける

```kotlin
val x: Int32 = 5             // Int32
val y = x + 1                // Int32 + リテラル(Int32 として扱う)= Int32
val z = x + 10_000_000_000   // リテラルが Int32 の範囲外なので Int として扱い、結果は Int
```

**オーバーフロー検査**

整数の算術がオーバーフローしたら、デフォルトで例外(panic)にする。Swift と同じ方式である。`toInt32()`・配列の添字・List の範囲外をチェックする方針と揃え、黙って桁あふれするバグを防ぐ。`Int` が 64bit なので、普通のコードでオーバーフローが起きるのはほぼバグのときだけである。

- 検査の対象: `+`、`-`、`*`、単項 `-`、`/`(`Int.MIN_VALUE / -1`)。複合代入(`+=`、`m[key]++` 等)も含む。`Int` と `Int32` の両方に適用する
- 検査しないもの: ビットシフトとビット演算。ゼロ除算はもともと例外になる
- JVM では `Math.addExact` / `Math.multiplyExact` 等で実装する。これらは HotSpot が特別扱いして最適化するため、コストは演算後の分岐 1 つ程度で済む
- 意図的に桁あふれさせたいとき(ハッシュ計算、乱数生成など)は、Swift 式の演算子 `&+`、`&-`、`&*` と、その複合代入 `&+=`、`&-=`、`&*=` を使う
- 全体で検査を無効にするコンパイラオプションは当面持たない。必要な箇所だけ `&+` 等で書く

```kotlin
val big = Int.MAX_VALUE
val x = big + 1                  // 例外(panic)
val h = hash &* 31 &+ c          // 意図的な桁あふれ。検査しない
seed &*= 6364136223846793005
```

`&` は単独では演算子として使わない(ビット演算は Kotlin と同じく `and` / `or` / `xor` と書く)ため、`&&` と `&+` 等は字句解析で区別できる。

懸念点:

- `long[]` は `int[]` の 2 倍のメモリを使う。大きな配列では `Array<Int32>` を選べるようにする
- オーバーフロー検査付きの演算を含むループは、SIMD による自動ベクトル化がされにくくなる可能性がある
- HotSpot は歴史的に `int` のループのほうが最適化(範囲チェック除去、アンロール等)が強かった。JDK 16〜18 前後で、`long` のループを数え上げループとして扱う最適化や範囲チェックの除去が入っている。JDK 25 でどこまで差が残るかを、フェーズ 1 でベンチマークして確認する

### その他の基本型(仮)

| Garlic の型 | JVM の型 | ゼロ値 | 備考 |
| --- | --- | --- | --- |
| `Byte` | `byte` | `0` | Java の `byte[]`(`Files.readAllBytes` 等)は `Array<Byte>` として受け取る |
| `Short` | `short` | `0` | |
| `Float` | `float` | `0.0` | |
| `Double` | `double` | `0.0` | |
| `Boolean` | `boolean` | `false` | |
| `Char` | `char` | `'\u0000'` | UTF-16 の 1 単位(決定。下記「文字列」を参照) |

`Double` と整数の変換:

- `Int` → `Double` は `toDouble()` で明示する。`Int` と `Double` を混ぜた算術は Kotlin と同じく書けて、結果は `Double` になる
- `Double` → `Int` は `toInt()` で、0 方向へ切り捨てる。NaN や範囲外の値は例外(panic)にする。Kotlin(NaN は 0、範囲外は最大・最小値に丸める)とは違うが、縮小変換をチェックする方針に合わせる

### 文字列

`String` は JVM の `java.lang.String` をそのまま使う。

- `Char` は UTF-16 の 1 単位(16bit)とし、`s[i]` は UTF-16 の 1 単位を返す(Java・Kotlin と同じ)。速く、Java との相互運用がそのまま効く。絵文字などは 2 単位に分かれるので、そうした文字を扱うときはコードポイント単位で反復するメソッドを使う(決定)
- 添字と長さは 64bit の `Int` で扱い、内部では `int` に変換する(配列の添字と同じ規則)
- 競技プログラミングなどで ASCII だけを高速に扱いたい場合の、バイト列としての文字列(`ByteString` 等)を持つかは未決

### 配列

配列は `Array<T>` に統一し、Kotlin の `IntArray` のような基本型ごとの配列型は持たない。要素の型に応じて、コンパイラが JVM の配列の種類を選ぶ。`Array<Int>` は Kotlin と違ってボクシングされない。

| Garlic の型 | JVM の型 |
| --- | --- |
| `Array<Int>` | `long[]` |
| `Array<Int32>` | `int[]` |
| `Array<Double>` | `double[]` |
| `Array<Boolean>` | `boolean[]` |
| `Array<String>` 等の参照型 | `String[]` 等 |

```kotlin
val xs = Array<Int>(n)              // long[]。要素はゼロ値で初期化される
val ys = Array<Int>(n) { it * it }  // 初期化関数付き
val zs = arrayOf(1, 2, 3)           // Array<Int>
```

- 配列のサイズは `Int` で指定する。添字と同じく、コンパイラがチェック付きで 32bit に変換する
- 要素の数 `xs.size` の型も `Int` とする
- 要素はゼロ値で初期化する。ゼロ値を持たない型の配列は、初期化関数を渡すか `Array<T?>` にする
- `Array<Int32>` の要素に `Int` を代入するときは、縮小変換の規則どおり `toInt32()` で明示する

**ジェネリックな関数との組み合わせ**

JVM には `long[]` と `Object[]` を共通に扱う手段がない。そのため、基本型で型パラメータを埋めた配列を受け取れるジェネリック関数は、`inline` 関数に限る。

```kotlin
inline fun <T> Array<T>.swap(i: Int, j: Int) { ... }  // Array<Int> も渡せる
fun <T> printAll(a: Array<T>) { ... }                   // Array<Int> を渡すとコンパイルエラー
```

- 標準ライブラリの `sort`、`map`、`lowerBound` などは、インライン展開するか、基本型ごとの版をあらかじめコード生成で用意して対応する
- ユーザー定義の関数については、型引数の組み合わせごとにコンパイラが関数を複製する方式(Rust はコンパイル時に、.NET は値型について実行時の JIT で特化する)は、手間が大きいので採らない
- 将来 JVM にジェネリクスの特化(Project Valhalla で検討中)が入れば、この制限をゆるめる余地がある
- この用途のインライン展開は、性能のためではなく意味上必須である。そのため、性能方針の「上限に近づいたら展開をやめる」は適用しない(性能方針の節を参照)

### 多倍長整数

多倍長整数型 `BigInt` を持つ。JVM 上の実体は `java.math.BigInteger` そのもので、ラッパーは作らない。そのため Java の API との受け渡しに変換は要らない。

**演算子**

Kotlin が `BigInteger` に用意している演算子オーバーロードと同等以上のものを、標準ライブラリの `operator fun` で定義する。

| 種類 | 書き方 | 備考 |
| --- | --- | --- |
| 算術 | `+`、`-`、`*`、`/`、`%`、単項 `-` | `/` は 0 方向への切り捨て、`%` は被除数と同じ符号。`Int` と同じ規則 |
| 複合代入 | `+=`、`-=`、`*=`、`/=`、`%=`、`++`、`--` | |
| 比較 | `==`、`!=`、`<`、`<=`、`>`、`>=` | `==` は値の比較 |
| ビット演算 | `and`、`or`、`xor`、`inv()`、`shl`、`shr` | `Int` と同じく中置関数で書く |
| 混合演算 | `big + 1`、`2 * big` 等 | `BigInt` と `Int` / `Int32` を混ぜて書ける。結果は `BigInt` |

`pow`、`gcd`、`modPow`、`modInverse`、`sqrt`、`abs`、`sign` などはメソッドで提供する。オーバーフローがないため、`&+` 等の演算子は持たない。

**基本型との変換**

| 変換 | 書き方 | 規則 |
| --- | --- | --- |
| `Int` / `Int32` → `BigInt` | `x.toBigInt()` | 情報が失われない。混合演算では自動で変換される |
| `BigInt` → `Int` / `Int32` | `big.toInt()` / `big.toInt32()` | 範囲外なら例外(panic)。`Int` → `Int32` の縮小変換と同じ規則 |
| `BigInt` → `Double` | `big.toDouble()` | 精度が落ちる可能性がある |
| `String` → `BigInt` | `"123".toBigInt()` | `Result<BigInt, ParseError>` を返す。エラー処理の方針に合わせる |

**リテラル**

整数リテラルに接尾辞 `n` を付けると `BigInt` になる(JavaScript の BigInt と同じ書き方)。型が `BigInt` と分かっている場所では接尾辞を省略でき、`Int` の範囲を超える値もそのまま書ける。

```kotlin
val a = 123456789012345678901234567890n    // BigInt
val b: BigInt = 10_000_000_000_000_000_000 // 型から BigInt と分かるので接尾辞は不要
val c = 0xFFFF_FFFF_FFFF_FFFF_FFFFn         // 16 進数も書ける
val d = a * b + 1                           // BigInt と Int の混合演算
val e = 100_000_000_000_000_000_000         // Int の範囲外なのでコンパイルエラー
```

- リテラルの値はクラスの初期化時に 1 回だけ生成し、定数として使い回す。ループの中に書いても毎回パースされない
- Map の値として使えるよう、`BigInt` のゼロ値は `0` とする(`m[key] += big` が書ける)

## 5. null 安全と Java 相互運用

Java から来る値は、null 性を示すアノテーションがない限りすべて `T?` として扱う。`!!` 相当の明示操作なしに非 null 型へは変換できない。

### Java → Garlic の型付け規則

| Java 側の宣言 | Garlic での型 | 備考 |
| --- | --- | --- |
| `@NonNull` / `@NotNull`(JSpecify・JetBrains 等) | `T` | 信頼するアノテーションの一覧はコンパイラ設定で持つ |
| `@Nullable` | `T?` | |
| JSpecify `@NullMarked` スコープ内の無印型 | `T` | JSpecify の意味論に従う |
| アノテーションなし | `T?` | Kotlin との最大の違い |
| `long` | `Int` | null になり得ないため非 null |
| `int` | `Int32` | `Int` が求められる場所では暗黙に拡張される(整数型の節を参照) |
| `byte` / `short` / `float` / `double` / `boolean` / `char` | `Byte` / `Short` / `Float` / `Double` / `Boolean` / `Char` | 基本型の対応表を参照 |
| ジェネリクス引数(`java.util.List<String>`) | `java.util.List<String?>?` | 要素も null 許容(2026-12-25 決定)。緩和策は外部 null 性宣言ファイル等(未決) |

Java のコレクション型は、Garlic でも Java の完全修飾名(`java.util.List` 等)で書く。単に `List` と書いた場合は Garlic の組み込みの `List` を指す。

**型の位置ごとの規則**

null 性は型全体に一律ではなく、型の位置ごとに決める。位置とは、型そのもの、型引数(`List<String>` の `String`)、配列そのものと要素(`String[]` の配列と `String`)、型変数の使用箇所(`T`)などである。各位置について、次の優先順位で null 性を決める。

1. その位置に付いた明示的なアノテーション(`@Nullable`、`@NonNull` 等。配列は `@Nullable String[]`(要素)と `String @Nullable []`(配列そのもの)を区別する)
2. 外部 null 性宣言ファイル、または Kotlin メタデータ
3. JSpecify の `@NullMarked` の文脈。無印の型は非 null とするが、型変数の使用箇所は型引数の null 性を引き継ぐ(JSpecify の仕様どおり)
4. Garlic の既定(`T?`)

### 厳格すぎて書けなくなる問題への対策

- **外部 null 性宣言ファイル**: Java API の null 性を後付けで宣言できる仕組み(TypeScript の `.d.ts` に近い)
- **主要 API の宣言を同梱**: `java.lang`・`java.util`・`java.io`・`java.nio.file` の主要 API は言語側で宣言を用意する
- **境界での明示構文**: `val s = javaObj.name() ?: return` のように扱いを選ばせ、`!!` は警告付きにする

### Kotlin ライブラリの null 性

Kotlin で作られた jar には、型の null 性を記録したメタデータ(`@kotlin.Metadata` アノテーション)が入っている。これを読み取り、Kotlin のライブラリは null 性宣言ファイルなしで正確に型付けする。読み取りには JetBrains の公開ライブラリ(`kotlin-metadata-jvm`)を使う。

### Garlic → Java

- `private` 以外の関数・コンストラクタ・setter の非 null 引数には実行時チェックを挿入する(Kotlin と同様)
- 生成するクラスファイルに JSpecify の `@NullMarked` と `@Nullable` を付与し、Java 側の静的解析でも追えるようにする

### Java から見た Garlic の型

Garlic で書いたライブラリを Java から使うとき、名前・関数・プロパティ・クラスがどう見えるかは仕様書 8.4 で決めた。型の見え方は次のとおり(詳細は仕様書 8.4.7)。

| Garlic の型 | Java から見た型 | 備考 |
| --- | --- | --- |
| `Int` | `long` | Java の `int` は `Int32` |
| `Array<Int>` | `long[]` | |
| `Result<T, E>` | Garlic の標準ライブラリのクラス | Java から扱いやすいメソッドを用意するかは未決 |
| 特化したコレクション | 型ごとの実装クラス | `java.util` のインターフェースは実装しない。`toJavaList()` 等で変換して渡す(2026-12-27 決定) |
| `BigInt` | `java.math.BigInteger` | 変換不要 |

## 6. エラー処理

回復可能な失敗は戻り値の `Result<T, E>` で表し、例外はバグ・続行不能な状態に限る。Java のチェック例外のように `throws` を宣言させることはせず、失敗し得ることは戻り値の型で示す。

| 種類 | 例 | 表し方 |
| --- | --- | --- |
| 想定内の失敗 | パースの失敗、ファイルがない、入力が不正 | `Result<T, E>` を返す |
| 値がないだけ | 空かもしれない文字列のリストの `firstOrNull()` | `T?` を返す。基本型の値では、代わりに既定値を渡すメソッドを使う(標準ライブラリの章を参照) |
| バグ・続行不能 | 添字の範囲外、算術や `toInt32()` のオーバーフロー、`!!` の失敗 | 例外(Go の `panic` に相当)。捕まえない前提 |

### panic と後始末

- 続行不能を表すには、標準関数 `panic(message)` を呼ぶ。JVM 上では Garlic 専用の非チェック例外 `PanicException` を投げる。Java の特定の例外を投げる必要がある場合(Java のインターフェースを実装するときなど)は、`panic(exception)` で例外オブジェクトを渡す。渡した例外は包まずにそのまま投げる
- 桁あふれや範囲外の添字など、言語の操作が起こす panic は、`ArithmeticException` や `IndexOutOfBoundsException` のような Java の標準の例外を使う(対応は仕様書 9.2.3 の表)
- `throw` 文は持たない
- `try` / `catch` / `finally` を持たないため、ファイルなどの後始末には、Kotlin と同じ `use { }`(`AutoCloseable` を受け取り、ブロックを抜けるときに必ず閉じる関数)を使う。フェーズ 2 から用意する
- `defer` はフェーズ 4 の候補とし、前倒ししない。`close()` を持たないものの後始末は `AutoCloseable { lock.unlock() }.use { }` のように書く

```kotlin
Files.newBufferedReader(p)!!.use { reader ->     // 注釈のない Java の戻り値は T? なので !! を付ける
    ...
}   // 例外(panic)で抜けても閉じられる
```

### `Result` 型

`Result<T, E>` は成功 `Ok<T>` と失敗 `Err<E>` からなる。Kotlin 標準の `Result` と違い、失敗の型 `E` を型引数で持つ。`E` を sealed class にすれば、`when` で失敗の種類を網羅できているかをコンパイラが検査できる。

```kotlin
sealed class ConfigError {
    data class NotFound(val path: String) : ConfigError()
    data class Invalid(val line: Int) : ConfigError()
}

// parseHeader と parsePort は Result<..., ConfigError> を返す
fun loadConfig(path: String): Result<Config, ConfigError> {
    // readFile は Result<String, IOError> を返すので、エラーの型を変換してから返す
    val text = readFile(path) else { return Err(ConfigError.NotFound(path)) }
    val host = parseHeader(text)?.host   // Err なら返し、Ok なら Header の host を取り出す
    val port = parsePort(text)?          // Err ならそのまま呼び出し元へ返す
    return Ok(Config(host, port))
}
```

### 後置 `?` によるエラーの伝搬

後置 `?` は Rust と同様に、`Err` ならその場で関数から返す。null 安全の `?.` と記号を共有するため、意味は左辺の型で決める。

- 後置 `?` は `Result` 型の式にだけ書ける。`Err` なら関数から返す。関数の戻り値は `Result` 型で、エラーの型はその関数のエラーの型のサブタイプでなければならない。それ以外の変換はせず、`else` 句で明示的に変換する
- 返る先は、ラベルなしの `return` と同じ。`forEach` のような `inline` 関数に渡したラムダの中では外側の関数から返り、`return` を書けないラムダではコンパイルエラーになる
- `?.` は左辺の型で意味が決まる
    - `T?` なら従来どおりの安全呼び出し(null なら式全体が null)
    - `Result` ならエラーを返したうえでメンバーを呼ぶ
- `Result` は null にならない型なので、`Result` に対する安全呼び出しは元々意味がない。そのため 2 つの意味は衝突しない
- `Result?` のように両方が重なる型に `?` を使うとコンパイルエラーにする

どちらの `?` も「失敗や欠損ならそこで打ち切る」という意味でそろう。打ち切る範囲は、null なら式、`Result` なら関数である。

```kotlin
val name = user?.name ?: "anonymous"     // user は T? なので安全呼び出し
```

### 失敗時に処理を挟む

エラーを変換して返したい場面や、その場で処理したい場面では、次の書き方を使う。

```kotlin
// else 句: Err のときだけ実行する。it はエラーの値
// (parseNumber は、行番号 line を持つエラーを返す別の関数とする)
val port = parseNumber(text) else { return Err(ConfigError.Invalid(it.line)) }

// Go 風の if でその場で処理する
if val r = loadConfig("app.conf"); r is Err {
    println("failed: ${r.error}")
    return
}

// when で網羅的に処理する
when val r = loadConfig("app.conf") {
    is Ok -> start(r.value)
    is Err -> when r.error {
        is ConfigError.NotFound -> ...
        is ConfigError.Invalid -> ...
    }
}
```

### Java の例外の扱い

Garlic は `try` / `catch` 構文を持たない。Java の例外は、標準関数 `catching` で境界で `Result` に変換する。

```kotlin
// 注釈のない Java の戻り値は T? なので、!! を付ける
val r: Result<String, IOException> = catching<IOException> { Files.readString(p)!! }
```

- `E` のインスタンスである例外だけを `Err` にし、ほかの例外はそのまま伝える。`RuntimeException` や `Throwable` を書けば panic も受け止められるが、ふつうのエラー処理には使わない
- チェック例外を宣言した Java のメソッドやコンストラクタを、その例外を受け止める `catching` の外で使うと警告を出す(同じ例外を宣言した Java のメソッドの実装の中を除く)。設定でエラーにもできる
- 非チェック例外(`RuntimeException` 系)はバグ扱いとし、検査しない
- 失敗し得る標準ライブラリの API は、原則 `Result` か `T?` を返す。よく使う Java API の代わりになる関数を `Result` で用意し、`catching` を書く機会を減らす

## 7. 並行処理: `go` とチャネル(検討中)

JDK 21 以降の仮想スレッドを使い、Go の `go` 文・チャネル・`select` に相当するものを提供する。Go 風の路線で最も Go らしさが出る機能である。

```kotlin
val ch = Channel<Int>(capacity = 10)
go {
    for i in 0 ..< 100 {
        ch.send(i)
    }
    ch.close()
}
for x in ch {          // close されるまで受信する
    println(x)
}
```

- `go { }` は仮想スレッドを 1 つ起動する。起動のコストが小さいので大量に起動してよい
- `Channel<T>` は基本型に特化し、ボクシングなしで送受信できるようにする
- 複数のチャネルを待つ `select` は、言語の構文にするか関数にするかを検討する

## 8. 標準ライブラリ

基本 API(コレクション、文字列、入出力)に加え、競技プログラミングで使われるデータ構造・アルゴリズムを標準で持つ。言語の用途を競プロに限定するわけではなく、「普通の言語なら外部ライブラリになるものが最初から入っている」ことを個性とする。

| 分類 | 内容の例 |
| --- | --- |
| 基本 | コレクション、文字列、入出力、範囲 |
| 整数・数論 | `ModInt`、`powMod`、`gcd` / `lcm`、二項係数、篩、素因数分解 |
| コレクション拡張 | Deque(添字アクセス可能な循環バッファ)、TreeMap・TreeSet・TreeMultiset、PriorityQueue、二分探索(`lowerBound` / `upperBound` 等、下記) |
| データ構造 | BitSet(シフト演算付き、下記)、Fenwick 木、セグメント木、遅延セグメント木、Union-Find |
| グラフ | BFS、Dijkstra、トポロジカルソート、強連結成分分解、最大流 |
| 文字列 | Z-algorithm、Suffix Array、LCP、ローリングハッシュ |
| その他 | 畳み込み(NTT)、行列累乗、座標圧縮 |

標準ライブラリ自体はできるだけ Garlic で書き、言語機能の検証にも使う。

### コレクション

コレクションの使い心地は Go に寄せる。Map・List・Set に共通する方針は次の 3 点である。

- `Int` などの基本型を要素・キー・値にしても、ボクシングもアンボクシングも起きない
- 添字で書けるのは読み取り・代入・複合代入(`m[key]++`、`xs[i] += 1` 等)だけで、それ以外の操作はメソッドで行う
- 基本型の要素について `T?` を返すメソッドは持たない。`T?` はボクシングが必要になるためで、`getOrElse` や `firstOrElse` のように既定値を渡す形で代わりにする

#### Map

添字での読み取りは、キーがなければ null ではなく値の型のゼロ値を返す。

```kotlin
val count = MutableMap<String, Int>()
for w in words {
    count[w]++                    // 未登録なら 0 から数える
}
println(count["garlic"])          // 未登録なら 0。null にはならない
count["garlic"] += 10

if count.contains("garlic") { }   // 登録の有無を区別したいときはメソッドで
count.remove("garlic")
val n = count.getOrElse("garlic") { -1 }
```

**ゼロ値**

| 値の型 | ゼロ値 |
| --- | --- |
| `Int`、`Int32`、`Double` 等の数値型 | `0` |
| `Boolean` | `false` |
| `String` | `""` |
| `BigInt` | `0` |
| `T?`(null 許容型) | `null` |
| それ以外の型(クラス、コレクション等) | なし(下記) |

ゼロ値を持たない型を値にした Map では、添字での読み取りをコンパイルエラーにする(代入はできる)。代わりに `get(key)`(`V?` を返す)や `getOrPut(key) { ... }` を使う。`Map<String, MutableList<Int>>` で未登録キーに空リストを返すと、`m[key].add(x)` がどこにも保存されずに消えるためである。

#### List

範囲外の添字はゼロ値ではなく例外(panic)にする。Go のスライスと同じ扱いで、範囲外アクセスはバグとみなす。

```kotlin
val xs = MutableList<Int>()       // 内部は long[] の可変長配列。ボクシングなし
xs.add(3)
xs[0]++                           // 添字での複合代入
val last = xs.lastOrElse { 0 }    // Int? を返す lastOrNull は持たない
println(xs[5])                    // 範囲外は例外
```

#### Set

添字は持たず、操作はすべてメソッドで行う。

```kotlin
val seen = MutableSet<Int>()      // 内部は long のオープンアドレス法ハッシュセット
seen.add(42)
if seen.contains(42) { }
```

#### Deque

両端への追加・削除と、添字による高速なランダムアクセスを両立した `MutableDeque<T>` を標準で持つ。Java の `java.util.ArrayDeque` は添字アクセスができないため使わず、Kotlin の `ArrayDeque` に相当するものを用意する。

- 内部は循環バッファ(リングバッファ)。両端への追加・削除は償却 O(1)、添字アクセスは O(1)
- `MutableList<T>` の一種として扱い、List を受け取る関数にそのまま渡せる
- 添字の扱いは List と同じ。範囲外は例外(panic)で、`dq[i]++` 等の複合代入も書ける
- 空のときの `removeFirst()` / `removeLast()` は例外にする。基本型の要素に `T?` を返す `removeFirstOrNull()` は持たず、空かどうかは `isEmpty()` で確かめる
- 基本型の要素への特化は List と同じ。`MutableDeque<Int>` は `long[]` の循環バッファになり、ボクシングは起きない

```kotlin
val dq = MutableDeque<Int>()
dq.addLast(1)
dq.addFirst(0)
dq[1] += 10                       // 添字で O(1) アクセス
while dq.isNotEmpty() {
    val x = dq.removeFirst()
}
```

#### TreeMap・TreeSet・TreeMultiset

キーの順序を保つ `TreeMap<K, V>`、`TreeSet<T>`、重複を許す `TreeMultiset<T>` を標準で持つ。いずれも部分木のサイズを持つ平衡二分探索木で実装し、順序による探索に加えて「k 番目の要素」を O(log n) で取り出せるようにする。

基本型の要素について `T?` を返さないという方針と、`floor` / `ceiling` のような「なければ null」の API は相性が悪い。そこで順序による探索は、List の二分探索と同じく**添字(順位)を返す**形にそろえる。

| 操作 | TreeSet / TreeMultiset | TreeMap | 計算量 |
| --- | --- | --- | --- |
| 追加・削除・存在確認 | `add(x)` / `remove(x)` / `contains(x)` | `m[k] = v` / `remove(k)` / `contains(k)` | O(log n) |
| 順位の探索 | `lowerBound(x)` / `upperBound(x)`(なければ `size`) | 同左(キーで探索) | O(log n) |
| k 番目の取り出し | `s[i]` | `keyAt(i)` / `valueAt(i)` | O(log n) |
| 端の要素 | `first()` / `last()`(空なら例外) | `firstKey()` / `lastKey()` | O(log n) |
| 個数 | `count(x)`(Multiset のみ) | — | O(log n) |

```kotlin
val s = TreeSet<Int>()
s.add(5); s.add(1); s.add(9)

val i = s.lowerBound(4)            // 5 の順位 = 1
if i < s.size {
    println(s[i])                  // 4 以上の最小値 = 5 (C++ の lower_bound に相当)
}
val c = s.ceilingOrElse(10) { -1 } // 簡易版: なければ既定値

val ms = TreeMultiset<Int>()
ms.add(3); ms.add(3)
ms.remove(3)                       // 1 個だけ削除。count(3) は 1
ms.removeEvery(3)                  // すべて削除(Kotlin の removeAll と意味がぶつかるため別名にする)

val tm = TreeMap<String, Int>()
tm["b"]++                          // Map と同じくゼロ値から数える
```

- `TreeMap` の添字の扱いは通常の Map と同じ(未登録キーはゼロ値、`m[k]++` が書ける)
- `TreeSet` / `TreeMultiset` の `s[i]` は読み取り専用。代入すると順序が壊れるため、コンパイルエラーにする
- 便利関数として `floorOrElse` / `ceilingOrElse` / `lowerOrElse` / `higherOrElse` も用意する
- 順序は、基本型なら自然な順序、参照型なら `Comparable` か、生成時に渡す比較関数で決める。降順にしたいときは `TreeSet<Int>(descending = true)` のように指定し、比較用のラムダによるボクシングを避ける
- 実装はノードをオブジェクトにせず、キー・子・部分木サイズを基本型の配列で持つ。木の種類(AVL 木、赤黒木、treap 等)は実装時にベンチマークで選ぶ

#### PriorityQueue

二分ヒープによる `PriorityQueue<T>` を標準で持つ。Java の `java.util.PriorityQueue` は要素をボクシングするため使わない。

- 既定は最小値から取り出す(Java・Python と同じ)。最大値からにしたいときは `PriorityQueue<Int>(descending = true)` とする
- 空のときの `first()` / `removeFirst()` は例外にする。基本型の要素に `T?` を返すメソッドは持たない
- 優先度と値を別々に持つ `PairPriorityQueue<P, V>` も用意する(名前は仮)。Dijkstra 法の「(距離, 頂点)」のような組を、オブジェクトを作らずに扱える。JVM でも Kotlin でも、型引数の数だけが違う同名のクラスは同じパッケージに置けないため、`PriorityQueue` とは別の名前にする
- 優先度の更新(decrease-key)は持たない。古い要素を取り出したときに読み飛ばす使い方を前提にする

```kotlin
val pq = PairPriorityQueue<Int, Int>()   // 優先度: 距離、値: 頂点。どちらも long[] で持つ
pq.add(0, start)
while pq.isNotEmpty() {
    val d = pq.firstPriority()
    val v = pq.firstValue()
    pq.removeFirst()
    if d > dist[v] { continue }       // 古い要素は読み飛ばす
    ...
}
```

#### BitSet

シフト演算に対応した固定長のビット列 `BitSet` を持つ。C++ の `std::bitset` に相当するもので、Java の `java.util.BitSet`(シフト演算がなく、サイズが自動で伸びる)は使わない。

```kotlin
val b = BitSet(1000)          // 1000 ビット。内部は long[]
b[3] = true                   // 添字で読み書き
val c = (b shl 5) or b        // 新しい BitSet を返す
println(c.count())            // 立っているビットの数

// 部分和 DP: dp |= dp << a を、新しい BitSet を作らずにその場で計算する
val dp = BitSet(s + 1)
dp[0] = true
for a in items {
    dp.orShl(a)
}
```

- サイズは生成時に固定する。添字の範囲外は例外(panic)にする
- 演算子は整数と同じく、中置関数の `and` / `or` / `xor` / `shl` / `shr` と `inv()` で書く。これらは新しい `BitSet` を返す
- `shl` はビットを添字の大きい方へずらす(C++ と同じ向き)。範囲外に出たビットは捨てる
- サイズの違う `BitSet` 同士の演算は例外にする。`inv()` やシフトの後は、サイズを超える部分のビットを毎回切り落とす
- ループの中で新しい `BitSet` を作らずに済むよう、その場で書き換えるメソッドを用意する。`andWith(b)` / `orWith(b)` / `xorWith(b)` / `shlInPlace(k)` / `shrInPlace(k)` / `invInPlace()` と、よく使う組み合わせの `orShl(k)`(`a |= a << k`)/ `orShr(k)` である
- 集計: `count()`、`any()`、`none()`、`all()`、立っているビットを順に辿る `nextSetBit(i)` など。`count()` は `Long.bitCount` を使い、CPU の popcount 命令で動く

性能について:

- `and` / `or` / `xor` は `long[]` の単純なループなので、JIT の自動ベクトル化(SIMD 化)が効く見込みがある
- シフトは隣の要素とのビットのやり取りがあり、ベクトル化されにくい可能性がある。ベンチマークで確認する
- JDK 25 の Vector API は incubator(試験的な機能)なので、当面は依存しない

#### ボクシングなしの実装

- `Map` / `List` / `Set` は `java.util` のコレクションではなく Garlic の組み込み型とする。読み取り専用と変更可能の区別は Kotlin と同じ
- 型引数の組み合わせごとに、コンパイラが特化した実装クラスを選ぶ。たとえば `MutableMap<Int, Int>` は `long` → `long` のオープンアドレス法ハッシュマップ、`MutableList<Int>` は `long[]` の可変長配列になる
- 特化する型は次のとおりとし、実装クラスはコード生成で作る
    - 要素と値(List・Deque・Set・TreeSet・TreeMultiset・PriorityQueue の要素、Map・TreeMap・PairPriorityQueue の値): `Int`・`Int32`・`Double`・`Boolean`・参照型
    - キーと優先度(Map・TreeMap のキー、PairPriorityQueue の優先度): `Int`・`Int32`・参照型。順序で並べる TreeMap と PairPriorityQueue では `Double` も含む
- ハッシュ表(Map・Set)のハッシュ関数には、プログラムの起動ごとに変わる乱数のシードを混ぜる。ハッシュ値が衝突するように作った入力で極端に遅くされる攻撃(競技プログラミングの撃墜などで実際に使われる)を防ぐため
- `fun <T> f(xs: List<T>)` のような非 `inline` のジェネリック関数に `List<Int>` を渡すと、共通のインターフェース経由で値をやり取りするため、その中ではボクシングが起きる。ボクシングを避けたい関数は、配列と同じく `inline` にする
- `map` や `filter` などのラムダを受け取るメソッドはコンパイラがインライン展開し、ラムダの呼び出しでもボクシングが起きないようにする(Kotlin の `inline` 関数と同じ考え方)
- Java のコレクションとの変換は `toJavaMap()` / `toJavaList()` / `toJavaSet()` と、その逆向きの変換で明示的に行う。この変換ではボクシングが起きる

**ボクシングなしを保証する範囲**

- 保証するのは、上の特化一覧にある型の組み合わせを、具体的な型(`MutableMap<Int, Int>` 等)か `inline` 関数の中で使う場合である
- 次の場合はボクシングが起きる。どれも使えるが、ボクシングなしは保証しない
    - 特化一覧にない型の組み合わせ(`Map<Double, Int>` や `Map<Boolean, Int>` のキー等)。ボクシングありの汎用実装になる
    - 非 `inline` のジェネリック関数の中での操作
    - Java のコレクションとの変換

### 二分探索

C++ の `lower_bound` / `upper_bound` に相当する関数を標準で持つ。Kotlin や Java の `binarySearch` は「見つからなければ `-(挿入位置) - 1`」という分かりにくい値を返すため、Garlic では使いやすい形に置き換える。

**ソート済みの List・配列・Deque に対する探索**

| 関数 | 返す値 |
| --- | --- |
| `xs.lowerBound(x)` | `xs[i] >= x` となる最初の添字 `i`。なければ `xs.size` |
| `xs.upperBound(x)` | `xs[i] > x` となる最初の添字 `i`。なければ `xs.size` |
| `xs.partitionPoint { pred }` | `pred` が偽になる最初の添字。`xs` の前半で `pred` が真、後半で偽である前提 |

- 戻り値はいつも `Int` の添字で、`T?` は返さない。ボクシングも起きない
- 比較方法を変えたいときは `lowerBound(x, comparator)` や `lowerBoundBy(x) { it.key }` を使う
- `xs` がソートされていない場合の結果は未規定とする。ソート済みかどうかの検査は O(n) かかるため行わない
- 添字アクセスが O(1) の型(List・配列・Deque)にだけ用意する

```kotlin
val xs = listOf(1, 3, 3, 5, 8)
xs.lowerBound(3)                     // 1
xs.upperBound(3)                     // 3
xs.upperBound(3) - xs.lowerBound(3)  // 3 の個数 = 2
xs.partitionPoint { it < 5 }         // 3
```

**値の範囲に対する探索(答えで二分探索)**

配列を持たず、整数や実数の範囲そのものを探索する関数も用意する。

| 関数 | 返す値 |
| --- | --- |
| `binarySearchFirst(lo, hi) { pred }` | 半開区間 `[lo, hi)` で `pred` が真になる最小の整数。なければ `hi`。`pred` は偽から真へ一度だけ変わる前提 |
| `binarySearchLast(lo, hi) { pred }` | 半開区間 `[lo, hi)` で `pred` が真になる最大の整数。なければ `lo - 1`。`pred` は真から偽へ一度だけ変わる前提 |
| `binarySearchReal(lo, hi, iterations = 100) { pred }` | `Double` の区間で `pred` が真になる境界の近似値 |

- `pred` が前提どおりに変わらない場合の結果は未規定とする
- 制限: 半開区間で表すため、`Int.MAX_VALUE` 自体は探索の対象にできない。また `binarySearchLast` は見つからないとき `lo - 1` を返すため、`lo` は `Int.MIN_VALUE` より大きい必要がある(`lo = Int.MIN_VALUE` なら例外)。`Int` の全域を探索する場面はまれなので、この制限を受け入れる
- 中点は `lo + ((hi &- lo) ushr 1)` で計算する。`hi - lo` を符号なしの差として扱うため、区間が `Int` のほぼ全域(`lo = Int.MIN_VALUE`、`hi = Int.MAX_VALUE`)でも桁あふれしない。足し算の結果は `hi` 以下なので `+` も桁あふれしない

```kotlin
// x * x >= n となる最小の x
val r = binarySearchFirst(0, 3_000_000_000) { it * it >= n }
```

### 標準入出力

入力は何もしなくても高速に読めるようにし、出力はアノテーションを付けたときだけバッファリングする。Java の `Scanner` は遅いため、標準の `read` 系関数は Garlic 独自の実装にする。

**入力: 組み込みの高速スキャナ**

標準入力をバイト単位のバッファ(64KiB 程度)で読み、数値は文字列を経由せずバイト列から直接組み立てる。

| 関数 | 読むもの |
| --- | --- |
| `readInt()` / `readInt32()` / `readDouble()` / `readBigInt()` | 空白区切りの次の数値 |
| `readString()` | 空白区切りの次の単語 |
| `readLine()` | 次の 1 行(改行は含まない) |
| `readInts(n)` / `readDoubles(n)` / `readStrings(n)` | n 個まとめて読み、`Array` で返す |

```kotlin
val n = readInt()
val a = readInts(n)       // Array<Int>(long[])。ボクシングなし
val s = readString()
```

- 入力の終わりや形式の誤りは例外(panic)にする。入力が信頼できる前提の簡潔さを優先する
- 入力の誤りを回復可能な失敗として扱いたい場合は、`Result` を返す版(`Stdin.tryReadInt()` 等)を使う
- 文字列は UTF-8 として読む
- 同じプログラムの中で `System.in` を直接読むと、バッファに先読みした分とずれる。`System.in` は Garlic のスキャナを通す入力ストリームに差し替えて、ずれを防ぐ

**出力: アノテーションでバッファリング**

`print` / `println` は、デフォルトでは Kotlin と同じく `System.out` にそのまま書く。出力をためてまとめて書きたいときだけ、`main` 関数に `@BufferedOutput` を付ける。付けると、`main` の実行中の出力を大きなバッファにため、`main` の終了時などにまとめて出力する(詳細は仕様書第 10 章)。利用者が `PrintWriter` で包んだり、最後に `flush` を呼んだりする必要はない。

```kotlin
@BufferedOutput
fun main() {
    val n = readInt()
    for i in 0 ..< n {
        println(i)      // バッファにためる
    }
}                       // 終了時にまとめて出力される
```

- `@BufferedOutput` は `main` 関数にだけ付けられる。ほかの関数に付けるとコンパイルエラーにする
- コンパイラが `main` の呼び出しを包み、正常終了・例外(panic)・`System.exit` のどの場合も終了前にバッファを出力する。`main` が終わった後にほかのスレッドが書く出力はためない。例外のときも、それまでの出力が失われないようにする。念のため JVM のシャットダウンフックでも出力する
- `System.out` も同じバッファを使う `PrintStream` に差し替え、Java のライブラリが書いた出力と順序が入れ替わらないようにする。`System.err` はバッファリングしない
- 数値は文字列を作らずに、数字のバイト列を直接バッファへ書く

**対話的なプログラムへの配慮**

バッファリング中に「質問を出力してから入力を待つ」と、質問が表示されずに止まって見える。そこで `@BufferedOutput` を付けた場合は、**入力のバッファが空になり、新しい入力を待つ直前に出力をフラッシュする**(C++ の `cin.tie` に近い仕組み)。

- 入力がまとめて与えられる場合は、64KiB ごとの読み込み時にしかフラッシュされないので、速度はほぼ落ちない
- 対話的な場合は入力を待つたびにフラッシュされるので、質問が必ず先に表示される

### 開発補助の関数

**`dbg(式)`**

Rust の `dbg!` と同じく、式のソースコードと値を標準エラーに出力し、値をそのまま返す。コンパイラが式のソース文字列を埋め込む。

```kotlin
val x = dbg(a + b) * 2    // [main.grlc:12] a + b = 5
```

**`assert` の式の分解表示**

`assert` が失敗したとき、式を構成する各部分の値を表示する(Groovy や Kotlin の power-assert と同じ仕組み)。コンパイラが式の構造を知っているからこそできる。

```
assert(a + b == c)
       | | | |  |
       1 3 2 |  5
             false
```

**`measure { }`**

ブロックの実行時間を標準エラーに出力し、ブロックの値を返す。ラベルは省略できる。

```kotlin
val result = measure("sort") { xs.sorted() }   // [sort] 12.3 ms
measure { solve() }                            // [main.grlc:20] 45.6 ms
```

### Yes / No 出力関数(ギャグ枠)

標準出力に `Yes` や `No` を出すだけの組み込み関数を持つ。import なしで使える。言語の用途を競プロに限定しないという方針とは別の、遊び心としての機能である。

関数名の大文字・小文字が、そのまま出力の大文字・小文字になる。関数名は先頭小文字という命名規則をわざと破っている点も含めてギャグとする。

| 関数 | 出力 |
| --- | --- |
| `Yes()` / `No()` | `Yes` / `No` |
| `YES()` / `NO()` | `YES` / `NO` |
| `yes()` / `no()` | `yes` / `no` |
| `YesNo(cond)` | `cond` が真なら `Yes`、偽なら `No` |
| `YESNO(cond)` | `cond` が真なら `YES`、偽なら `NO` |
| `yesno(cond)` | `cond` が真なら `yes`、偽なら `no` |

```kotlin
YesNo(a + b == c)     // Yes または No を出力して改行
if n < 0 {
    NO()
    return
}
```

- どれも出力の後に改行する
- 命名規則の警告(lint)の対象から外す

## 9. ツール

言語を使うためのツール群(REPL、ビルドツール、IDE 対応、フォーマッタ、テスト)の方針をまとめる。

### REPL

JShell ほどではないが、入力補完ができる程度の REPL を `garlic repl` で提供する。

| 機能 | 実現方法 |
| --- | --- |
| 行の編集・履歴・複数行の編集 | JLine 3 を使う(JShell も内部で JLine を改造したものを使っている) |
| 逐次の実行 | 入力 1 つを 1 つのクラスにコンパイルし、自前のクラスローダーで読み込んで実行する。前に定義した変数は、前のクラスの静的フィールドとして参照する |
| 式の結果表示 | `res0: Int = 3` のように型と値を表示する |
| 複数行の入力 | 波括弧が閉じていなければ続きの行を待つ。パーサが「入力が途中で終わった」ことを判定する |
| 再定義 | 同じ名前を定義し直したら、新しい定義で古いものを隠す。JShell のように依存する定義まで作り直すことはしない |
| 入力補完 | 変数名・関数名、`.` の後のメンバー、Java のクラス名を補完する |
| 例外への対応 | 例外が起きても REPL は終了せず、スタックトレースを短くして表示する |
| コマンド | `:type 式`、`:load ファイル`、`:reset`、`:help` など |

**入力補完とコンパイラの設計**

補完する時点のコードは、たいてい文法的に壊れている(`xs.` で止まっているなど)。そのため、パーサはエラーから回復して残りを解析し続け、型検査も途中までの情報で型を出せる必要がある。これはエディタ支援(LSP)とまったく同じ要件なので、フロントエンドは最初から「壊れたコードでもできるところまで解析する」作りにする。後から付け足すと作り直しになりやすいため、フェーズ 0 のパーサ設計の段階で取り入れる。

**Garlic 固有の注意点**

- 標準入力の高速スキャナと JLine が、どちらも端末からの入力を読もうとして取り合う。入力を実行している間は JLine が端末を手放す
- `@BufferedOutput` は REPL では無視する

### ビルドツールと IDE

ビルドツールも IDE 対応も自前では作り込まず、既存の仕組みに乗って段階的に揃える。

**ビルドツール**

| 段階 | 内容 | 時期 |
| --- | --- | --- |
| 1. 自前の簡易 CLI | `garlic run file.grlc` / `garlic build src/`。依存ライブラリは `-cp` で渡す | フェーズ 0〜1 |
| 2. Gradle プラグイン | `src/main/garlic` をコンパイルするタスクを追加する。依存解決・テスト・jar 作成は Gradle に任せる | フェーズ 2 |
| 3. Maven プラグイン | 需要があれば作る | 未定 |

- 独自のパッケージマネージャーは作らない。Maven Central からの依存解決は Gradle に任せる。1 ファイルのスクリプトで依存を使う簡易の仕組み(Kotlin スクリプトの `@file:DependsOn` に相当)は後で検討する
- Java と Garlic が同じプロジェクト内で互いに参照し合う形(Kotlin の joint compilation)は、当面対応しない。Garlic のコンパイラが Java のソースを解析する必要があり、手間が大きいためである。Garlic から Java(コンパイル済みのクラスや jar)を呼ぶ一方向に限る

**IDE**

主な開発環境は IntelliJ IDEA とし、IDEA での対応を早い段階から進める。言語機能(エラー表示・補完・ジャンプ等)は LSP サーバーに一本化し、IDEA では Red Hat の無料プラグイン LSP4IJ 経由で使う。IDEA 専用のプラグインは、LSP ではまかなえないデバッガと実行構成だけを受け持つ薄いものにする。

| 時期 | やること | IDEA でできるようになること |
| --- | --- | --- |
| 必要になった時点 | TextMate 文法を書き、IDEA 標準の TextMate バンドル機能で読み込む | 構文の色付け |
| フェーズ 2 | エラー表示だけの最小の LSP サーバーを作る。中身はコンパイラを呼んでエラーを返すだけ。IDEA では LSP4IJ の「ユーザー定義の言語サーバー」に設定するだけで使え、プラグインを書く必要はない | 編集中のエラー表示 |
| フェーズ 3 | 型検査の進み具合に合わせて LSP に機能を足す | 型の表示、定義へのジャンプ、補完(REPL と同じ仕組み) |
| フェーズ 3 | 薄い IDEA プラグインを作る | ブレークポイント、実行構成 |

LSP サーバーは IDEA 以外(VS Code、Neovim、Zed、Helix 等)でもそのまま使える。

LSP ではまかなえない部分:

- **デバッガ**: IDEA の Java デバッガは、Garlic のファイルにブレークポイントを置けることを知らない。ブレークポイントの位置とバイトコードの行を対応させる部品(PositionManager)を、薄い IDEA プラグインで登録する。Kotlin プラグインも同じ仕組みを使っている
- **Java のクラスへのジャンプやリファクタリング**: LSP 経由では弱い。IDEA 独自の仕組み(PSI)による本格的なプラグインならできるが、パーサを二重に持つことになるため当面は作らない

### フォーマッタとテスト

**公式フォーマッタ `garlic fmt`**

Go の `gofmt` のように、設定項目を持たずに 1 つのスタイルへ揃える。早く提供するほどスタイルが定着するため、パーサができた段階で作る。パーサをそのまま使えるので実装は比較的容易である。

**組み込みのテスト**

テストを言語の構文として持ち、`garlic test` で実行する(Zig や Go と同じく、言語にテストが付いている形)。

```kotlin
test "lowerBound は x 以上の最初の位置を返す" {
    val xs = listOf(1, 3, 3, 5)
    assert(xs.lowerBound(3) == 1)
}
```

- テストは同じファイルに書けて、通常のビルドでは取り除かれる(型の検査はする)
- フェーズ 1 では、失敗した `assert` の位置と式のソースを表示する。フェーズ 2 で `assert` の式の分解表示が入ったら、それを使う

### AI による生成コードの評価(検討中)

Garlic は Kotlin に似ているため、AI(大規模言語モデル)は Kotlin の知識で Garlic のコードをある程度書ける。一方で、学習データに Garlic のコードはほとんどないので、Kotlin の書き方を持ち込んだ誤りが出やすい。AI が Garlic で動くコードをどれだけ書けるかを測り、その結果をエラーメッセージ・lint・ドキュメントの改善と、文法の判断材料に使う。

**想定する誤り**

| 種類 | 例 | 検出 |
| --- | --- | --- |
| コンパイルエラーになるもの | `try` / `catch`、`&`、`100L`、`IntArray`、`java.util.List` を `List` と書く、存在しない標準ライブラリ関数(`getOrNull`・`binarySearch` 等)、`}` の次の行の `else`、行末の `>` や `*` での改行 | コンパイラが止める。AI がエラーを読めれば自分で直せる |
| コンパイルは通るが動作が変わるもの | Map の添字読み取りを null と比べてキーの有無を調べる(実際はゼロ値が返る)、桁あふれを前提にしたハッシュ計算(panic になる)、`Int32` への変換での panic | テストでしか見つからない。こちらのほうが深刻 |

**評価の方法(案)**

- 課題集: テスト付きの課題を 30〜50 問用意する。標準ライブラリが競プロ寄りなので、競プロ風の問題と一般的な問題(文字列処理、データ変換、Java API の呼び出し、`Result` を使うエラー処理)を混ぜる。各課題には、上の表の誤りを誘いやすい要素を含める
- 期待値は課題の仕様から作り、AI の出力から作らない
- 条件: 次の 3 つで通過率を比べる
  1. Garlic の資料を渡さない
  2. Kotlin との違いをまとめた要約(1〜2 ページ)をプロンプトに入れる
  3. 2 に加え、AI がコンパイルとテストを実行し、結果を見て直せる(試行回数の上限を決める)
- 指標: コンパイルが通った割合、テストまで通った割合、失敗の分類(上の表のどれか、それ以外か)。条件 3 では、通るまでの試行回数も記録する
- 比較の基準として、同じ課題を Kotlin で書かせた場合の通過率も測る
- 結果は日付・使ったモデル・コンパイラのバージョンと一緒に記録し、モデルやコンパイラが変わったら測り直す

**結果を使う先**

- Kotlin の書き方を検出するエラーメッセージ(例: `try` を見つけたら `catching<E> { }` か `panic` を案内する。存在しない `getOrNull` には `getOrElse` を提案する)
- コンパイルが通るが動作が変わる誤りへの lint 警告(例: Map の添字読み取りの結果と null の比較)
- AI 向けの 1 ファイルの要約(`llms.txt` 等)。CLAUDE.md の「Garlic は Kotlin ではない」の節を原型にする
- 失敗が多い文法規則は、規則自体を見直す材料にする

### ツールの名前(遊び心)

ツールにニンニクにちなんだ別名を付けることを検討する。たとえばフォーマッタを `peel`(皮をむく)、ビルドツールを `clove`(ニンニクの一片)とする。ギャグ枠の `YesNo` 関数と同じく遊び心としての案である。

### 配布と公開

ソースコードは GitHub(https://github.com/dhirabayashi/garlic_lang )で公開している(2026-12-28 から)。コンパイラやプラグインなどの配布は、フェーズ 4 までは行わず、ローカルで使う方法で進める。他の人に使ってもらう段階で、手続きの軽いものから順に公開する。

**公開しなくても使える方法**

| もの | ローカルでの使い方 |
| --- | --- |
| Gradle プラグイン | 自分のマシンの Maven リポジトリ(`mavenLocal`)に入れるか、Gradle の複合ビルド(`includeBuild`)でソースのまま読み込む |
| コンパイラ・標準ライブラリの jar | 同上 |
| TextMate 文法 | IntelliJ の設定から、ローカルのフォルダを読み込む |
| LSP サーバー | LSP4IJ の「ユーザー定義の言語サーバー」に、ローカルの起動コマンドを指定する |
| IntelliJ プラグイン | zip ファイルをディスクから直接インストールする |
| `garlic` CLI | 自分でビルドして PATH に置く |

**公開する場合の窓口とハードル**

公開のハードルは、アカウントや名前空間の確認、署名、審査といった手続きであり、技術的に難しいものではない。

| もの | 公開先 | 主なハードル |
| --- | --- | --- |
| コンパイラ・標準ライブラリ | Maven Central | 名前空間の所有確認(独自ドメインの DNS 設定か、GitHub アカウントに対応する `io.github.ユーザー名`)、GPG 署名、ソースとドキュメントの jar、ライセンス等の POM 情報。2025 年に旧来の公開窓口(OSSRH)が終了し、新しい Central Portal に一本化されている。手順は多いが一度整えれば自動化できる |
| Gradle プラグイン | Gradle Plugin Portal | アカウントと API キー。プラグイン ID は自分が持つ名前空間(`io.github.ユーザー名.garlic` 等)に合わせる。新しいプラグインは最初の公開時に承認が入る |
| IntelliJ プラグイン | JetBrains Marketplace | JetBrains アカウントと提供者情報の登録。初回は人による審査があり、数営業日かかることがある。互換性検査ツール(Plugin Verifier)を通しておく |
| `garlic` CLI | GitHub Releases、Homebrew の独自 tap、SDKMAN! | GitHub Releases と独自 tap は手軽。SDKMAN! は申請が必要 |
| VS Code 拡張 | VS Code Marketplace、Open VSX | 発行者アカウントの作成等。主な開発環境ではないので後回し |

手軽な代替として JitPack(GitHub のタグから自動でビルドして配布するサービス)もあるが、利用者側で専用のリポジトリ設定が必要になる。

**公開の順序**

1. GitHub Releases で、CLI・LSP サーバー・IntelliJ プラグインの zip を配布する
2. JetBrains Marketplace に IntelliJ プラグインを公開する
3. Maven Central にコンパイラと標準ライブラリ、Gradle Plugin Portal に Gradle プラグインを公開する

**早めに決めておくこと・決めたこと**

- ライセンス: Apache-2.0 とする(決定)。どの公開先でも登録を求められる。特許の許諾条項を含み、言語処理系やライブラリで広く使われている
- 名前空間: Maven Central と Gradle Plugin Portal で使う名前(`io.github.ユーザー名` 等)。パッケージ名にも使うため、後から変えると面倒
- 名前の衝突: 「Garlic」の名前の衝突確認(未決事項)は、公開時の審査やプラグイン名にも関わる

## 10. 実装アーキテクチャ

コンパイラは Kotlin で書き、JVM バイトコード(`.class` / `.jar`)を直接出力する。

```
ソース(.grlc) → 字句・構文解析 → 名前解決・型検査 → 脱糖・IR 生成 → バイトコード生成 → .class / .jar
                                       ↑
                         Java 型情報(クラスパス・null 性宣言)
```

| 部品 | 選定(仮) | 理由 |
| --- | --- | --- |
| 実装言語 | Kotlin / JDK 25 | 既存の Gradle 構成をそのまま使う |
| 出力するクラスファイル | JVM 21 以降で動く形(バージョン 65) | 長期サポート版で、`MatchException` を使える最も古い版 |
| 構文解析 | 手書きの再帰下降パーサ(エラーから回復して解析を続ける作り)。ソースを完全に復元できる構文木を作る | エラーメッセージを作り込みやすい。REPL の補完と LSP に使い回せる |
| Java 型情報の読み込み | JDK 標準の ClassFile API | 対象クラスをロードせずに読める |
| バイトコード生成 | JDK 標準の ClassFile API | 外部依存(ASM 等)を減らせる |
| テスト | ソースと期待出力の対によるゴールデンテスト | 言語処理系の回帰検出に向く |
| REPL の行編集 | JLine 3 | 履歴・複数行編集・補完の表示をそのまま使える |
| CLI | `garlic run` / `garlic build` / `garlic repl` / `garlic fmt` / `garlic test` | |

### 識別子の Unicode の版

識別子に使える文字は、コンパイラを動かす JDK の `Character` の判定に、`XID_Start`・`XID_Continue` との差の補正を加えて決める。JDK 25 では Unicode 16.0 になる(仕様書 1.1.2 は、版を文書に書くことを求めている)。補正する文字は Unicode 16.0 のデータと比べて求めたので、JDK を上げるときは比べ直す。

### デバッグ情報

コンパイラはフェーズ 0 から、バイトコードに次のデバッグ情報を出力する。JVM 標準のデバッガで Garlic のソースを 1 行ずつ実行するための下地になる。IDE でブレークポイントを置くには、別途 IDE 側の対応が必要である。

- ソースファイル名(`SourceFile` 属性)
- 行番号の表(`LineNumberTable`)
- ローカル変数の表(`LocalVariableTable`)
- インライン展開したコードと元の行番号との対応表(SMAP。Kotlin と同じ方法)

### 文字列の連結

文字列テンプレートと `+`・`+=` による連結は、`invokedynamic` と `StringConcatFactory.makeConcatWithConstants` で出力する。連結の方法を JDK が選ぶので、バイトコードが小さく、JDK の改良がそのまま効く。

- 続けて書いた連結は、入れ子のテンプレートも含めて 1 回にまとめる。リテラルは、コンパイル時につなぐ
- 1 回に渡せる引数は 200 個分まで(`long` は 2 個分)なので、超えるときは、前半をつないだ文字列を次の連結の最初の引数にする
- `"$n"` のように値が 1 つだけなら、`String.valueOf` を呼ぶ(`String` ならそのまま使う)
- 今ある型の値(`Int`・`Boolean`・`String`・配列)の文字列は後から変わらないので、値のまま渡す。中身の変わる値(クラスなど)に対応するときは、次の式を評価する前に文字列に変えてから渡す
- 実行を始めて最初の連結には準備の時間がかかる。計測の結果は [BENCHMARKS.md](BENCHMARKS.md) にある

### 起動時間

JVM は起動が遅いため、`garlic run` や LSP の応答が毎回もたつくおそれがある。

- **コンパイラの常駐**: Gradle デーモンや Kotlin デーモンと同じく、コンパイラを常駐プロセスとして動かし、2 回目以降の起動を速くする
- **AppCDS**: JDK のクラス読み込みのキャッシュ(Application Class-Data Sharing)を、コンパイラと Garlic の標準ライブラリに使う
- フェーズ 2 で LSP サーバーを作る時点で、どちらを採るか決める

### 性能方針

JVM で動くからといって自動的に Java と同じ速度になるわけではない。速度は次の 2 種類の比較で測り、目標を分けて持つ。

| 比較 | Java 側の書き方 | 測るもの | 目標 |
| --- | --- | --- | --- |
| (a) 条件をそろえた比較 | `long` と `Math.addExact` 等で、Garlic と同じ 64bit・オーバーフロー検査付きの処理にそろえる | Garlic のコード生成の質 | Java 比で数 % 以内 |
| (b) 普通の Java との比較 | `int` のループなど、Java で普通に書いた処理 | 64bit の `Int` とオーバーフロー検査という言語仕様のコスト | 目標は設けず、差を記録して把握する |

差が出るのは命令単位の細かい最適化ではない。javac は定数の畳み込み程度しか最適化せず、本格的な最適化は HotSpot の JIT(C2)が実行時に行う。重要なのは、**JIT が最適化しやすい形のバイトコードを出すこと**である。

**JIT の最適化を妨げないための規則**

| 観点 | 妨げになるもの | Garlic のコード生成で守ること |
| --- | --- | --- |
| オブジェクト生成 | ボクシングや一時オブジェクト。エスケープ解析で消えるのは、呼び出し先がインライン展開できた場合などに限られる | コレクション・配列の特化を徹底する。`Result` とラムダのキャプチャによる生成を計測する |
| メソッドの大きさ | C2 は、よく呼ばれる箇所ではバイトコードで約 325 バイト(`FreqInlineSize`)、あまり呼ばれない箇所では 35 バイト(`MaxInlineSize`)を超えるメソッドをインライン展開しない。約 8000 バイトを超えるメソッドは既定で JIT コンパイルされない | 生成したメソッドのサイズを計測する。インライン展開は 2 種類に分けて扱う(下記) |
| 呼び出し先の種類の数 | インターフェース経由の呼び出しで実装クラスが 3 種類以上になると、原則としてインライン展開されない(1 つの型が約 90% 以上を占める場合は、型チェック付きでインライン展開される) | ジェネリック関数でコレクションの特化クラスが混ざる箇所を把握する。性能が要る箇所は `inline` にする |
| ループの形 | 範囲オブジェクトやイテレータを使うと、C2 が単純な数え上げループとして認識できない | `for i in 0 ..< n` などは範囲オブジェクトを作らず、素の数え上げループとして出力する。`for (i, a) in xs.withIndex()` も、要素ごとのオブジェクトを作らない添字ループとして出力する(Kotlin も同じ特別扱いをしている) |
| 起動とウォームアップ | 読み込むクラスが多いと起動が遅い | 型ごとに生成する標準ライブラリの実装クラスの数を計測する |

**インライン展開の 2 つの種類**

| 種類 | 例 | サイズの上限に近づいたとき |
| --- | --- | --- |
| 意味上必須の展開 | `inline` 関数の呼び出しすべて。基本型の配列を受け取るジェネリック関数、ラムダを受け取るコレクションのメソッド(ラムダの中の `return` と `?` が外側の関数から戻るため)など | 展開をやめられない。JVM の仕様上の上限(1 つのメソッドのコードは 65535 バイト以下)を超えるならコンパイルエラーにする。HotSpot の目安(約 8000 バイトで JIT コンパイルされない)を超えるなら警告を出す |
| 性能のための展開 | `defer` | 展開をやめて、通常の関数呼び出しにする |

JVM の仕様上の上限(超えるとクラスファイルとして不正)と、HotSpot の最適化の目安(超えると遅くなるだけ)は、別の条件として扱う。

**64bit の添字への対策**

`Int` が 64bit のため、配列の添字は毎回「`long` を範囲チェック付きで `int` に変換する」処理を通る。ループの中でこれが残ると、C2 が配列の範囲チェックを除去できず、Java の `int` ループより遅くなるおそれがある。

この対策は JIT に任せず、Garlic のコンパイラ自身で行う。`for i in 0 ..< a.size` のように、ループ変数が配列の長さの範囲に収まると分かる場合は、内部では `int` のループ変数としてバイトコードを出力する。

- `int` にするのは、`in` の直後に書いた範囲の両端が、どちらも 32bit に収まると分かる `for` の変数。範囲が分かる式は、整数リテラル、配列の `size`、初期化子のある `val`(`val n = a.size` など)、`int` にした変数と、それらの足し算、引き算、正の定数での割り算とする。途中の値も 32bit に収まる場合に限る。コンパイルに時間をかけないため、入れ子が深い式や、`val` をいくつもたどる式は対象にしない
- `while` で使う変数(`var` など、値が後で決まるか変わる変数)は、次の 3 つを満たすときに `int` にする
  1. 始めの値が 32bit に収まると分かる
  2. ほかの代入は、定数の足し引き(`i++`、`j -= 1` など)か、32bit に収まると分かる値だけ
  3. 足し引きは、同じ向きの限界を条件に持つ `while`(`i < a.size`、`j >= 0` など。`&&` でつないだ一部でもよい)の本体の中にあり、間にほかのループがない。限界に、足し引きを 1 回ずつした分を加えても 32bit に収まる(`if` の分岐は、どれか 1 つだけを数える)
- `while i < a.size { ...; i += 2 }` は、`a.size` が最大のときに 32bit を超えるので、対象にならない。二分探索(`l = m + 1` の形)は、変数どうしの大小関係を追う解析が要るので、対象にしない。`do`-`while` も対象にしない
- 32bit に収まると分かる添字(`a[i + 1]` など)は、`int` のまま範囲を調べる。範囲外のときの例外とメッセージは、64bit で調べるときと同じにする
- 変数の型は、言語の上では `Int` のままで、添字と、`int` にした変数に代入する値と `for` の両端のほかは、64bit で計算する。`LocalVariableTable` には、実際に入っている `int` として書く

**計測の進め方**

- フェーズ 1 から、同じ処理を Java と Garlic で書いて比べるベンチマーク(JMH)を用意し、上の (a)・(b) の両方を大きな変更のたびに計測して、`docs/BENCHMARKS.md` に記録する
- 遅い箇所は、JIT のインライン展開の結果(`-XX:+PrintInlining`)や JITWatch で、どこで最適化が止まっているかを確認する
- 生成したバイトコードのメソッドサイズを、コンパイラのテストで検査する

## 11. ロードマップ

期日は設けず、各フェーズの出口条件で区切る。

| フェーズ | 内容 | 出口条件 |
| --- | --- | --- |
| 0. 足場づくり | 最小文法の決定、エラーから回復できるパーサの設計、プロジェクト構成、ゴールデンテスト基盤、簡易 CLI、デバッグ情報の出力、言語仕様書の第 1 章(字句構造)と第 2 章(文法) | `println("Hello")` がコンパイルされ JVM で動く |
| 1. 最小言語 | `val` / `var`、`fun`、基本型(オーバーフロー検査付き)、配列、括弧なしの `if`・`for`・`while`・`when`、高速な標準入力、`@BufferedOutput`、`garlic fmt`、組み込みのテスト、`dbg`、JMH によるベンチマーク基盤 | FizzBuzz や簡単なアルゴリズムが書け、配列のループが条件をそろえた Java(性能方針の比較 (a))と同等の速度で動く |
| 2. 型と null 安全 | `class`・`data class`・`sealed class`・`interface`・`enum class`、拡張関数、`operator fun`、ジェネリクス、ラムダ、`inline` 関数(`use`・`catching` とコレクションのメソッドの前に作る)、null 安全、JDK の主要 API の null 性宣言、`Result` と後置 `?`、`catching`、`panic`、`use`、Map・List・Set の汎用実装(Go 風の使い心地。基本型でもボクシングあり)、基本の REPL(逐次実行・履歴・複数行入力)、Gradle プラグイン、エラー表示だけの最小の LSP サーバー(IDEA では LSP4IJ で使う)、Kotlin メタデータの読み取り、`assert` の式の分解表示、起動時間の対策(コンパイラの常駐か AppCDS かを決めて実装) | Java の標準 API を null 安全に呼べ、例外を `Result` に変換できる |
| 3. 標準ライブラリ | `BigInt`(演算子・リテラル)、Map・List・Set の基本型への特化(ボクシングなし)、Deque・TreeMap・TreeSet・TreeMultiset・PriorityQueue・PairPriorityQueue・BitSet、コレクション拡張、データ構造、グラフ、数論、REPL と LSP の入力補完・型の表示・定義へのジャンプ、デバッガと実行構成のための薄い IDEA プラグイン、`measure` | 標準ライブラリの主要部分が Garlic で書ける |
| 4. 発展 | `defer`・多値返却などの拡張、`go` とチャネル、LSP の機能拡充(リファクタリング等)、セルフホストの検討、GitHub Releases での配布開始 | — |

### フェーズ 0 の作業の分け方

| 回 | 作るもの | 終わりの条件 |
| --- | --- | --- |
| 1 | プロジェクトの構成と、事例集(`docs/spec/cases/`)を読み込むテストの土台 | `./gradlew test` がすべての事例を読み込める |
| 2 | 字句解析(仕様書第 1 章) | 文字や記号の規則と、自動セミコロン挿入のテストが通る |
| 3 | 構文解析(仕様書第 2 章)。誤りがあっても残りを解析し続ける。大きければ宣言・文・式に分ける | 正しい事例をすべて構文エラーなしで読める。構文の誤りの事例は、印の付いた行でエラーになる |
| 4 | 最小の型検査、バイトコードの出力、デバッグ情報、`garlic run` | `println("Hello")` を書いたファイルを `garlic run` で実行できる |

4 回目までで出口条件を満たしたので、フェーズ 0 は終わりとする。5 回目に予定していた JMH によるベンチマーク基盤は、測る対象ができるフェーズ 1 の 4 回目に移す。TextMate 文法は他の作業の前提にならないので、時期を決めず、必要になった時点で作る。

- コンパイラのパッケージ名は、仮に `garlic.compiler` とする(公開に使う名前空間は未決)
- まだ対応していない事例は、対応済みの一覧に載せないことで区別する。事例の期待値は変えない

### フェーズ 1 の作業の分け方

| 回 | 作るもの |
| --- | --- |
| 1 | `val` / `var`、`Int` の四則演算(オーバーフロー検査付き)、代入、`println(式)`。型検査とバイトコードの出力を、一般の式を扱える形に作り直す |
| 2 | `Boolean`、比較、論理演算、`if`、`while`、`do`-`while`、`break`、`continue`。変数の有効範囲と、代入の有無の経路ごとの判定 |
| 3 | 引数と戻り値のある `fun`、`return` |
| 4a | 配列(`Int`・`Boolean`・`String` の要素、ゼロ値での初期化、添字の読み書き、`size`)と、配列か範囲を回す `for` |
| 4b-1 | JMH によるベンチマーク基盤と、最適化前の Java との比較(結果は [BENCHMARKS.md](BENCHMARKS.md)) |
| 4b-2 | 配列の長さなど、32bit に収まると分かる `for` の変数を、`int` で出力する |
| 4b-3 | 32bit に収まると分かる `while` の変数を、`int` で出力する(挿入ソートなど) |
| 5 | 文字列テンプレートと文字列の連結 |
| 6 | `when` |
| 7a | 警告の土台(名前、`garlic run` での表示、[一覧の文書](WARNINGS.md))と、使える `main` がない、届かない文、外側の変数や引数を隠す宣言の警告 |
| 7b | 残りの警告(使われない変数、代入し直さない `var`、合うことのない `when` の枝と不要な `else`、外側のループと同じラベル、必ず panic になる計算、配列どうしの `==` と配列の文字列テンプレートへの埋め込み) |
| 7c | `@Suppress` と `@file:Suppress`、知らない名前への警告 |
| 8 | `Int` 以外の数値型と `Char`。大きいので、始める前にさらに分ける |
| 9 | 引数の既定値、`vararg`、配列の残り(`arrayOf` など) |
| 10 | 標準入力と `@BufferedOutput`。仕様が未決の点を先に決める |
| 11 | 組み込みのテストと `dbg` |
| 12 | `garlic fmt` |

後の回に回したもののうち、この表にないもの(ローカル関数、拡張関数、型引数など)の時期は、まだ決めていない。

## 12. 未決事項とリスク

### 未決事項

- [ ] 言語の主な用途・想定ユーザー(競プロ専用の言語にしないことは決定済み。汎用か、特定用途寄りか)
- [x] Java 由来のジェネリクス型引数の null 性をどう倒すか → 注釈がなければ `String?` にする(`java.util.List<String>` は `java.util.List<String?>?`)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] `Int` → `Int32` の縮小変換は明示させる(`toInt32()`)。2026-12-12 決定
- [ ] `Int` を受け取る拡張関数を用意する Java API の範囲
- [x] 整数のオーバーフローはデフォルトで例外にし、意図的な桁あふれは `&+` / `&-` / `&*` で書く。2026-12-13 決定
- [x] 配列は `Array<T>` に統一し、基本型の配列を受け取れるジェネリック関数は `inline` に限る。配列サイズは `Int` で指定し、`Array<Int32>` への代入は `toInt32()` で明示する。2026-12-13 決定
- [ ] `:=` 宣言、`defer`、多値返却を入れるか
- [x] `defer` はフェーズ 2 に前倒しせず、当面の後始末は `use` だけにする。フェーズ 4 の候補には残す。2026-12-27 決定(詳細は仕様書第 9 章)
- [ ] `Int32` のリテラルと算術の規則(仮の案を整数型の節に記載)
- [ ] `Byte`・`Short`・`Float`・`Char` と、`Double` ⇔ 整数の変換規則(仮の案を「その他の基本型」の節に記載)
- [x] `panic(message: String)` は `PanicException`(`RuntimeException` のサブクラス)を投げ、`panic(exception: Throwable)` は渡された例外をそのまま投げる。`use` は Kotlin と同じにする。2026-12-27 決定(詳細は仕様書第 9 章)
- [x] 言語の操作が起こす panic には、Java の標準の例外を種類ごとに決めて使う(桁あふれは `ArithmeticException`、範囲外の添字は `IndexOutOfBoundsException`、null は `NullPointerException` など)。網羅的な `when` のどの枝にも合わなければ `MatchException`(値が null なら `NullPointerException`)、`Nothing` を返すはずの Java の実装が戻ったら `NullPointerException`、2^31 - 1 を超える配列サイズは `IllegalArgumentException` とする。2026-12-27 決定(詳細は仕様書第 9 章)
- [ ] `PairPriorityQueue` の名前
- [x] `if`・`while`・`for`・`when` の条件式では、括弧で囲まない限り末尾ラムダを書けない(Swift と同じ)。2026-12-13 決定
- [x] エラー処理は `Result` で返し、後置 `?` で伝搬する。2026-12-12 決定
- [x] ラムダの中の後置 `?` は、ラベルなしの `return` と同じ扱いにする(`inline` 関数に渡したラムダでは外側の関数から返り、それ以外のラムダではエラー)。2026-12-27 決定(詳細は仕様書第 9 章)
- [x] 後置 `?` は、エラーの型が関数のエラーの型のサブタイプなら使える。それ以外の自動変換(Rust の `From` に相当)は持たず、`else` 句で変換する。2026-12-27 決定(詳細は仕様書第 9 章)
- [x] `Result` の `else` 句のブロックはラムダではなく、`if` のブロックと同じ扱いにする(`return`・`break`・`continue`・`?` は外側の関数やループに働く)。`it` はエラーの値。2026-12-27 決定(詳細は仕様書第 9 章)
- [x] `defer` を入れる場合、後処理は panic のときにも実行する。2026-12-27 決定
- [x] List と Set も Map と同じ方針(基本型に特化、ボクシングなし)にする。2026-12-12 決定
- [ ] Map の反復順序を挿入順で保証するか(Go は意図的にランダム)
- [ ] ユーザー定義の型にゼロ値を宣言させる仕組みを持つか
- [ ] `Int` → `BigInt` を混合演算以外(関数の引数など)でも暗黙に変換するか
- [ ] 多倍長の小数(`BigDecimal` 相当)も同じ扱いにするか
- [ ] TreeMap 等に使う平衡二分探索木の種類(AVL 木、赤黒木、treap 等)
- [ ] Vector API が正式化されたら、BitSet 等の実装に使うか
- [ ] Java と Garlic の相互参照(joint compilation)にいつ対応するか
- [x] `Char` は UTF-16 の 1 単位とし、`s[i]` は UTF-16 の 1 単位を返す。2026-12-13 決定
- [ ] バイト列の文字列(`ByteString` 等)を持つか
- [x] 符号なし整数型は持たない。2026-12-13 決定
- [x] 文の区切りは Go と同じ自動セミコロン挿入とし、次の行が `.`・`?.`・`?:`・`&&`・`||` で始まるときは継続とする。括弧 `( )`・`[ ]` の中の改行では挿入しない。2026-12-13 決定(詳細は仕様書第 1 章)
- [x] 識別子は Unicode の文字(UAX #31 の XID_Start / XID_Continue)を使え、バッククォートで囲めば予約語も識別子にできる。2026-12-13 決定
- [x] 値を使わない式の文(行頭の `+ b`、単独の `x + 1` 等)はコンパイルエラーにする(Go と同じ)。2026-12-13 決定
- [x] 浮動小数点リテラルの整数部も、整数リテラルと同じく先頭の 0 を許さない(`0.5` は可、`00.5`・`007.5` は不可)。2026-12-13 決定
- [x] 生文字列(`"""..."""`)の中の改行は LF にそろえる(Java のテキストブロックと同じ)。2026-12-13 決定
- [x] 文字列と文字リテラルで `\u{1F600}` のようなコードポイントのエスケープを使えるようにする(文字リテラルでは 1 単位に収まる値だけ)。2026-12-13 決定
- [x] Result の `else` 句は、どの式の後ろにも書ける(優先順位は最も低い)。条件式の中では括弧で囲まない限り書けない。2026-12-13 決定(詳細は仕様書第 2 章)
- [x] 初期化文付き `if` の初期化文に書けるのは `val` / `var` の宣言だけとする(代入や関数呼び出しは書けない)。2026-12-13 決定
- [x] 括弧なしの末尾ラムダの禁止は、`do-while` の条件式にも適用する(すべてのループで規則をそろえる)。2026-12-13 決定
- [x] 単独のブロック文 `{ }` は持たない(Kotlin と同じく `{` で始まる文はラムダになる)。スコープを作るには `run { }` を使う。2026-12-13 決定
- [x] `++` / `--` は Kotlin と同じく式とする。2026-12-13 決定
- [x] `when` のガード(`is Ok if 条件 ->`)を Kotlin 2.2 と同じく持つ。`else` の分岐にはガードを付けられない。2026-12-13 決定
- [x] 比較演算子(`<` `>` `<=` `>=`)は連結できない(`a < b < c` は文法上のエラー)。2026-12-13 決定
- [x] 型の閉じ括弧の位置にある `>=` は `>` と `=` に分けて読む(`val xs: List<Int>= ...` が書ける)。2026-12-13 決定
- [x] 括弧で囲まない `if`・`when`・`return` 等の後ろには、呼び出し・添字・メンバー参照を書けない(`(when x { ... }).foo()` と書く。Kotlin と違う)。2026-12-13 決定
- [x] `when` のガードは、条件が 1 つの分岐にだけ付けられる(Kotlin と同じ)。2026-12-13 決定
- [x] `when` の `else` の分岐は 1 つだけで、最後に置く。2026-12-13 決定
- [x] 引数が空であることを明示したラムダ `{ -> 42 }` を書ける。2026-12-13 決定
- [x] 式の中で型引数を付けられるのは名前の直後だけ(`(f)<T>()`・`f()<T>()` はエラー)。2026-12-13 決定
- [x] `a?.b = c` のように `?.` を通した代入を書ける(Kotlin と同じ。意味は `?.` と同じく左辺の型で決まる)。2026-12-13 決定
- [x] 初期化式のあるプロパティでは、アクセサ(`get` / `set`)を次の行以降に書く(同じ行だと初期化式の中置呼び出しとして読まれるため)。初期化式がなければ同じ行に書ける。2026-12-13 決定
- [x] 括弧で囲まない `if`・`when` の後ろには、Result の `else` 句も書けない(`if c { a } else { b } else { d }` はエラー)。2026-12-13 決定
- [x] ラムダだけを渡す呼び出しを続けて書けない(`f { a } { b }` はエラー。Kotlin と同じ)。2026-12-13 決定
- [x] 対象のない `when` ではガードを使えない(Kotlin と同じ)。2026-12-13 決定
- [x] `final`・`noinline`・`crossinline`・`tailrec`・`annotation class`・`value class`・`fun interface` は未決とし、`suspend` は持たない(コルーチンは非目標)。2026-12-13 決定
- [x] 初期化文付き `if` の `;` は、自動で挿入されたものでもよい(Go と同じ。整形ツールが 1 行にまとめる)。2026-12-13 決定
- [x] `hashCode()` と `compareTo()` の戻り値は `Int32` とする(Java の `int` は常に `Int32` に対応するため)。2026-12-15 決定(詳細は仕様書第 3 章。以下 5 項目も同じ)
- [x] 基本型の配列(`Array<Int>` 等)は `Array<out Any>`・`Array<*>` などの部分型にしない(実体が参照の配列ではないため)。基本型を使った `Array<in Int>`・`Array<out Int>` はソースに書けない。2026-12-15 決定
- [x] クラスやインターフェースのメンバーの型に `Array<T>` が現れるとき、`T` が基本型ならそのメンバーの使用だけをエラーにする(他のメンバーは使える)。2026-12-15 決定
- [x] `inline` 関数の中から、`inline` でない関数の `Array<U>` に `Array<T>` を渡すのはエラーとし、呼び出し側ではなく `inline` 関数の宣言で報告する(`T` が基本型になり得る場合)。2026-12-15 決定
- [x] 分岐の型がちょうど `Int32` と `Int` のとき、全体の型は `Int` とする(`if c { list.size() } else { 0 }` は `Int`)。2026-12-15 決定
- [x] ローカルでない宣言の型が交差型(`A & B`)を含む形に推論されたらエラーとし、型を明示させる。2026-12-15 決定
- [x] `is` で調べられる配列の型は、`Array<Int>`・`Array<Int?>` のような基本型の配列、`Array<*>`、`Array<out String?>` のような読み取り専用の形に限る。`is Array<String>` は、元の型から要素の型が分かる場合を除いてエラーとする(要素の null 許容性と正確な型を実行時に確かめられないため。Kotlin より厳しい)。2026-12-15 決定(詳細は仕様書第 3 章。以下 3 項目も同じ)
- [x] `inline` 関数が `reified T` を `is`・`as` などに使うとき、実行時に確かめられない型(`Array<String>` 等)を `T` に渡すと、呼び出し側でエラーにする。2026-12-15 決定
- [x] クラスやインターフェースの上位型か型パラメータの上限に `Array<T>` が現れるとき、`T` を基本型にした型そのものをエラーにする。2026-12-15 決定
- [x] 型に `Array<T>` が現れるメンバーを、`T` を基本型にした上位型から上書き・実装するのもエラーにする(`class Numbers : Source<Int>` で `toArray(): Array<Int>` を実装する場合など)。2026-12-15 決定
- [x] `reified` の型引数には、`List<String>` や関数型のように実行時に型引数を確かめられない型も渡せる(Kotlin と同じ)。ただし、`T` を `is`・`as` などに使う関数に渡すとエラーになる。`Nothing`・`Nothing?`・交差型・`reified` でない型パラメータ(と、それらを要素とする配列)は渡せない。2026-12-15 決定(詳細は仕様書第 3 章)
- [x] 下位ビットだけを残す変換 `toInt32Wrapping()`・`toByteWrapping()` 等を持つ(`toInt32()` 等は範囲外で panic するため、64bit のハッシュ値を縮めるときなどに使う)。2026-12-16 決定(詳細は仕様書第 4 章。以下 6 項目も同じ)
- [x] `==` は、`Int32` と `Int` のように型の違う整数どうしなら値で比べる。`Int` と `Double`、`Float` と `Double` の `==` はコンパイルエラーにする。2026-12-16 決定
- [x] 固定幅の整数のシフトでは、シフト量の下位ビットだけを使う(`1 shl 64` は 1。Java・Kotlin と同じ)。2026-12-16 決定
- [x] `Char` と整数の加減算は `Char`(範囲外は panic)、`Char` どうしの引き算は `Int` とする(`'7' - '0'` は 7)。2026-12-16 決定
- [x] `Byte`・`Short` の演算(単項 `-`・`inv()` を含む)の結果は `Int32` とする(相手が `Int` 等のより広い型なら、その型)。`Byte`・`Short` から他の型への暗黙の変換はしない。2026-12-16 決定
- [x] 整数リテラルだけの式は、コンパイル時に桁数の制限なしで計算し、最後の値が型に収まるかだけを調べる(`9223372036854775807 + 1` はコンパイルエラー)。2026-12-16 決定
- [x] `Byte`・`Short` の変数に `++` / `--` は書ける(範囲外は panic)が、`b += 1` は `b + 1` が `Int32` になるためコンパイルエラーにする(Kotlin と同じ)。2026-12-16 決定
- [x] `sealed` な型の候補が残り 1 つに絞れたら、その型へスマートキャストする(`if r is Err { return }` の後は `r.value` と書ける。Kotlin と違う)。元の型が null 許容なら null も候補に残る。2026-12-17 決定(詳細は仕様書第 5 章。以下 14 項目も同じ)
- [x] 型引数などを実行時に確かめられない型への `as`(`x as List<String>` 等)は、必ず警告を出したうえで許す。`as?` ではコンパイルエラーにする。2026-12-17 決定
- [x] 基本型とその null 許容型(`Int`・`Int?` 等)に対する `===` はコンパイルエラーにする(`null` リテラルとの比較はできる)。2026-12-17 決定
- [x] 条件を `Boolean` の変数に入れた場合、その変数を通したスマートキャストはしない(`val ok = x != null` の後の `if ok` では `x` は非 null にならない。Kotlin 2 と違う)。2026-12-17 決定
- [x] 関数への参照 `::f` の型は、関数の引数をそのまま持つ。既定値・`vararg`・`Int32` から `Int` への変換に合わせた調整はせず、必要ならラムダを書く。`KFunction`・`KProperty` に当たる型は持たない。2026-12-17 決定
- [x] `T::class` の型は `java.lang.Class<T>` とする(`KClass` に当たる型は持たない)。基本型ではボクシングした型のクラスを指す(`Int::class` は `java.lang.Long`)。2026-12-17 決定
- [x] 固定幅の整数の範囲(`..`・`..<`)は、両端の型によらず常に `Int` の範囲とする(`0 ..< list.size()` も `Int` の範囲)。2026-12-17 決定
- [x] `&+`・`&-`・`&*` は、利用者の型に定義できない。2026-12-17 決定
- [x] `!!` を使うたびに警告を出すことを推奨する(仕様書では SHOULD)。2026-12-17 決定
- [x] 型引数の推論でも、同じ型引数に `Int32` と `Int` が渡されたら `Int` にそろえる(`listOf(list.size(), 0)` は `List<Int>`)。2026-12-17 決定
- [x] ローカル変数への初期化・代入によるスマートキャストは、null でないことだけに効かせる(`var s: String? = "a"` の後の `s` は `String`。`val x: Any = 1` の後の `x` は `Any` のまま)。2026-12-17 決定
- [x] 拡張関数のレシーバは暗黙に変換しない(`Int` の拡張関数を `Int32` の値に使うには `x.toInt().f()` と書く)。2026-12-17 決定
- [x] 成功し得ない `as`(`"a" as Int`、`n as Int32` 等)はコンパイルエラーにする。両方の型が null 許容なら許す(`null as String?`)。2026-12-17 決定
- [x] 整数リテラルを渡す呼び出しのオーバーロードは、`Int`・`Int32`・`Short`・`Byte`・`BigInt` の順に優先する。2026-12-17 決定
- [x] `a?.b++` のように、`?.` を通した `++` / `--` はコンパイルエラーにする。2026-12-17 決定
- [x] `Result` 型の値を文として捨てるとコンパイルエラーにする(`save(data)` だけの文はエラー。`save(data)?` で伝搬するか、`save(data) else { }` で明示的に無視する)。2026-12-18 決定(詳細は仕様書第 6 章。以下 5 項目も同じ)
- [x] `x += y` などの複合代入は、常に `x = x + y` の意味とする。Kotlin の `plusAssign` に当たるものは持たない(リストへの追加は `xs.add(x)` と書く)。2026-12-18 決定
- [x] `a` が null 許容のとき、`a?.x += 1` のように `?.` を通した複合代入はコンパイルエラーにする(`a?.b++` と同じ。`a?.x = 1` は書ける)。2026-12-18 決定
- [x] `?:` の右側が文として書ける式なら、`?:` の式も文として書ける(`user ?: return`)。2026-12-18 決定
- [x] `c && f()` のような論理演算は文として書けない。`if c { f() }` と書く。2026-12-18 決定
- [x] 値を返さない(`Unit` を返す)ラムダの最後の式にも、文として書ける式の規則を適用する(`xs.forEach { it + 1 }` はエラー。`Result` を返す呼び出しも捨てられない)。2026-12-18 決定
- [x] 到達できるかの判定で定数として扱う条件は、リテラルの `true` だけとする(`while true` の後は `break` がなければ到達できない。`1 < 2` は定数として扱わない)。到達できない文はエラーにせず、警告にとどめる。2026-12-18 決定(詳細は仕様書第 6 章。以下 6 項目も同じ)
- [x] 同じブロックで同じ名前の変数を宣言し直すとコンパイルエラーにする。内側のブロックで外側の変数や引数を隠すのは許し、警告を出す(Kotlin と同じ)。2026-12-18 決定
- [x] 既にある変数への分割代入(`(a, b) = e`)は持たない。分割は宣言(`val (a, b) = e`)・`for` の変数・ラムダの引数だけで使える。2026-12-18 決定
- [x] 配列の `for` では、要素を各回の始めに読む。本体で後ろの要素を変えると、その変更がループに見える。2026-12-18 決定
- [x] `xs[i] = e` では、右辺を評価した後に添字の範囲を検査する(Java・Kotlin と同じ)。2026-12-18 決定
- [x] `and`・`shl`・`inv()`・`toInt32()` など、数値・`Char`・`Boolean` の組み込みの演算は、中置記法でも `.` の呼び出しでも文として書けない。2026-12-18 決定
- [x] ラムダ・ローカル関数の中から外側の `val` に代入するのは、`inline` 関数に渡したラムダでもコンパイルエラーにする(Kotlin では `run { x = 1 }` が書ける)。`val x = run { ... }` のように値を返して使う。2026-12-18 決定
- [x] 組み込みの型と同じ名前の Java クラス(`java.util.List` 等)は、そのまま import できない(`import java.util.List` はエラー。`as JList` を付けるか完全修飾名で書く)。`*` の import でも取り込まない。2026-12-18 決定(詳細は仕様書第 7 章。以下 8 項目も同じ)
- [x] `java.lang` のクラスは import なしで使える(`Math`・`Integer` 等)。組み込みの型と同じ名前のもの(`Byte` 等)は、常に Garlic の型を指す。2026-12-18 決定
- [x] `operator fun plusAssign` など、Kotlin の代入演算子の関数を `operator` で宣言するとコンパイルエラーにする(`+=` は常に足して代入するため、Kotlin のつもりで書いたコードの意味が黙って変わるのを防ぐ)。2026-12-18 決定
- [x] `public` な `inline` 関数の本体では `private`・`internal` の宣言を、`internal` な `inline` 関数の本体では `private` の宣言を使えない(本体が呼び出し側にコピーされるため。Kotlin と同じ)。2026-12-18 決定
- [x] 初期化が終わる前のトップレベルのプロパティを関数経由やファイル間の循環で読むと、JVM の初期値(`0`・`false`・`null`)になる。非 null の型でも `null` になり得る(Kotlin と同じ)。同じファイルの後ろにあるプロパティを初期化式で名前で直接使うのはエラーにする。2026-12-18 決定
- [x] 構築中のオブジェクトのプロパティを、コンストラクタから呼んだ open なメンバー等の経由で代入前に読むと、JVM の初期値になる(Kotlin と同じ)。コンストラクタ等で open なメンバーを呼ぶか `this` を渡すと、警告を出すことを推奨する。2026-12-18 決定
- [x] `sealed` なクラス・インターフェースの直接の下位型は、同じパッケージかつ同じモジュールに置く。ローカルクラスにはできない(Kotlin と同じ)。2026-12-18 決定
- [x] `enum` の `ordinal` の型は `Int`(64bit)とする(Kotlin は 32bit。配列の添字にそのまま使えるようにする)。2026-12-18 決定
- [x] `enum` の `valueOf(name)` は、該当する項目がなければ `null` を返す(Kotlin は例外を投げる)。2026-12-18 決定
- [x] 菱形の継承は許す(`B` と `C` がどちらも `A` を継承していても `class D : B, C` と書ける)。上位型の一覧に同じ型を 2 回書くことと、型引数の違う同じ型を継承すること(`Comparable<Int>` と `Comparable<String>` 等)はコンパイルエラーにする(Kotlin と同じ)。2026-12-18 決定(詳細は仕様書第 7 章。以下 6 項目も同じ)
- [x] 公開範囲の検査は、外側のクラスの公開範囲も含めた実際に使える範囲で比べる(`internal class A` の `public` な関数は `internal` の型を返せる。Kotlin と同じ)。2026-12-18 決定
- [x] `enum class` のメンバーに `open` を付けられ、項目の本体で `open`・`abstract` のメンバーを上書きできる(Kotlin と同じ)。2026-12-18 決定
- [x] インターフェースのメンバーに付けた `abstract`・`open` は、効果がないので警告にする(エラーにはしない。Kotlin と同じ)。2026-12-18 決定
- [x] 値を保持しない(バッキングフィールドのない)プロパティには `inline` を付けられる(`Array<Int>` にも使える `Array<T>` の拡張プロパティを書くため。Kotlin と同じ)。2026-12-18 決定
- [x] import で隠せない組み込みの型の名前は、仕様書第 3 章の型と、標準ライブラリが import なしで提供する型(`List`・`Map`・`Set` 等)の名前とする。Garlic 独自の `Iterable` を持つかは決めていない。2026-12-18 決定
- [x] `sealed` クラスのコンストラクタは既定で `protected` とし、`public`・`internal` を書くとコンパイルエラーにする(`private` は書ける。Kotlin と同じ)。2026-12-18 決定
- [x] 警告を抑えるアノテーション `@Suppress("名前", ...)` を Kotlin と同じく持つ。宣言とその本体、または `@file:Suppress` でファイル全体に効く。エラーは抑えられない。警告の名前は実装が決めて文書にする。2026-12-18 決定(詳細は仕様書第 7 章。次の項目も同じ)
- [x] Java のアノテーションの `value` 要素が配列のときは、Kotlin と同じく `arrayOf` で包まずに要素を並べて書ける(`@SuppressWarnings("unused")`)。2026-12-18 決定
- [x] レシーバ付きの関数型の値 `f: A.(P) -> R` は、`a.f(p)` とも `f(a, p)` とも呼べる(Kotlin と同じ)。2026-12-18 決定(詳細は仕様書第 5 章)
- [x] `enum` の `toString()` は、上書きしない限り項目の名前を返す(Kotlin と同じ)。2026-12-18 決定(詳細は仕様書第 7 章)
- [x] `Array<T>(n) { i -> ... }` の関数は `(Int) -> T` 型で、添字 0 から順に 1 回ずつ呼ばれる(Kotlin と同じ)。2026-12-18 決定(詳細は仕様書第 3 章)
- [x] `BigInt` 以外の数値型と `Char` は、Kotlin と同じく `MIN_VALUE`・`MAX_VALUE`・`SIZE_BITS`・`SIZE_BYTES` を持ち、`Float`・`Double` はさらに `POSITIVE_INFINITY`・`NEGATIVE_INFINITY`・`NaN` を、`Char` はさらにサロゲートの範囲の上下限(`MIN_HIGH_SURROGATE` 等の 6 つ)を持つ。`SIZE_BITS` と `SIZE_BYTES` の型は `Int`。2026-12-22 決定(詳細は仕様書第 3 章)
- [x] プロパティの初期化式と `init` ブロックの中では、主コンストラクタの引数がクラスのメンバーより内側のスコープになる(`class A(x: Int) { val x = x * 2 }` の右辺の `x` は引数)。`val`・`var` 付きの引数は、それが宣言するプロパティを指す。ただしスーパークラスに渡す引数の中では、プロパティがまだ初期化されていないので引数を指す(Kotlin と同じ)。2026-12-23 決定(詳細は仕様書第 5 章)
- [x] `this@f` の `f` には、ラベルのないラムダを渡した関数の名前も使える(`return@f` と同じ。Kotlin と同じ)。2026-12-23 決定(詳細は仕様書第 5 章)
- [x] `e.f(...)` の `f` が `e` の型のメンバープロパティ(または適用できる拡張プロパティ)で、値が関数型か `invoke` を持つときは、その値を引数で呼ぶ(`e` は渡さない。Kotlin と同じ)。2026-12-23 決定(詳細は仕様書第 5 章)
- [x] `x is A || x is B` が真のとき、`x` は `A` と `B` の共通の上位型にスマートキャストされる(Kotlin 2 と同じ)。2026-12-23 決定(詳細は仕様書第 5 章)
- [x] `x ?: return` の後では、`x` は null でないとわかる(Kotlin と同じ)。2026-12-23 決定(詳細は仕様書第 5 章)
- [x] 型の中の修飾名 `a.b.C` では、`a` を変数として探さない(型か、パッケージ名の始まり。Kotlin と同じ)。2026-12-25 決定(詳細は仕様書第 7 章)
- [x] `val` のプロパティにはセッターを書けない(Kotlin と同じ)。2026-12-25 決定(詳細は仕様書第 7 章)
- [x] トップレベルのプロパティの初期化式で、そのプロパティ自身を名前で使うとコンパイルエラー(後のプロパティを使う場合と同じ扱い)。2026-12-25 決定(詳細は仕様書第 7 章)
- [x] 定数(`const val`)の名前は、宣言より前の初期化式でも使える(値はコンパイル時に決まるため。Kotlin と同じ)。定数どうしの循環はコンパイルエラー。2026-12-25 決定(詳細は仕様書第 7 章)
- [x] Java の raw 型(型引数のない `java.util.List` 等)は、スター射影 `java.util.List<*>` として読む(Kotlin と同じ)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java のメソッドや構築子の引数にある参照型の配列(`String[]`)は `Array<out String?>?` として読み、`Array<String>` をそのまま渡せるようにする。戻り値とフィールドは `Array<String?>?`。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] 認める null 性の注釈は、Kotlin が対応として挙げるパッケージ(JetBrains、JSpecify、Android、JSR-305、FindBugs、Eclipse、Lombok、RxJava 3、Vert.x)の `Nullable` / `NonNull` 等。JSR-305 の既定を設ける注釈(`@ParametersAreNonnullByDefault` 等)は効かない(安全側で null 許容のまま)。同じ位置に両方の注釈があれば null 許容にして警告。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Kotlin のクラスは、型を JVM のシグネチャから読み、null 性だけを `kotlin.Metadata` から取る。メタデータが読めなければ Java のクラスとして扱い、警告する。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java のクラスの親の型と、その中の型引数、型パラメータの境界の中の型引数は null 許容にしない(`java.util.ArrayList<E>` の親は `java.util.List<E>`、Java の列挙型 `Level` の親は `Enum<Level>`)。`java.lang.Class` の型引数も null 許容にしない(`String::class` を `Class<T>` の引数に渡せるように)。メンバーを通して読む値は、メンバーの型で null 許容のまま。2026-12-25 決定、同日に範囲を広げた(詳細は仕様書第 8 章)
- [x] 規則 5(注釈がなければ null 許容)で型引数 `A` を `A?` にするのは、`A?` が対応する型パラメータの境界(`A?` を代入した後)を満たすときだけ。満たさなければ `A` のまま(`EnumSet.noneOf` の戻り値は `java.util.EnumSet<E>?`)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java の要素の型がボクシング型の配列(`Integer[]`)は、注釈にかかわらず要素を null 許容にする(`Array<Int32?>`。`Array<Int32>` は `int[]` のため)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] JSR-305 の `@Nonnull` は `when` が `ALWAYS` のときだけ非 null。`@NullMarked` と `@NullUnmarked` が同じ要素に両方あれば、どちらも効かず警告。`in` と宣言された型パラメータ(`Comparable`)への `? extends U` は `*` にする。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java のインターフェースに渡すラムダと無名関数の引数は、null 性の注釈がなければ型を省略すると null 許容(`Comparator<String>` なら `String?`)。`{ a: String, b: String -> ... }` のように非 null 型を明示でき、呼ばれた時点で検査して null なら panic。`@Nullable` が付いた引数には明示できない。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java のメソッドの戻り値とフィールドの型が非 null のときは、値を受け取った時点で検査し、null なら panic。コレクション等の要素は、非 null 型を返す Java のメソッドで取り出した時点で検査する(注釈のない `java.util.List.get` は `E?` を返すので対象外)。配列の要素は検査しない。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] `java.util` のコレクションの、`Object` を受け取るメソッド(`Map.get`、`Collection.contains`・`remove`、`List.indexOf` 等)の引数は、キーや要素の型として扱う。`List.remove(int)` は `removeAt` という名前にする(どちらも Kotlin と同じ)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java のメソッドや構築子の引数では、注釈がないために null 許容になった型引数に、非 null の型引数も渡せる(引数が `java.util.List<String>` なら `java.util.List<String>` も `java.util.List<String?>` も可)。`@Nullable` 等の注釈で決まった型引数と、配列の要素には適用しない。2026-12-26 決定(詳細は仕様書第 8 章)
- [x] Java の `getX()` / `setX()` / `isX()` と record の成分は、プロパティとしても使える(Kotlin と同じ)。getter が `String?` で setter が `String` のように、setter の方が狭ければ読み取り専用。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] 名前・引数・戻り値の形が合う Java のメソッドは演算子として使える。中置では呼べない(Kotlin と同じ)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java の列挙型は Garlic の列挙型と同じメンバー(`name`・`ordinal`・`entries`・`valueOf`)を持つ。Java の `sealed` なインターフェースと抽象クラスは、`when` の網羅の検査の対象になる。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java の列挙子と定数フィールド、`Iterable.iterator()` の戻り値は、注釈がなくても非 null(`for` で Java のコレクションを回せるように)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] `getClass()` の代わりに `x.javaClass`(`x::class` と同じ)を使う。`wait` / `notify` は呼べない(`java.util.concurrent` を使う)。2026-12-25 決定(詳細は仕様書第 8 章)
- [x] Java のメソッドを上書きするとき、注釈がないために null 許容になった引数の型と、その中の型引数は、非 null でも書ける(`handle(List<String> xs)` を `override fun handle(xs: java.util.List<String>)` で上書きできる)。引数そのものは入口で検査し、null なら panic。要素は検査しない。配列の要素には適用しない。戻り値の型の中の型引数と、型パラメータの境界も同じ扱い。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] Java のメソッドの上書きは、ほかは Kotlin と同じにする。`getX()` は関数として上書きする。`default` メソッドは上書きしなくてよく、`super<I>.m()` で呼べる。Java の `sealed`・record・列挙型・アノテーションは継承できない。型パラメータを持つクラスは `Throwable` を継承できない。`wait()` など、継承した Java のメソッドと名前・JVM での引数の型が同じ関数を `override` なしで宣言するとコンパイルエラー。`Cloneable` を継承すると `clone()` を上書きできる。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] `java.util` のコレクションを実装するときは、`contains(E)`・`removeAt` 等の形で上書きする。Java から型の合わない値(非 null 型の引数への null を含む)が渡されたら、本体を呼ばずに `false`・`null`・`-1`・既定値を返す(Kotlin と同じ)。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] `String`・`Boolean`・`Char`・数値型・配列は `java.io.Serializable` としても、配列は `java.lang.Cloneable` としても渡せる。`Constable` など、ほかのインターフェースとしては渡せない(Kotlin と同じ)。共通の上位型を求めるときは、これらを候補にしない。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] Java のクラスが上書きした `toString()` の戻り値は、注釈がなくても非 null の `String` とし、呼び出し時に検査する(Kotlin と同じ)。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] トップレベルの関数とプロパティは、Java からはファイル名に `Garlic` を付けたクラス(`util.grlc` → `UtilGarlic`)の静的メンバーに見える。`@file:JvmName("Util")` で変えられる。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] Java からの見え方を変えるアノテーションは、`@JvmName` と `@JvmOverloads` だけを持つ。`@JvmStatic` は `companion object` が未決なので不要とし、`@JvmField`・`@Throws` は必要になったら検討する。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] 生成するクラスファイルには、クラスに JSpecify の `@NullMarked` を付け、null 許容の箇所だけに `@Nullable` を付ける(すべての箇所に付けるのと意味は同じで、注釈が少ない)。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] Garlic のコレクションには `java.util` のインターフェースを実装させない。Java には `toJavaList()` などで明示的に変換して渡す。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] Java から見た宣言は、ほかは Kotlin に合わせる。プロパティは `getX()` / `setX()`(`isX` は `isX()` / `setX()`)、拡張関数はレシーバを最初の引数に持つメソッド、インターフェースの本体付きの関数は `default` メソッド、`internal` のメンバーは `$` を含む名前、定数は `static final` フィールドになる。`sealed` の直接の下位型は、Java の permitted subclasses として記録する。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] 上位型から継承したメソッドと JVM での名前・引数の型が同じになる関数やプロパティは、上書きでない限りコンパイルエラーにする(親に `fun getSize()`、子に `val size` など)。継承元が Garlic でも Java でも同じで、戻り値の型は問わない。別々の上位型から、関数とプロパティのように互いに対応しない 2 つを継承した場合もエラーにする。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] `data class` の `componentN` の公開範囲は、対応するプロパティと同じにする(Kotlin と同じ)。2026-12-27 決定(詳細は仕様書第 7 章)
- [x] Java の実装(Garlic のインターフェースや `open` のクラスを継承した Java のクラス、Garlic に渡した Java のラムダ)が非 null の戻り値に null を返しても検査しない(Kotlin と同じ)。呼び出し側では実装が Java かどうか区別できず、検査すると Garlic だけのコードにも検査が付くため。非 null の型の値が null になり得る。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] プロパティに付けたアノテーションは、フィールドがあればフィールドに、なければ getter に付ける。主コンストラクタの `val` / `var` では引数にも付ける。どこにも付けられなければコンパイルエラー。Kotlin のように合成メソッドには保存しない(Java のライブラリから見えないため)。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] 非 null の引数は、`private` 以外の関数・コンストラクタ・setter と、関数値の呼び出しの入口で、本体やスーパークラスのコンストラクタより先に検査する。Java の引数の型のワイルドカードの付け方、アノテーションの適用先の検査も Kotlin に合わせる(細かな違いは仕様書 8.5 の表)。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] Java の実装が返した null の扱いは、呼び出しの型(型引数の代入後)が基本型なら、値を使わなくても panic、`Nothing` なら戻った時点で panic、`Unit` なら常に `Unit` とする。null 性の注釈と、保存先のメソッドがないアクセサへのアノテーションは、Garlic の宣言に書くとコンパイルエラーにする。2026-12-27 決定(詳細は仕様書第 8 章)
- [x] 戻り値の型を省略した式本体の関数では、ラムダの中からその関数を抜ける `return` と後置 `?` もコンパイルエラーにする(`fun f() = run { return 1 }` など)。Kotlin は型を推論できる場合に許すが、規則を簡単にするため。2026-12-27 決定(詳細は仕様書第 5 章)
- [x] `catching<E> { ... }` は、エラーの型だけを書き、成功の型はブロックから推論する。型引数の一部だけを書けるのは `catching` だけとする。2026-12-27 決定(詳細は仕様書第 9 章)
- [x] `catching` の `E` には `Throwable` のどのサブタイプも書ける。その型の例外だけを `Err` にし、ほかはそのまま伝える。`RuntimeException` や `Throwable` を書けば panic も受け止める。2026-12-27 決定(詳細は仕様書第 9 章)
- [x] チェック例外を宣言した Java のメソッドとコンストラクタを使うと、コンパイラは必ず警告する。`catching` で受け止めている場合と、同じ例外を宣言した Java のメソッドの実装の中を除く。`use` が呼ぶ `close()` も対象だが、`AutoCloseable` 自体の `close()` は除く。`@Suppress` で抑えられる。2026-12-27 決定(詳細は仕様書第 9 章)
- [x] ジェネリック関数の呼び出しに期待される型があれば、それをラムダの本体にも伝える(`val n: Int = run { list.size() }` で `Int32` が広がる)。`Unit` が期待されれば値を捨てる。Kotlin と同じ。2026-12-27 決定(詳細は仕様書第 5 章)
- [x] `test` の本体では `return`(値なし)と後置 `?` を使える。`return` は成功として終え、`Err` が伝わったらテストの失敗とする。エラーの型は問わない。2026-12-27 決定(詳細は仕様書第 10 章)
- [x] ほかのファイルの `inline` 関数の呼び出しだけでは、そのファイルのトップレベルのプロパティは初期化されない(本体が使うものによっては初期化される)。関数参照は、呼び出すまで初期化しない。Kotlin と同じにする。2026-12-27 決定(詳細は仕様書第 7 章)
- [x] `assert` は、ふつうのプログラムでも常に検査し、`false` なら `AssertionError` で panic する(Kotlin のように `-ea` を必要としない)。`assert(x != null)` の後では `x` を非 null として使える。`assert(n > 0) { "n = $n" }` と説明を書ける。2026-12-27 決定(詳細は仕様書第 10 章)
- [x] テストは、ファイルの中では書いた順に 1 つずつ実行し、失敗しても残りを続ける。1 つでも失敗すれば終了コードは 1。通常のビルドでは出力に含めないが、型の検査はする。同じファイルに同じ名前のテストが 2 つあればコンパイルエラーにする。1 つの JVM の中では、テストを同時に実行しない。最後のテストが終わる前に JVM が終了したら、原因によらず終了コードは 1。テストの中の `return Unit` はエラー。2026-12-27 決定(詳細は仕様書第 10 章)
- [ ] 関数型(`Function1` 等)・`Unit`・`Result`・`PanicException`・コレクションの Java でのパッケージ名と、引数が 22 個を超える関数型のインターフェース
- [ ] `Result` を Java から扱いやすくするメソッドを用意するか
- [x] トップレベルに文を直接書く形式は持たない。プログラムは必ず `main` から始まる。2026-12-27 決定(詳細は仕様書第 2 章・第 10 章)
- [x] `main` の戻り値の型は `Unit` か `Result<Unit, E>` とする。`Err` が返ったら、`error: ` とエラーの値を標準エラーに 1 行で出し、終了コードを 1 にする。2026-12-27 決定(詳細は仕様書第 10 章)
- [x] `main` として使えない形のトップレベル関数 `main`(`fun main(): Int` など)は、ふつうの関数として認める。同じファイルに使える `main` がなければ、コンパイラは必ず警告する。2026-12-27 決定(詳細は仕様書第 10 章)
- [x] `main` の引数などは Kotlin と同じにする。引数なしか、`Array<String>`(`vararg` も可)の引数を 1 つ取り、両方あれば引数のあるほうを使う。`private` でもよい(引数のあるものも含む。Kotlin では引数のある `private` の `main` は起動できない)。ただし、型引数やレシーバを持つものと、引数が `Array<String?>` のものは使えない(Kotlin では起動できる)。2026-12-27 決定(詳細は仕様書第 10 章)
- [ ] `go` とチャネルを入れるか。`select` を構文にするか関数にするか
- [ ] ツールにニンニクにちなんだ別名を付けるか
- [ ] AI による生成コードの評価をいつ始めるか(案: フェーズ 1 の完了時に小規模に試し、フェーズ 3 で課題集全体を測る)。課題の数と内容、対象にするモデル、条件 3 の試行回数の上限、課題集をリポジトリに置くか
- [ ] AI 向けの要約(`llms.txt` 等)を用意するか。用意するならどのフェーズか
- [x] 仕様書 1.9 の表の残りと 2.10 の表にある Kotlin の書き方への案内は、フェーズ 0 の 3 回目(構文解析)で入れる。ただし、文としての `{ ... }` と行頭の `+` / `-` への案内は、型検査で「使わない値」のエラーを出すときに入れる。値を使うかどうかが構文だけでは分からないため。2026-12-28 決定
- [ ] Kotlin の書き方を検出するエラーメッセージのうち、仕様書 1.9 と 2.10 の表にないもの(宣言に関わるものを除く。存在しない `getOrNull` に `getOrElse` を提案するなど)を、どのフェーズで用意するか
- [x] 仕様書 2.9 の表にある書き方のうち、宣言に関わるもの(`typealias`、`companion object`、`inner class`、`lateinit`、`by`、`annotation class`、`value class`、`fun interface`、`final`、`tailrec` など)には、フェーズ 0 の 3 回目の 3 つ目(宣言とファイル全体)で「まだ対応していない」という案内を入れる。除外と決まっている `suspend` には、対応しないと案内する。2026-12-28 決定
- [x] 文の先頭の `data`・`open` などは、修飾子とアノテーションの並びの先に `fun`・`val`・`var`・`class`・`interface` があるときだけ、修飾子とみなす。`data get key` や `open data x` を中置の呼び出しとして読むため。クラスのメンバーなどでは、`constructor`・`get`・`set` が先にあるときも修飾子とみなす。Kotlin 2.4.10 も同じ動きをすることを確かめた。2026-12-28 決定(詳細は仕様書 2.7.6)
- [x] 閉じていない `(` の中で、行頭にそこには書けない宣言(`fun 名前`、`class` など)が現れたら、`(` の閉じ忘れとみなす。エラーを 1 つ出し、そこから字句解析をやり直して、セミコロンの挿入を元に戻す。`private fun` や `@A fun` のように、修飾子やアノテーションで始まる宣言も同じに扱う。クラスの引数の `val` や `private val` は正しい書き方なので、手がかりにしない。2026-12-28 決定
- [x] `for`・`while`・`do`(ラベル付きを含む)も、かっこの中には書けないので、宣言と同じく `(` と `[` の閉じ忘れの手がかりにする。2026-12-28 決定
- [x] クラスの引数の `vararg` は、`vararg private val x: Int` のように、ほかの修飾子の前にも後にも書ける(Kotlin と同じ)。2 回は書けない。2026-12-28 決定(詳細は仕様書 2.4.4)
- [x] フェーズ 0 の 3 回目(構文解析)は、構文木の土台・型・式、文と `if`・`when`・ループ・ラムダ、宣言とファイル全体の 3 つに分け、それぞれレビューしてからコミットする。2026-12-28 決定
- [x] 型の中で `(A)` の後に `->` が続けば、どこでも関数型として読む。`when` の `is (A) -> 1` とラムダの `{ x: (A) -> b }` はエラーにし、かっこを外すよう案内する。型の読み方をどこでも同じにするため。2026-12-28 決定(詳細は仕様書第 2 章)
- [x] `!!x` を二重の否定として認めない。`!!` は常に後置の演算子とし、二重の否定は `! !x` か `!(!x)` と書く。文法を単純に保つため。2026-12-28 決定(詳細は仕様書第 2 章)
- [x] `@A@B fun f()` のように空白なしで並べたアノテーションを認める。直前が `@`・`.`・`:` の名前は、`@` が続いてもラベルにしない。Kotlin と同じ。2026-12-28 決定(詳細は仕様書第 1 章)
- [x] 仕様書 1.9 の表にある Kotlin の書き方への案内のうち、字句解析で分かるもの(`123L`、`try` など)は、フェーズ 0 の 2 回目(字句解析)で入れる。2026-12-28 決定
- [x] コンパイラのエラーメッセージは、まず英語だけにする。2026-12-28 決定
- [x] ライセンスは Apache-2.0 とする。2026-12-13 決定
- [ ] 公開に使う名前空間(`io.github.ユーザー名` か独自ドメインか)
- [ ] 言語名「Garlic」が、既存の言語や製品の名前と衝突しないか
- [x] ソースファイルの拡張子は `.grlc` とする。garlic の子音を並べた形で、短く、Garlic のファイルだと分かる。GitHub の言語一覧(Linguist)、MIME 型の一覧 2 つ、Web 検索では、同じ拡張子は見つからなかった。`.gar` は、Garlic と読み取れず、既存のアーカイブ形式とも重なるため採らない。2026-12-27 決定
- [x] プロジェクトの構成は、まず `compiler`(`garlic` コマンドを含む)だけとする。計測用の `benchmark` は JMH を入れるとき(フェーズ 1 の 4b)に、`stdlib` は標準ライブラリを書き始めるときに足す。2026-12-27 決定
- [x] 構文解析は、仕様書第 2 章の文法を一度に全部読めるようにする。意味の処理はフェーズごとに足す。2026-12-27 決定
- [x] 構文木は、空白・コメント・壊れた部分も含め、ソースを完全に復元できる木にする。フォーマッタ、REPL の補完、LSP で同じ木を使う。2026-12-27 決定
- [ ] パッケージ・モジュールの単位
- [ ] ジェネリック関数の中で、`reified` でない型引数の値を可変長引数に渡したときの配列の扱い。実際の配列は `Object[]` などになるため、`Array<T>` として外に返すと、呼び出し元で `ClassCastException` になる(Kotlin も同じ)。`listOf(x)` は書けるようにしたいので、呼び出しは禁じない。有力な案は、可変長引数を受け取る関数の中で、その配列の読み取りだけを許し、そのまま返したり保存したりするのを禁じること。フェーズ 2 の前に決める(仕様書 3.4.5)
- [ ] JDK の主要 API の null 性宣言の書式、対象の範囲、作り方。フェーズ 2 で決める(仕様書 8.1.3)
- [ ] 値が基本型のときに存在しないメンバー(`Map` の `get` など)を、どう宣言するか。型引数のままのジェネリック関数(`fun <V> f(m: Map<String, V>)` の中の `m.get(k)`)で使えるかも決める。標準ライブラリの仕様を書くときに決める
- [x] 生成したプログラムを動かせる最低の JVM のバージョンは 21 とする(クラスファイルのバージョンは 65)。`MatchException` を使うので 21 以上が必要で、長期サポート版の 21 なら多くの環境で動く。生成するコードと標準ライブラリでは、22 以降で加わった標準 API を使わない。コンパイラ自体は JDK 25 で動かす。2026-12-28 決定
- [x] `garlic run` は、メモリの中でコンパイルし、同じ JVM の中で `main` を実行する(ファイルは書き出さない)。コンパイルエラーなら終了コードを 1、使い方の誤りやファイルが読めないときは 2 にする。エラーは `hello.grlc:3:5: error: ...` の形で標準エラーに出す。2026-12-28 決定
- [x] `garlic run` で、`main` 関数がないファイルの終了コードは 1 とする。エラーの桁は UTF-16 の単位で数え、先頭の BOM は数えない(エディターに合わせるため)。2026-12-28 決定
- [x] フェーズ 0 は 4 回目までで終わりとし、TextMate 文法と JMH を待たずにフェーズ 1 に入る。JMH はフェーズ 1 で配列と `for` ができたときに入れ、TextMate 文法は必要になった時点で作る。2026-12-28 決定
- [x] フェーズ 1 の 3 回目(`fun` と `return`)では、トップレベルの関数、式本体と戻り値の型の推論、再帰、オーバーロード、名前付き引数、可視性、引数の null 検査を作る。引数の既定値は独立した回に、`vararg` と `main(args: Array<String>)` は配列の後に、ローカル関数・拡張関数・型引数・`Unit` を値として使う式はその後に回す。2026-12-29 決定
- [x] `main` として使えない形の `main` しかないファイルは、仕様書では警告にするが、警告を出す仕組みができるまでは「まだ対応していない」というエラーにする。2026-12-29 決定(2026-12-31 に、フェーズ 1 の 7a 回目で警告に変えた)
- [x] 配列の `size` の型は `Int`(64bit)とする(添字、配列のサイズの指定、`ordinal` とそろえる。Java の `int` を返す `list.size()` は `Int32` のまま)。2026-12-30 決定(仕様書 3.4.6)
- [x] フェーズ 1 の 4 回目は、配列と `for`(4a)と、JMH とループの最適化(4b)に分ける。初期化関数付きの `Array<T>(n) { ... }`、配列の配列、`arrayOf`、`vararg`、`main(args: Array<String>)`、範囲を値として使う式、`in` の条件式、文字列の `for`、`withIndex()` は、後の回に回す。2026-12-30 決定
- [x] フェーズ 1 の 4b は、基盤と最適化前の計測(4b-1)と、ループ変数を `int` にする最適化(4b-2)に分ける。どの形のループを `int` にするかは、4b-1 の結果を見て決める。2026-12-30 決定
- [x] JMH は、Gradle のプラグインを使わずに `benchmark` プロジェクトから直接使う。Garlic のソースは、ビルドの中で今のコンパイラでコンパイルする。計測は `./gradlew build` に含めず、手動のタスク(`./gradlew :benchmark:jmh`)にし、速度による合否の判定はしない。環境と結果は `docs/BENCHMARKS.md` に記録し、大きな変更のたびに比べる。2026-12-30 決定
- [x] ループ変数を `int` にする最適化は、配列の長さなど、32bit に収まると分かる `for` の変数(4b-2。`val n = a.size` を通した形も含む)と、`while` の変数(4b-3)に分ける。挿入ソートの時間の大半は `while` の `long` の添字によるため、`for` だけでは速くならない。2026-12-30 決定
- [x] `int` にする `while` の変数は、始めの値が 32bit に収まり、同じ向きの限界を条件に持つ `while` の中で、定数だけを足し引きする変数とする。二分探索、限界が関数の引数で決まるループ(篩など)、`do`-`while` は対象にしない。2026-12-30 決定(詳細は性能方針)
- [x] フェーズ 1 の 5 回目以降は、文字列テンプレートと連結、`when`、警告、`Int` 以外の数値型と `Char`、引数の既定値・`vararg`・配列の残り、標準入力と `@BufferedOutput`、組み込みのテストと `dbg`、`garlic fmt` の順に作る。2026-12-31 決定
- [x] 文字列テンプレートの値は、1 つ評価するたびに文字列に変え、それから次の式を評価する。`"${a}${f()}"` で `f()` が `a` の中身を変えても、結果には変える前の値が出る。`"" + a + f()` と同じ結果になり、Java とも同じ。Kotlin は、既定の出力方法(`invokedynamic`)では最後にまとめて変えるので、結果が違う(Kotlin 2.4.10 で確認)。2026-12-31 決定(詳細は仕様書 5.3)
- [x] 文字列の連結は、Java のコンパイラと同じく `invokedynamic`(`StringConcatFactory`)で出力する。2026-12-31 決定(詳細は第 10 章の「文字列の連結」)
- [x] フェーズ 1 の 6 回目(`when`)では、`in` / `!in` は範囲を直接書いた `Int` の条件だけに対応し、ふつうの式の `x in 0 ..< n` も同じ回で作る。範囲のオブジェクトは作らない。配列や、変数に入れた範囲への `in` は後の回に、`is` / `!is` の条件はフェーズ 2 に、合うことのない枝と不要な `else` の警告は 7 回目に回す。2026-12-31 決定
- [x] `when` は、条件を上から順に比べるコードにする。`tableswitch` などの分岐表は、`Int` が 64bit で変換が要るので使わない。使うかどうかは、必要になったときに JMH で測って決める。2026-12-31 決定
- [x] フェーズ 1 の 7 回目(警告)は、土台と主な警告(7a)、残りの警告(7b)、`@Suppress`(7c)に分ける。2026-12-31 決定
- [x] 警告の名前は Kotlin と同じ大文字の形にし、同じ意味の警告には Kotlin と同じ名前を使う。`a.grlc:3:9: warning: 本文 [NAME_SHADOWING]` の形で標準エラーに出し、一覧を [WARNINGS.md](WARNINGS.md) に置く。2026-12-31 決定
- [x] `garlic run` は、実行のたびに、プログラムを始める前に警告を出す。警告だけなら実行を続け、終了コードも変えない。表示を止める指定は、必要になるまで作らない。使える `main` がなければ、警告に続けて「main 関数がない」というエラーを出し、終了コード 1 で終わる。2026-12-31 決定
- [x] 型検査のエラーがあるときも、警告を位置の順に混ぜて出す。ただし、誤りのある関数については、的外れになりうるので出さない。2026-12-31 決定

### リスク

| リスク | 対策 |
| --- | --- |
| null 厳格化で Java API が書きにくくなる | 主要 API の null 性宣言を同梱し、実例コードで書き心地を検証する |
| 型推論・ジェネリクスの実装が重い | 初期は局所的な型推論のみにする |
| 64bit の `Int` やオーバーフロー検査でループや配列処理が遅くなる | 配列の長さに収まるループ変数はコンパイラが `int` で出力する。フェーズ 1 で `int` / `long`、検査あり / なしを比較するベンチマークを用意する |
| `Result` を返すたびのオブジェクト生成で遅くなる | JIT のエスケープ解析で消えるかをベンチマークで確認し、必要なら成功値を包まない表現を検討する |
| `?.` の意味が型で変わることで読みにくくなる | 実例コードを書いて検証し、問題があれば記号を見直す |
| コレクションの特化実装の組み合わせが多く、標準ライブラリが肥大化する | 実装クラスはコード生成で作り、特化する型を最小限に絞る |
| ラムダを受け取るメソッドをすべてインライン展開するとコードサイズが増える | 標準ライブラリで `inline` にする関数を、必要なものに限って小さく書き、生成コードのサイズを計測する |
| インライン展開で膨らんだメソッドが、JIT のインライン展開やコンパイルの上限を超える | 生成したメソッドのサイズをテストで検査する。性能のための展開は上限に近づいたらやめ、意味上必須の展開は警告またはコンパイルエラーにする |
| コレクションの特化クラスが混ざり、インターフェース経由の呼び出しがインライン展開されなくなる | 性能が要るジェネリック関数は `inline` にし、ベンチマークで確認する |
| エラーから回復できるパーサを後回しにし、REPL の補完や LSP のために作り直しになる | フェーズ 0 からエラー回復を前提にパーサを設計し、壊れたコードを入力にするテストを用意する |
| Kotlin との違いが、コンパイルは通るのに動作が変わる形で AI や Kotlin 経験者の誤りを招く | AI による生成コードの評価で誤りを分類し、lint 警告とエラーメッセージで検出する |
| 範囲が広がりすぎて未完で終わる | フェーズごとの出口条件を守り、非目標を明記しておく |
