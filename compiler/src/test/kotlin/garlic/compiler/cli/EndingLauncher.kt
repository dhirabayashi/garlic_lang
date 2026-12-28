package garlic.compiler.cli

/** [EndingProgram] を、`garlic run` と同じ方法で動かして終わる。CliTest が別の JVM で起動する */
internal object EndingLauncher {
    @JvmStatic
    fun main(args: Array<String>) = endAfter {
        val name = "garlic.compiler.cli.EndingProgram"
        val bytes = javaClass.getResourceAsStream("EndingProgram.class")!!.readAllBytes()
        Cli.launch(mapOf(name to bytes), name, args.toList())
        0
    }
}
