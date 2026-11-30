package com.dom.waitmonitor;


import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import com.dom.waitmonitor.jaxb.ObjectFactory;
import com.dom.waitmonitor.jaxb.WaitMonitor;
import com.dom.waitmonitor.jaxb.WaitMonitor;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

import java.security.GeneralSecurityException;

import java.util.List;
import java.util.logging.Logger;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.PBEParameterSpec;

import javax.xml.bind.JAXBContext;
import javax.xml.bind.Marshaller;
import javax.xml.bind.Unmarshaller;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import java.util.Base64.Encoder;
import java.util.Base64.Decoder;

import org.apache.commons.codec.binary.Base64;

//import sun.misc.BASE64Decoder;
//import sun.misc.BASE64Encoder;


public class WaitMonitorFactory {
    private static final Logger logger = Logger.getLogger(WaitMonitorFactory.class.getName());

    public WaitMonitor getCPUMonitorFactory(File file) throws Exception {
        Object obj = null;
        logger.fine("Opening file : " + file.getAbsolutePath());
        if (file.exists()) {
            JAXBContext jaxbcontext = JAXBContext.newInstance(WaitMonitor.class);
            Unmarshaller jaxbUnmarshaller = jaxbcontext.createUnmarshaller();
            SchemaFactory sf = SchemaFactory.newInstance(javax.xml.XMLConstants.W3C_XML_SCHEMA_NS_URI);
            Schema schema = sf.newSchema(getClass().getClassLoader().getResource("schema/WaitMonitor.xsd"));
//            java.net.URL url = file.toURL();
            jaxbUnmarshaller.setSchema(schema);
            Object obj1 = jaxbUnmarshaller.unmarshal(file);
            if (obj1 instanceof WaitMonitor) {
                WaitMonitor waitMonitor = (WaitMonitor)obj1;
                if (encryptPasswords(waitMonitor)) {
                    logger.fine("Passwords in clear text. Encrypting them");
                    saveCPUMonitorFactory(waitMonitor, file);
                }
                logger.fine("Nodes to monitor = " + waitMonitor.getMonitoredDatabase().size());
                return waitMonitor;
            } else {
                throw new Exception("The configuration file does not contain a valid TableDataGenerator definition");
            }
        } else {
            ObjectFactory of = new ObjectFactory();
            return of.createWaitMonitor();
        }

    }

    public static void validateDisplayNames(WaitMonitor configuration) {
        int index = 0;
        for (MonitoredDatabase database : configuration.getMonitoredDatabase()) {
            index++;
            String name = database.getDisplayName();
            if (name == null || name.trim().isEmpty()) {
                throw new IllegalArgumentException("DisplayName is required and must not be blank for monitor " + index);
            }
        }
    }

    public static boolean encryptPasswords(WaitMonitor waitMonitor) throws Exception {

        boolean passwordChanged = false;
        for (MonitoredDatabase monitoredDatabase : (List<MonitoredDatabase>)waitMonitor.getMonitoredDatabase()) {
            String password = monitoredDatabase.getPassword();
            if (!password.startsWith("enc(")) {
                String encryptedPassword = encrypt(password);
                monitoredDatabase.setPassword("enc(" + encryptedPassword + ")");
                passwordChanged = true;
            }
        }
        return passwordChanged;
    }

    private static final char[] PASSWORD = "cA0TcCVrSvczVd3cXmlN".toCharArray();
    private static final byte[] SALT = { (byte)0xde, (byte)0x33, (byte)0x10, (byte)0x12, (byte)0xde, (byte)0x33, (byte)0x10, (byte)0x12, };

    public static String encrypt(String property) throws GeneralSecurityException {
        SecretKeyFactory keyFactory = SecretKeyFactory.getInstance("PBEWithMD5AndDES");
        SecretKey key = keyFactory.generateSecret(new PBEKeySpec(PASSWORD));
        Cipher pbeCipher = Cipher.getInstance("PBEWithMD5AndDES");
        pbeCipher.init(Cipher.ENCRYPT_MODE, key, new PBEParameterSpec(SALT, 20));
        return base64Encode(pbeCipher.doFinal(property.getBytes()));
    }

    private static String base64Encode(byte[] bytes) {
        // NB: This class is internal, and you probably should use another impl
        return Base64.encodeBase64String(bytes);
//        return new BASE64Encoder().encode(bytes);
    }

    public static String decrypt(String property) throws GeneralSecurityException, IOException {
        SecretKeyFactory keyFactory = SecretKeyFactory.getInstance("PBEWithMD5AndDES");
        SecretKey key = keyFactory.generateSecret(new PBEKeySpec(PASSWORD));
        Cipher pbeCipher = Cipher.getInstance("PBEWithMD5AndDES");
        pbeCipher.init(Cipher.DECRYPT_MODE, key, new PBEParameterSpec(SALT, 20));
        return new String(pbeCipher.doFinal(base64Decode(property)));
    }

    private static byte[] base64Decode(String property) throws IOException {
        // NB: This class is internal, and you probably should use another impl
//        return new BASE64Decoder().decodeBuffer(property);
        return Base64.decodeBase64(property);
    }

    public static void saveCPUMonitorFactory(WaitMonitor waitMonitor, File file) throws Exception {
        JAXBContext jaxbcontext = JAXBContext.newInstance("com.dom.waitmonitor.jaxb");
        Marshaller marshaller = jaxbcontext.createMarshaller();
        marshaller.setProperty("jaxb.formatted.output", true);
        marshaller.marshal(waitMonitor, new FileWriter(file));
        logger.fine("Saving file : " + file.getAbsolutePath());
    }

}
