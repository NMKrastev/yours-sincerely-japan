package com.yourssincerelyjapan.logging;

import ch.qos.logback.classic.spi.IThrowableProxy;
import org.springframework.boot.logging.logback.ExtendedWhitespaceThrowableProxyConverter;

/**
 * The details of an error in the log, without email addresses (see logback-spring.xml). A mail server's answer names
 * the recipient, and MySQL names the address that is already taken.
 */
public class MaskedErrorConverter extends ExtendedWhitespaceThrowableProxyConverter {

    @Override
    protected String throwableProxyToString(IThrowableProxy error) {

        return EmailMask.mask(super.throwableProxyToString(error));
    }
}
