package subclasses

import platform.Foundation.NSXMLParser
import platform.Foundation.NSXMLParserDelegateProtocol
import platform.darwin.NSObject

class Outline : NSObject(), NSXMLParserDelegateProtocol {
    val lines = ArrayList<String>()
    private var depth = 0

    override fun parser(parser: NSXMLParser, didStartElement: String, namespaceURI: String?, qualifiedName: String?, attributes: Map<Any?, *>) {
        lines.add("  ".repeat(depth++) + didStartElement + attributes.entries.joinToString("") { " ${it.key}=${it.value}" })
    }

    override fun parser(parser: NSXMLParser, didEndElement: String, namespaceURI: String?, qualifiedName: String?) {
        depth--
    }
}
