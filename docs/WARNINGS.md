# 警告の一覧

コンパイラが出す警告の名前と意味をまとめる(仕様書 [7.11.1](spec/07-declarations.md#7111-suppress) が求める文書)。警告は次の形で、標準エラーに出る。角括弧の中が名前になる。

```text
hello.grlc:4:5: warning: This code cannot be reached [UNREACHABLE_CODE]
```

- 警告だけならコンパイルは成功し、`garlic run` はプログラムを実行する。終了コードも変わらない。ただし、使える `main` がなければ実行できないので、警告の後にエラーを出し、終了コード 1 で終わる
- 型検査で誤りが見つかった関数については、的外れな警告を避けるため、警告を出さない。ほかの関数の警告は、エラーと合わせてソースでの順に出す。構文の誤りがあれば、型検査をしないので、警告は出ない
- Kotlin に同じ意味の警告があれば、同じ名前にする
- `@Suppress` にはまだ対応していない

| 名前 | 意味 | 仕様書 |
| --- | --- | --- |
| `NAME_SHADOWING` | ローカル変数が、外側のブロックの変数や引数と同じ名前で、それを隠している | [6.2.2](spec/06-statements.md#622-scope) |
| `NO_MAIN_FUNCTION` | `main` という名前のトップレベル関数はあるが、引数か戻り値の型のために、プログラムの入口にならない。ほかに入口になる `main` があれば出ない | [10.1.1](spec/10-program-execution.md#1011-the-function-main) |
| `UNREACHABLE_CODE` | 届かない文か、`do`-`while` の届かない条件。続いた文は、まとめて 1 回だけ報告する | [6.1.2](spec/06-statements.md#612-reachability) |
