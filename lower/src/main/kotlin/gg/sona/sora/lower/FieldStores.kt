package gg.sona.sora.lower

import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp

internal class FieldStores(private val module: MirModule, fields: FieldTable) {
    private val stores = HashMap<Int, ArrayList<FieldStore>>()
    private val unclear = HashSet<Int>()
    private val initial = fields.contents.values.flatten().groupBy({ it.slot.number }, { it.target })

    init {
        module.functions.forEachIndexed { index, function ->
            for (instruction in 0..<function.heads.size) {
                val op = function.op(instruction)
                val address = function.first[instruction]
                val isStore = op == MirOp.STORE || op == MirOp.ATOMIC_EXCHANGE || op == MirOp.COMPARE_EXCHANGE
                if (!isStore || function.op(address) != MirOp.OFFSET || function.third[address] == 0) continue
                val field = function.third[address]
                if (op == MirOp.STORE) stores.getOrPut(field) { ArrayList(1) }.add(FieldStore(index, function.first[address], function.second[instruction]))
                else unclear.add(field)
            }
        }
    }

    fun of(field: Int): List<FieldStore> = stores[field].orEmpty()

    fun single(field: Int): FieldStore? = if (field in unclear || initial[field].orEmpty().any { it != null }) null else stores[field]?.singleOrNull()

    fun initial(field: Int): Int? = if (field in unclear || field in stores) null else initial[field]?.singleOrNull()
}
