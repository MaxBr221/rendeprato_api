package br.com.rendeprato.api.auth;

import br.com.rendeprato.api.planner.GoalType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;

/**
 * Representacao publica do perfil e preferencias nutricionais do usuario autenticado.
 */
public record UserProfileResponse(
        Long id,
        String name,
        String email,
        UserRole role,
        BigDecimal defaultWeeklyBudgetBrl,
        GoalType defaultGoal,
        Integer defaultDailyProteinTargetGrams,
        Set<String> defaultExcludedTags,
        OffsetDateTime createdAt
) {

    public static UserProfileResponse from(UserAccount user) {
        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getDefaultWeeklyBudgetBrl(),
                user.getDefaultGoal(),
                user.getDefaultDailyProteinTargetGrams(),
                user.getDefaultExcludedTags(),
                user.getCreatedAt()
        );
    }
}
