import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.w3c.dom.Element
import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    kotlin("multiplatform") version "2.4.21"
    alias(libs.plugins.kotlin.compose)
    id("org.jetbrains.compose") version "1.13.0"
}

/** Turns the Android app's strings and icons into Kotlin, under the same `R` names. */
abstract class GenerateResources : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val res: DirectoryProperty
    /** Strings that would be wrong in a browser, by name. */
    @get:Input abstract val replacements: MapProperty<String, String>
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        fun Element.all(tag: String) = getElementsByTagName(tag).let { list -> List(list.length) { list.item(it) as Element } }
        fun files(folder: String) = res.dir(folder).get().asFile.listFiles()!!.filter { it.extension == "xml" }.sorted()
        fun quote(text: String) = "\"" + text.trim().replace("\\'", "'").replace("\\n", "\n")
            .replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n") + "\""
        fun list(items: List<Element>) = items.joinToString(", ", "listOf(", ")") { quote(it.textContent) }

        val values = files("values").map { parser.parse(it).documentElement }
        val strings = values.flatMap { it.all("string") }
        val arrays = values.flatMap { it.all("string-array") }
        val plurals = values.flatMap { it.all("plurals") }
        val icons = files("drawable").filter { it.name.startsWith("ic_") && "launcher" !in it.name }

        fun ids(name: String, names: List<String>) = "    object $name {\n" +
            names.withIndex().joinToString("") { (i, it) -> "        const val $it = $i\n" } + "    }\n"
        fun table(name: String, type: String, rows: List<String>) =
            "internal val $name: List<$type> = listOf(\n" + rows.joinToString("") { "    $it,\n" } + ")\n"
        val folder = output.get().asFile.apply { deleteRecursively(); mkdirs() }
        folder.resolve("R.kt").writeText(
            "package io.github.nathanbland.passandplay\n\nobject R {\n" +
                ids("string", strings.map { it.getAttribute("name") }) +
                ids("array", arrays.map { it.getAttribute("name") }) +
                ids("plurals", plurals.map { it.getAttribute("name") }) +
                ids("drawable", icons.map { it.nameWithoutExtension }) + "}\n\n" +
                table("STRINGS", "String", strings.map {
                    // A browser may be on a tablet or a computer.
                    quote(replacements.get()[it.getAttribute("name")] ?: it.textContent.replace("phone", "device"))
                }) +
                table("ARRAYS", "List<String>", arrays.map { list(it.all("item")) }) +
                // English only needs these two.
                table("PLURALS", "Pair<String, String>", plurals.map { plural ->
                    val forms = plural.all("item").associate { it.getAttribute("quantity") to quote(it.textContent) }
                    "${forms.getValue("one")} to ${forms.getValue("other")}"
                }) +
                table("ICONS", "String", icons.map { icon ->
                    quote(parser.parse(icon).documentElement.all("path").joinToString(" ") { it.getAttribute("android:pathData") })
                }),
        )
    }
}

val generateResources = tasks.register<GenerateResources>("generateResources") {
    res = layout.projectDirectory.dir("../app/src/main/res")
    replacements = mapOf("phones_offer_hint" to "Optional, over the internet")
    output = layout.buildDirectory.dir("generated/resources")
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "passandplay"
        browser { commonWebpackConfig { outputFileName = "passandplay.js" } }
        binaries.executable()
        // Otherwise the page would name the folders of whoever built it.
        compilerOptions.freeCompilerArgs.add("-Xklib-relative-path-base=${rootDir.parentFile}")
    }
    sourceSets {
        wasmJsMain {
            // The app's own files, unchanged. Only what is tied to Android is left out.
            kotlin.srcDir("../app/src/main/java")
            kotlin.srcDir(generateResources)
            kotlin.exclude(
                "**/MainActivity.kt", "**/AppViewModel.kt", "**/Theme.kt", "**/phones/BluetoothRadio.kt",
                "**/phones/Internet.kt", "**/phones/PeerJs.kt", "**/phones/Radio.kt", "**/phones/TwoPhonesScreen.kt",
            )
            dependencies {
                implementation("org.jetbrains.compose.ui:ui:1.13.0")
                implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
                implementation("org.jetbrains.compose.material3:material3:1.13.0")
                implementation("org.jetbrains.kotlinx:kotlinx-browser:0.6.1")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            }
        }
    }
}

tasks.named("wasmJsBrowserDistribution") {
    val page = layout.buildDirectory.dir("dist/wasmJs/productionExecutable")
    val folder = rootDir.parentFile.toURI().path
    doLast {
        val script = page.get().file("passandplay.js").asFile
        // Webpack writes the full path of a module into the script too.
        val text = script.readText().replace("file://$folder", "file:///").replace(Regex("\n//# sourceMappingURL.*"), "")
        // A new name for each version, because the website's cache may hold on to an old one for hours.
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
        script.resolveSibling("passandplay.$hash.js").writeText(text)
        script.delete()
        page.get().file("index.html").asFile.run { writeText(readText().replace("passandplay.js", "passandplay.$hash.js")) }
    }
}
