package br.com.rendeprato.api.food;

import java.util.List;
import org.springframework.data.domain.Page;

public record TacoPageResponse(
        List<TacoFoodResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static TacoPageResponse from(Page<TacoFood> pageResult) {
        return new TacoPageResponse(
                pageResult.getContent().stream().map(TacoFoodResponse::from).toList(),
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
