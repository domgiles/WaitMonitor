package com.dom.waitmonitor;

import java.io.IOException;

/** An actionable configuration-file error safe to present without a stack trace. */
public final class ConfigurationException extends IOException {
    public ConfigurationException(String message) { super(message); }
}
