package gg.sona.sora.fuzz.generate

class ClassModel(val name: String, val form: ClassForm, val parent: ClassModel?) {
    val fields = ArrayList<Variable>()
    val extras = ArrayList<Variable>()
    val methods = ArrayList<FunctionModel>()
    val children = ArrayList<ClassModel>()
    val entries = ArrayList<String>()

    val isAbstract: Boolean get() = form == ClassForm.INTERFACE || form == ClassForm.ABSTRACT

    val allFields: List<Variable> get() = parent?.allFields.orEmpty() + fields + extras

    val allMethods: List<FunctionModel> get() = parent?.allMethods.orEmpty() + methods

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = name.hashCode()
}
