package gg.sona.sora.conformance

class Options(
    val filter: Regex?,
    val sample: Int?,
    val seed: Int,
    val level: String,
    val workers: Int,
    val runsAlone: Boolean,
    val includesReflect: Boolean,
    val keepsPrograms: Boolean,
    val fetches: Boolean,
    val abi: String?,
    val language: String?,
    val shard: Shard?,
    val minimum: Double,
) {
    val selection: String
        get() = listOfNotNull(filter?.let { "filter $it" }, sample?.let { "sample of $it, seed $seed" }, shard?.let { "shard $it" }, abi?.let { "ABI $it" }, language?.let { "language $it" }).joinToString(", ").ifEmpty { "full run" }

    companion object {
        val USAGE = """
            Usage: [options]
              --full             run every applicable test
              --sample <count>   run a random sample (default 300 unless --full or --filter is given)
              --seed <number>    seed of the sample (default 1)
              --filter <regex>   run the tests whose path matches
              --level <level>    DEBUG, BASIC, RELEASE, AGGRESSIVE or SIZE (default DEBUG)
              --workers <count>  parallel compilers and programs, at most half the processors
              --abi <version>    klib format of the compiled tests, such as 2.3 (default the compiler's own)
              --language <version>  language version of the compiled tests, such as 2.3 (default the compiler's own)
              --shard <part>     run one part of the tests, such as 2/4
              --minimum <rate>   fail when fewer percent of the tests pass (default 0)
              --alone            compile every test on its own, without renaming its packages
              --with-reflect     include tests marked WITH_REFLECT
              --keep             keep the compiled programs
              --fetch            download the test data for the stock compiler's version
        """.trimIndent()

        private const val DEFAULT_SAMPLE = 300
        private val FLAGS = setOf("--full", "--alone", "--with-reflect", "--keep", "--fetch")
        private val VALUES = setOf("--sample", "--seed", "--filter", "--level", "--workers", "--abi", "--language", "--shard", "--minimum")

        fun parse(arguments: List<String>, maximumWorkers: Int): Options {
            val flags = HashSet<String>()
            val values = HashMap<String, String>()
            val remaining = ArrayDeque(arguments)
            while (remaining.isNotEmpty()) {
                val name = remaining.removeFirst()
                when (name) {
                    in FLAGS -> flags += name
                    in VALUES -> values[name] = requireNotNull(remaining.removeFirstOrNull()) { "$name needs a value" }
                    else -> throw IllegalArgumentException("Unknown option $name")
                }
            }
            val isWhole = "--full" in flags || "--filter" in values
            return Options(
                filter = values["--filter"]?.let(::Regex),
                sample = values["--sample"]?.toInt() ?: if (isWhole) null else DEFAULT_SAMPLE,
                seed = values["--seed"]?.toInt() ?: 1,
                level = values["--level"]?.uppercase() ?: "DEBUG",
                workers = (values["--workers"]?.toInt() ?: maximumWorkers).coerceIn(1, maximumWorkers),
                runsAlone = "--alone" in flags,
                includesReflect = "--with-reflect" in flags,
                keepsPrograms = "--keep" in flags,
                fetches = "--fetch" in flags,
                abi = values["--abi"],
                language = values["--language"],
                shard = values["--shard"]?.let(Shard::parse),
                minimum = values["--minimum"]?.toDouble() ?: 0.0,
            )
        }
    }
}
