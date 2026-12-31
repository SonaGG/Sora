package gg.sona.sora.lower.ownership

internal sealed interface Step {
    val site: Site

    class Plain(override val site: Site, val parts: List<Step> = emptyList(), val canThrow: Boolean = false) : Step

    class Kept(override val site: Site, val parts: List<Step>, val place: String) : Step

    class Null(override val site: Site) : Step

    class Never(override val site: Site) : Step

    class Truth(override val site: Site, val value: Boolean) : Step

    class Not(override val site: Site, val value: Step) : Step

    class IsNull(override val site: Site, val value: Step) : Step

    class NotNull(override val site: Site, val value: Step) : Step

    class Uncertain(override val site: Site, val value: Step) : Step

    class Read(override val site: Site, val variable: Variable, val spot: Spot? = null) : Step

    class Declare(override val site: Site, val variable: Variable, val value: Step?, val moves: Boolean) : Step

    class Assign(override val site: Site, val variable: Variable, val value: Step, val spot: Spot? = null) : Step

    class ReadField(override val site: Site, val receiver: Step?, val field: Field, val type: ValueType) : Step

    class WriteField(override val site: Site, val receiver: Step?, val field: Field, val type: ValueType, val value: Step, val spot: Spot? = null, val isReplaceable: Boolean = false) : Step

    class Singleton(override val site: Site, val type: ValueType) : Step

    class Call(
        override val site: Site,
        val contract: Contract,
        val arguments: List<Step?>,
        val type: ValueType,
        val slots: List<Variable> = arguments.map { Variable(null, type, site) },
        val isSuper: Boolean = false,
    ) : Step

    class Agree(override val site: Site, val name: String, val demands: List<Pair<Variable, Demand>>) : Step

    class Reserved(override val site: Site, val name: String, val variables: List<Variable>, val body: Step) : Step

    class Received(override val site: Site, val contract: Contract, val value: Step, val type: ValueType) : Step

    class Require(override val site: Site, val type: ValueType, val name: String, val isSent: Boolean) : Step

    class Invoke(override val site: Site, val function: Step, val arguments: List<Step>) : Step

    class Lambda(
        override val site: Site,
        val parameters: List<Variable>,
        val label: Label,
        val returned: ValueType,
        val bound: List<Step>,
        val captures: List<Capture>,
        val body: Step,
    ) : Step

    class Block(override val site: Site, val steps: List<Step>) : Step

    class Labeled(override val site: Site, val label: Label, val body: Step) : Step

    class Jump(override val site: Site, val label: Label, val value: Step?) : Step

    class Loop(override val site: Site, val exit: Label, val next: Label, val condition: Step, val body: Step?, val testsFirst: Boolean) : Step

    class Choice(override val site: Site, val branches: List<Branch>) : Step

    class Branch(val condition: Step, val value: Step)

    class Throw(override val site: Site, val value: Step, val types: Set<String>) : Step

    class Attempt(override val site: Site, val body: Step, val handlers: List<Handler>, val finalizer: Step?) : Step

    class Handler(val variable: Variable, val type: String, val body: Step)

    class Nested(override val site: Site, val functions: List<CheckedFunction>) : Step
}
