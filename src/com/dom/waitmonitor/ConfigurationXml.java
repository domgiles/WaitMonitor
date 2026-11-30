package com.dom.waitmonitor;

import com.dom.waitmonitor.jaxb.WaitMonitor;
import javax.xml.XMLConstants;
import javax.xml.bind.*;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.sax.SAXSource;
import javax.xml.validation.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import java.io.InputStream;
import java.nio.file.*;

final class ConfigurationXml {
    private ConfigurationXml() { }

    static Schema schema() throws Exception {
        SchemaFactory factory=SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        java.net.URL resource=ConfigurationXml.class.getClassLoader().getResource("schema/WaitMonitor.xsd");
        if (resource==null) throw new java.io.IOException("WaitMonitor XML schema resource is missing");
        return factory.newSchema(resource);
    }

    static WaitMonitor read(Path file) throws Exception {
        if (!Files.isRegularFile(file) || !Files.isReadable(file)) throw new ConfigurationException("Cannot read configuration file: " + file + "\nConfiguration paths are relative to the current working directory.\nUse -c <filename> to specify a configuration file.");
        // Avoid the legacy Oracle XML provider selected by service discovery in lib/.
        SAXParserFactory factory=SAXParserFactory.newInstance(
                "com.sun.org.apache.xerces.internal.jaxp.SAXParserFactoryImpl",null);
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        XMLReader reader=factory.newSAXParser().getXMLReader();
        reader.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");
        reader.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        reader.setEntityResolver((publicId,systemId)-> { throw new SAXException("External XML resources are not allowed"); });
        reader.setErrorHandler(new DefaultHandler() {
            @Override public void error(SAXParseException e) throws SAXException { throw e; }
            @Override public void fatalError(SAXParseException e) throws SAXException { throw e; }
        });
        Unmarshaller unmarshaller=JAXBContext.newInstance(WaitMonitor.class).createUnmarshaller();
        unmarshaller.setSchema(schema());
        try (InputStream input=Files.newInputStream(file)) {
            return (WaitMonitor)unmarshaller.unmarshal(new SAXSource(reader,new InputSource(input)));
        }
    }

    static void save(WaitMonitor configuration, Path file) throws Exception {
        Marshaller marshaller=JAXBContext.newInstance(WaitMonitor.class).createMarshaller();
        marshaller.setSchema(schema());
        marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT,true);
        marshaller.setProperty(Marshaller.JAXB_ENCODING,"UTF-8");
        AtomicConfigurationFile.write(file,output->marshaller.marshal(configuration,output));
    }
}
