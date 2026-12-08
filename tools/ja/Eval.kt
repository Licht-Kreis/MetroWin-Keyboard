// Measures how well the converter does on tools/ja/eval.tsv with a dictionary file (see docs/JAPANESE.md):
//   kotlinc app/src/main/java/com/metrowin/keyboard/engine/{Romaji,JaDictionary,JaConverter}.kt tools/ja/Eval.kt -include-runtime -d eval.jar
//   java -jar eval.jar app/src/main/assets/ja/core.mwj [v] [pack.mwj ...]      (v: show every conversion; packs are used as well)
import com.metrowin.keyboard.engine.*
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.Paths
import java.nio.file.StandardOpenOption

fun open(path: String): JaDictionary {
    val ch = FileChannel.open(Paths.get(path), StandardOpenOption.READ)
    return JaDictionary(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()))
}

fun main(args: Array<String>) {
    System.setOut(java.io.PrintStream(java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"))
    val core = open(args[0])
    val extras = args.drop(2).map { open(it) }
    val conv = JaConverter(core, listOf<JaSource>(core) + extras)
    val verbose = args.getOrNull(1) == "v"
    val total = HashMap<String, Int>(); val ok = HashMap<String, Int>()
    val fails = ArrayList<String>()
    var timeNs = 0L; var runs = 0
    for (ln in File(System.getenv("EVAL") ?: "tools/ja/eval.tsv").readLines()) {
        if (ln.startsWith("#") || ln.isBlank()) continue
        val p = ln.split('\t'); val group = p[0]; val reading = p[1]; val want = p[2].split('|').toSet(); val mode = p[3]
        val t0 = System.nanoTime(); val c = conv.convert(reading, 10); timeNs += System.nanoTime() - t0; runs++
        val good = if (mode == "top1") c.firstOrNull()?.text in want else c.take(5).any { it.text in want }
        total.merge(group, 1, Int::plus); if (good) ok.merge(group, 1, Int::plus) else fails += "[$group] $reading -> ${c.take(5).joinToString(" , ")}   (wanted ${want.joinToString("|")})"
        if (verbose) println("${if (good) "ok  " else "FAIL"} $reading -> ${c.take(6).joinToString(" , ")}")
    }
    for (g in total.keys.sorted()) println("%-9s %3d / %3d".format(g, ok[g] ?: 0, total[g]))
    println("ALL       %3d / %3d   (%.1f ms per conversion)".format(ok.values.sum(), total.values.sum(), timeNs / 1e6 / runs))
    if (!verbose) fails.forEach { println(it) }
}
