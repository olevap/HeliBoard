// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.grammar;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.XMLReader;

/**
 * Tastiera BB: LanguageTool imposta opzioni dei parser XML specifiche di Xerces (es. "load-external-dtd")
 * che il parser di Android (Expat) non conosce e rifiuta con un'eccezione. Le chiamate vengono reindirizzate qui
 * in fase di compilazione (vedi RegexCompatFactory in app/build.gradle.kts) e le opzioni sconosciute vengono ignorate.
 */
public final class XmlCompat {
    private XmlCompat() {}

    public static void xr_setFeature(final XMLReader reader, final String name, final boolean value) {
        try {
            reader.setFeature(name, value);
        } catch (Exception ignored) { } // SAXNotRecognizedException / SAXNotSupportedException
    }

    public static void spf_setFeature(final SAXParserFactory factory, final String name, final boolean value) {
        try {
            factory.setFeature(name, value);
        } catch (Exception ignored) { }
    }

    public static void spf_setXIncludeAware(final SAXParserFactory factory, final boolean value) {
        try {
            factory.setXIncludeAware(value);
        } catch (UnsupportedOperationException ignored) { }
    }

    public static void dbf_setFeature(final DocumentBuilderFactory factory, final String name, final boolean value) {
        try {
            factory.setFeature(name, value);
        } catch (Exception ignored) { }
    }

    public static void dbf_setXIncludeAware(final DocumentBuilderFactory factory, final boolean value) {
        try {
            factory.setXIncludeAware(value);
        } catch (UnsupportedOperationException ignored) { }
    }
}
