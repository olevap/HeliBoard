Copia di "segment" 2.0.3 (https://github.com/loomchild/segment, licenza MIT, vedi LICENSE.txt),
usata da LanguageTool per dividere il testo in frasi. Modifiche per Android:
- niente validazione XML Schema in Srx2SaxParser (Android non ha il validatore);
- tolte da Util le funzioni JAXB/XSLT e le classi che le usano (parser SRX 1.0, StAX, trasformatori);
- Buffer.isEmpty() reso pubblico (compatibilità con CharSequence di Java 15+).
