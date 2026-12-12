// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.grammar.compat

import org.xml.sax.ErrorHandler
import org.w3c.dom.ls.LSResourceResolver
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParser
import javax.xml.parsers.SAXParserFactory
import javax.xml.transform.Source
import javax.xml.validation.Schema
import javax.xml.validation.SchemaFactory
import javax.xml.validation.Validator
import javax.xml.validation.ValidatorHandler

/**
 * Tastiera BB: LanguageTool fa validare con XML Schema le regole di divisione in frasi (SRX, libreria "segment").
 * Android non ha un validatore XML Schema, quindi qui ne installiamo uno che accetta tutto: i file SRX sono
 * quelli inclusi in LanguageTool e sono già validi. Le classi vengono trovate tramite proprietà di sistema.
 */
object XmlCompat {
    @Volatile private var installed = false

    @Synchronized
    fun install() {
        if (installed) return
        val schemaKey = SchemaFactory::class.java.name + ":" + XMLConstants.W3C_XML_SCHEMA_NS_URI
        val schemaMissing = runCatching { SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI) }.isFailure
        if (schemaMissing) {
            System.setProperty(schemaKey, AcceptAllSchemaFactory::class.java.name)
            // the platform SAX parser factory refuses setSchema(), so wrap it
            LenientSAXParserFactory.delegateClass = SAXParserFactory.newInstance().javaClass
            System.setProperty(SAXParserFactory::class.java.name, LenientSAXParserFactory::class.java.name)
        }
        installed = true
    }
}

class AcceptAllSchemaFactory : SchemaFactory() {
    private var errorHandler: ErrorHandler? = null
    private var resolver: LSResourceResolver? = null
    override fun isSchemaLanguageSupported(schemaLanguage: String?) = schemaLanguage == XMLConstants.W3C_XML_SCHEMA_NS_URI
    override fun setErrorHandler(errorHandler: ErrorHandler?) { this.errorHandler = errorHandler }
    override fun getErrorHandler() = errorHandler
    override fun setResourceResolver(resourceResolver: LSResourceResolver?) { resolver = resourceResolver }
    override fun getResourceResolver() = resolver
    override fun newSchema(schemas: Array<out Source>?): Schema = AcceptAllSchema()
    override fun newSchema(): Schema = AcceptAllSchema()
}

class AcceptAllSchema : Schema() {
    override fun newValidator(): Validator = throw UnsupportedOperationException("no XML Schema validation on Android")
    override fun newValidatorHandler(): ValidatorHandler = throw UnsupportedOperationException("no XML Schema validation on Android")
}

/** Delegates to the platform factory but ignores schemas (Android cannot validate them). */
class LenientSAXParserFactory : SAXParserFactory() {
    private val delegate: SAXParserFactory = delegateClass!!.getDeclaredConstructor().newInstance()
    override fun newSAXParser(): SAXParser {
        delegate.isNamespaceAware = isNamespaceAware
        delegate.isValidating = isValidating
        return delegate.newSAXParser()
    }
    override fun setFeature(name: String?, value: Boolean) = delegate.setFeature(name, value)
    override fun getFeature(name: String?) = delegate.getFeature(name)
    override fun setSchema(schema: Schema?) {} // ignored on purpose
    override fun getSchema(): Schema? = null

    companion object {
        @JvmStatic var delegateClass: Class<out SAXParserFactory>? = null
    }
}
