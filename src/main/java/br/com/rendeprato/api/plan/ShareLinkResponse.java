package br.com.rendeprato.api.plan;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Retorno da criacao/consulta de link publico compartilhavel de um Plano Semanal.
 */
public record ShareLinkResponse(
        String shareToken,
        String headline,
        List<String> notes,
        OffsetDateTime createdAt
) {
}
