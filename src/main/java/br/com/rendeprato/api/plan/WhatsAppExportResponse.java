package br.com.rendeprato.api.plan;

import java.util.List;

/**
 * Resumo formatado pronto para compartilhamento no WhatsApp.
 */
public record WhatsAppExportResponse(
        String headline,
        String text,
        List<String> notes
) {
}
