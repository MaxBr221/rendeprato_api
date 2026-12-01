package br.com.rendeprato.api.plan;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/plans/{planId}")
@Validated
@Tag(name = "Plans", description = "Compartilhamento publico e exportacao WhatsApp/PDF de Planos Semanais")
public class WeeklyPlanShareController {

    private final WeeklyPlanShareAndExportService shareAndExportService;

    public WeeklyPlanShareController(WeeklyPlanShareAndExportService shareAndExportService) {
        this.shareAndExportService = shareAndExportService;
    }

    @PostMapping("/share")
    @Operation(summary = "Gera ou retorna o token publico compartilhavel do Plano Semanal")
    public ShareLinkResponse createOrGetShare(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "planId deve ser positivo") Long planId
    ) {
        return shareAndExportService.createOrGetShare(jwt, planId);
    }

    @DeleteMapping("/share")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoga o link publico compartilhavel do Plano Semanal")
    public void revokeShare(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "planId deve ser positivo") Long planId
    ) {
        shareAndExportService.revokeShare(jwt, planId);
    }

    @GetMapping("/export/whatsapp")
    @Operation(summary = "Exporta lista de compras por setor, roteiro culinario e aviso CFN formatados para WhatsApp")
    public WhatsAppExportResponse exportWhatsApp(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "planId deve ser positivo") Long planId
    ) {
        return shareAndExportService.exportWhatsApp(jwt, planId);
    }

    @GetMapping(value = "/export/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Exporta o Plano Semanal em PDF com lista por setor, roteiro culinario e aviso CFN")
    public ResponseEntity<byte[]> exportPdf(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "planId deve ser positivo") Long planId
    ) {
        byte[] pdfBytes = shareAndExportService.exportPdf(jwt, planId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("rendeprato-plano-" + planId + ".pdf")
                .build());
        return ResponseEntity.ok().headers(headers).body(pdfBytes);
    }
}
