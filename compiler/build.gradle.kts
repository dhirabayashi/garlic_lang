plugins {
    kotlin("jvm") version "2.4.21"
}

version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

val casesDir = rootProject.layout.projectDirectory.dir("docs/spec/cases")

tasks.test {
    useJUnitPlatform()

    // 事例集はテストの入力なので、変わったらテストを実行し直す
    inputs.dir(casesDir).withPropertyName("specCases").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("garlic.cases.dir", casesDir.asFile.path)
}
