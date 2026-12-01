package br.com.rendeprato.api.flyer;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/flyer")
@Tag(name = "Flyer", description = "Leitor multimodal de encartes promocionais de supermercado")
public class FlyerController {

    private final FlyerService flyerService;

    public FlyerController(FlyerService flyerService) {
        this.flyerService = flyerService;
    }

    @PostMapping(value = "/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Extrai produtos e precos promocionais de uma foto de encarte (JPEG/PNG/WebP ate 5 MB)")
    public FlyerExtractionResponse extractOffers(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file
    ) {
        return flyerService.extractOffers(jwt, file);
    }
}
