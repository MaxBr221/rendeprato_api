package br.com.rendeprato.api.plan;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shared")
@Validated
@Tag(name = "Shared Plans", description = "Consulta publica de resumos compartilhaveis por token (sem dados pessoais)")
public class SharedPlanController {

    private final WeeklyPlanShareAndExportService shareAndExportService;

    public SharedPlanController(WeeklyPlanShareAndExportService shareAndExportService) {
        this.shareAndExportService = shareAndExportService;
    }

    @GetMapping("/{shareToken}")
    @Operation(summary = "Consulta o snapshot publico de um Plano Semanal compartilhado por token")
    public SharedPlanResponse getSharedPlan(
            @PathVariable @NotBlank(message = "shareToken obrigatorio") String shareToken
    ) {
        return shareAndExportService.getSharedPlan(shareToken);
    }
}
