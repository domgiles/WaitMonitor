package com.dom.waitmonitor;


import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import com.dom.waitmonitor.jaxb.WaitMonitor;

import java.io.File;
import java.io.IOException;

import java.security.GeneralSecurityException;

import java.util.List;
import java.util.logging.Logger;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.PBEParameterSpec;



import org.apache.commons.codec.binary.Base64;

//import sun.misc.BASE64Decoder;
//import sun.misc.BASE64Encoder;


public class WaitMonitorFactory {
    private static final Logger logger = Logger.getLogger(WaitMonitorFactory.class.getName());

    public WaitMonitor getCPUMonitorFactory(File file) throws Exception {
        WaitMonitor configuration=ConfigurationXml.read(file.toPath());
        validateConfiguration(configuration);
        if (encryptPasswords(configuration)) saveCPUMonitorFactory(configuration,file);
        return configuration;
    }

    public static void validateConfiguration(WaitMonitor configuration) {
        if (configuration == null || configuration.getMonitoredDatabase().isEmpty()) {
            throw new IllegalArgumentException("At least one monitored database is required");
        }
        validateDisplayNames(configuration);
        int index=0;
        for (MonitoredDatabase database:configuration.getMonitoredDatabase()) {
            index++;
            com.dom.waitmonitor.ash.AshAccess.forMonitor(database);
            if (database.getUsername()==null || database.getUsername().trim().isEmpty()) throw new IllegalArgumentException("Username is required for monitor " + index);
            if (database.getConnectString()==null || database.getConnectString().trim().isEmpty()) throw new IllegalArgumentException("ConnectString is required for monitor " + index);
            String password=database.getPassword();
            if (password==null || password.isEmpty()) throw new IllegalArgumentException("Password is required for monitor " + index);
            if (password.startsWith("enc(") || PasswordReference.isReference(password)) {
                try { decryptPassword(password); }
                catch (Exception e) { throw new IllegalArgumentException("Invalid password or password reference for monitor " + index); }
            }
        }
    }

    public static String decryptPassword(String password) throws Exception {
        if(PasswordReference.isReference(password)) return PasswordReference.resolve(password,System::getenv);
        if (password==null || !password.startsWith("enc(") || !password.endsWith(")")) throw new IllegalArgumentException("Invalid encrypted password format");
        String value=password.substring(4,password.length()-1);
        if (value.isEmpty() || !value.matches("[A-Za-z0-9+/]+={0,2}") || value.length()%4!=0) throw new IllegalArgumentException("Invalid encrypted password format");
        return decrypt(value);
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
            if (PasswordReference.isReference(password)) {
                PasswordReference.resolve(password,System::getenv);
            } else if (!password.startsWith("enc(")) {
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

    public static void saveCPUMonitorFactory(WaitMonitor configuration, File file) throws Exception {
        validateConfiguration(configuration);
        ConfigurationXml.save(configuration,file.toPath());
        logger.fine("Configuration saved");
    }
}
