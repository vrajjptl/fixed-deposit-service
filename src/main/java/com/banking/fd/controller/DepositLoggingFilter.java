package com.banking.fd.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class DepositLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DepositLoggingFilter.class);

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/v1/deposits");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        RequestLogContext context = new RequestLogContext();
        request.setAttribute(RequestLogContext.ATTRIBUTE_NAME, context);
        long startNanos = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            if (context.getMaskedAccount() != null) {
                log.info(
                        "transactionRef={} outcome={} maskedAccount={} durationMs={}",
                        context.getTransactionRef(),
                        context.getOutcome(),
                        context.getMaskedAccount(),
                        durationMs
                );
            } else {
                log.info(
                        "transactionRef={} outcome={} durationMs={}",
                        context.getTransactionRef(),
                        context.getOutcome(),
                        durationMs
                );
            }
        }
    }
}
