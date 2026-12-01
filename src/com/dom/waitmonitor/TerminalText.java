package com.dom.waitmonitor;

/** Database and configuration text must never become terminal control sequences. */
final class TerminalText {
    private TerminalText() { }
    static String safe(String text) {
        if(text==null) return "";
        StringBuilder result=new StringBuilder();
        text.codePoints().forEach(c->{
            int type=Character.getType(c);
            if(Character.isISOControl(c) || type==Character.FORMAT || type==Character.LINE_SEPARATOR || type==Character.PARAGRAPH_SEPARATOR)
                result.append(' ');
            else result.appendCodePoint(c);
        });
        return result.toString();
    }
    static String fit(String text,int width) {
        String value=safe(text);
        return dev.tamboui.text.CharWidth.substringByWidth(value,Math.max(0,width));
    }
}
