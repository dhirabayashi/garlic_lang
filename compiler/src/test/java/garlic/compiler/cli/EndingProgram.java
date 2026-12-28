package garlic.compiler.cli;

/** いろいろな終わり方をするプログラム。Garlic ではまだ書けないので Java で書く。このクラスだけを読み込んで動かす。 */
public class EndingProgram {
    public static void main(String[] args) {
        switch (args[0]) {
            case "exception" -> throw new IllegalStateException(args[1]);
            case "exit" -> System.exit(7);
            case "thread" -> new Thread(() -> {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                System.out.print("done");
            }).start();
            case "loader" -> System.out.print(Thread.currentThread().getContextClassLoader() == EndingProgram.class.getClassLoader());
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
