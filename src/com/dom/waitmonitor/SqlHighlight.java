package com.dom.waitmonitor;

import java.util.*;
import java.util.regex.*;

/** Shared lexical colouring for Swing and terminal SQL displays. */
final class SqlHighlight {
    enum Kind { KEYWORD, STRING, COMMENT, IDENTIFIER, NUMBER }
    record Token(int start,int end,Kind kind) { }
    private static final Pattern TOKENS=Pattern.compile("--[^\\r\\n]*|/\\*[\\s\\S]*?\\*/|'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|\\b(?:select|from|where|and|or|insert|into|values|update|set|delete|merge|join|left|right|inner|outer|on|group|by|order|having|union|all|as|case|when|then|else|end|with|over|partition|distinct|null|is|not|in|exists|begin|declare|return|create|table|commit|rollback)\\b|\\b[0-9]+(?:\\.[0-9]+)?\\b",Pattern.CASE_INSENSITIVE);
    private SqlHighlight() { }
    static List<Token> tokens(String sql) {
        List<Token> result=new ArrayList<>();
        Matcher matcher=TOKENS.matcher(sql);
        while(matcher.find()) {
            String token=matcher.group();
            Kind kind=token.startsWith("--") || token.startsWith("/*") ? Kind.COMMENT
                : token.startsWith("'") ? Kind.STRING : token.startsWith("\"") ? Kind.IDENTIFIER
                : Character.isDigit(token.charAt(0)) ? Kind.NUMBER : Kind.KEYWORD;
            result.add(new Token(matcher.start(),matcher.end(),kind));
        }
        return List.copyOf(result);
    }
    static java.awt.Color colour(Kind kind) {
        switch(kind) {
            case COMMENT:return new java.awt.Color(140,150,140);
            case STRING:return new java.awt.Color(230,185,110);
            case IDENTIFIER:return new java.awt.Color(210,220,210);
            case NUMBER:return new java.awt.Color(120,190,235);
            default:return new java.awt.Color(45,247,14);
        }
    }
}
