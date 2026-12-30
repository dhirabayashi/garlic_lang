plugins {
    java
}

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

// Garlic のソースをコンパイルするプログラム。計測する JVM にはコンパイラを読み込まないので、別のソースセットにする
val tool: SourceSet = sourceSets.create("tool")

val jmhVersion = "1.37"

dependencies {
    "toolImplementation"(project(":compiler"))
    implementation("org.openjdk.jmh:jmh-core:$jmhVersion")
    annotationProcessor("org.openjdk.jmh:jmh-generator-annprocess:$jmhVersion")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val garlicSources = layout.projectDirectory.dir("src/main/garlic")
val garlicClasses = layout.buildDirectory.dir("classes/garlic/main")

val compileGarlic by tasks.registering(JavaExec::class) {
    description = "Compiles the Garlic sources of the benchmarks with the compiler of this repository."
    inputs.dir(garlicSources).withPropertyName("garlicSources").withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(garlicClasses)
    classpath = tool.runtimeClasspath
    mainClass = "garlic.benchmark.CompileGarlic"
    args(garlicSources.asFile.path, garlicClasses.get().asFile.path)
}

sourceSets.main {
    output.dir(mapOf("builtBy" to compileGarlic), garlicClasses)
}

tasks.test {
    useJUnitPlatform()
}

// 例: ./gradlew :benchmark:jmh --args="ArrayBenchmark.sumElements"
tasks.register<JavaExec>("jmh") {
    group = "verification"
    description = "Runs the benchmarks. Not part of 'check', because the results depend on the machine."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "org.openjdk.jmh.Main"
    val results = layout.buildDirectory.file("jmh-result.json").get().asFile
    argumentProviders.add { listOf("-rf", "json", "-rff", results.path) }
    doFirst { results.parentFile.mkdirs() }
}
