package gg.sona.sora.conformance

class UnitPlanner(modules: List<TestModule>) {
    private val byName = modules.associateBy(TestModule::name)
    private val refiners = modules.flatMap { module -> module.refines.map { it to module } }.groupBy({ it.first }, { it.second })

    fun plan(main: String): List<CompilationUnit> {
        val planned = LinkedHashMap<String, CompilationUnit>()
        visit(leaf(main), planned, HashSet())
        return planned.values.toList()
    }

    private fun visit(name: String, planned: MutableMap<String, CompilationUnit>, visiting: MutableSet<String>) {
        check(visiting.add(name)) { "Module $name depends on itself" }
        val fragments = LinkedHashMap<String, TestModule>().also { collect(name, it) }
        fun leaves(names: (TestModule) -> List<String>) = fragments.values.flatMap(names).filter { it !in fragments }.map(::leaf).distinct()
        val direct = leaves(TestModule::dependencies)
        direct.forEach { if (it !in planned) visit(it, planned, visiting) }
        val transitive = direct.flatMap { listOf(it) + planned.getValue(it).dependencies }.distinct()
        planned[name] = CompilationUnit(name, fragments.values.toList(), transitive, leaves(TestModule::friends))
    }

    private fun collect(name: String, fragments: MutableMap<String, TestModule>) {
        val module = requireNotNull(byName[name]) { "Unknown module $name" }
        module.refines.forEach { collect(it, fragments) }
        fragments.putIfAbsent(name, module)
    }

    private fun leaf(name: String): String = refiners[name]?.last()?.let { leaf(it.name) } ?: name
}
