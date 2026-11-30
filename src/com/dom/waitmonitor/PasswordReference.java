package com.dom.waitmonitor;

import java.util.function.Function;

/** Opt-in external password references; the value is never written into XML. */
public final class PasswordReference {
    private PasswordReference() { }
    public static boolean isReference(String value) { return value!=null && value.startsWith("env("); }
    public static String resolve(String reference, Function<String,String> environment) {
        if(reference==null || !reference.matches("env\\([A-Za-z_][A-Za-z0-9_]*\\)"))
            throw new IllegalArgumentException("Invalid environment password reference");
        String name=reference.substring(4,reference.length()-1);
        String value=environment.apply(name);
        if(value==null || value.isEmpty()) throw new IllegalArgumentException("Password environment variable is missing or empty: " + name);
        return value;
    }
}
