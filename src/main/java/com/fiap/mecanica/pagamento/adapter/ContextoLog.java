package com.fiap.mecanica.pagamento.adapter;

import java.util.UUID;
import java.util.regex.Pattern;

public final class ContextoLog {

    public static final String HEADER_REQUEST_ID = "X-Request-ID";
    public static final String HEADER_TRACEPARENT = "traceparent";
    public static final String MDC_REQUEST_ID = "request_id";
    public static final String MDC_OS_ID = "osId";

    private static final Pattern FORMATO_VALIDO = Pattern.compile("[A-Za-z0-9._-]{1,128}");

    private ContextoLog() {
    }

    public static String resolverRequestId(String valor) {
        if (valor != null && FORMATO_VALIDO.matcher(valor).matches()) {
            return valor;
        }
        return UUID.randomUUID().toString();
    }
}
