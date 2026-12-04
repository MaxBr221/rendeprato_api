package br.com.rendeprato.api.common;

/**
 * Excecao lancada quando o usuario atinge a cota mensal do plano FREE (HTTP 402 Payment Required).
 */
public class QuotaExceededException extends RuntimeException {

    private final String code;
    private final String resource;
    private final int used;
    private final int limit;
    private final String effectiveTier;

    public QuotaExceededException(
            String message,
            String code,
            String resource,
            int used,
            int limit,
            String effectiveTier
    ) {
        super(message);
        this.code = code;
        this.resource = resource;
        this.used = used;
        this.limit = limit;
        this.effectiveTier = effectiveTier;
    }

    public String getCode() {
        return code;
    }

    public String getResource() {
        return resource;
    }

    public int getUsed() {
        return used;
    }

    public int getLimit() {
        return limit;
    }

    public String getEffectiveTier() {
        return effectiveTier;
    }
}
