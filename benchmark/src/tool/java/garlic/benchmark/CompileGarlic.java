package garlic.benchmark;

import garlic.compiler.Compiler;
import garlic.compiler.syntax.Diagnostic;
import garlic.compiler.syntax.SourceText;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** ディレクトリの直下にある Garlic のソースをコンパイルし、クラスファイルを書き出す。{@code garlic build} ができるまでの代わり */
final class CompileGarlic {
    /** @param args ソースのディレクトリと、クラスファイルを書き出すディレクトリ */
    public static void main(String[] args) throws IOException {
        Path output = Path.of(args[1]);
        Files.createDirectories(output);
        // 名前を変えたソースの古いクラスを残さない
        for (Path old : list(output, ".class")) Files.delete(old);
        for (Path file : list(Path.of(args[0]), ".grlc")) compile(file, output);
    }

    private static void compile(Path file, Path output) throws IOException {
        List<Diagnostic> diagnostics = new ArrayList<>();
        SourceText source = SourceText.Companion.decode(file.toString(), Files.readAllBytes(file), diagnostics);
        if (diagnostics.isEmpty()) {
            Compiler.Result result = Compiler.INSTANCE.compile(source);
            diagnostics.addAll(result.getDiagnostics());
            for (var entry : result.getClasses().entrySet()) {
                Files.write(output.resolve(entry.getKey() + ".class"), entry.getValue());
            }
        }
        if (diagnostics.isEmpty()) return;
        for (Diagnostic diagnostic : diagnostics) {
            int start = diagnostic.getStart();
            System.err.println(file + ":" + source.lineAt(start) + ":" + source.columnAt(start) + ": error: " + diagnostic.getMessage());
        }
        System.exit(1);
    }

    private static List<Path> list(Path directory, String extension) throws IOException {
        try (var files = Files.list(directory)) {
            return files.filter(it -> it.toString().endsWith(extension)).sorted().toList();
        }
    }
}
