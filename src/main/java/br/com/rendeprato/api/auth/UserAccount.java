package br.com.rendeprato.api.auth;

import br.com.rendeprato.api.common.TagNormalizer;
import br.com.rendeprato.api.planner.GoalType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Conta de usuario autenticavel e suas preferencias nutricionais padrao.
 */
@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, unique = true, length = 180)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private UserRole role;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "default_weekly_budget_brl", precision = 10, scale = 2)
    private BigDecimal defaultWeeklyBudgetBrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_goal", length = 32)
    private GoalType defaultGoal;

    @Column(name = "default_daily_protein_target_grams")
    private Integer defaultDailyProteinTargetGrams;

    @Column(name = "default_excluded_tags", nullable = false, length = 500)
    private String defaultExcludedTagsRaw = "";

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected UserAccount() {
    }

    public UserAccount(String name, String email, String passwordHash, UserRole role) {
        this.name = normalizeName(name);
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.role = role != null ? role : UserRole.USER;
        this.active = true;
        this.defaultExcludedTagsRaw = "";
    }

    /**
     * Normaliza e-mail para comparacao e persistencia case-insensitive.
     */
    public static String normalizeEmail(String rawEmail) {
        return rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeName(String rawName) {
        return rawName == null ? "" : rawName.trim();
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /**
     * Atualiza dados cadastrais editaveis e preferencias nutricionais do usuario.
     */
    public void updateProfile(
            String name,
            BigDecimal defaultWeeklyBudgetBrl,
            GoalType defaultGoal,
            Integer defaultDailyProteinTargetGrams,
            Collection<String> defaultExcludedTags
    ) {
        this.name = normalizeName(name);
        this.defaultWeeklyBudgetBrl = defaultWeeklyBudgetBrl;
        this.defaultGoal = defaultGoal;
        this.defaultDailyProteinTargetGrams = defaultDailyProteinTargetGrams;
        Set<String> normalizedTags = TagNormalizer.normalize(defaultExcludedTags);
        String serializedTags = normalizedTags.isEmpty()
                ? ""
                : String.join(",", new TreeSet<>(normalizedTags));
        if (serializedTags.length() > 500) {
            throw new IllegalArgumentException("Lista de tags excluidas excede o limite de 500 caracteres.");
        }
        this.defaultExcludedTagsRaw = serializedTags;
    }

    public Set<String> getDefaultExcludedTags() {
        if (defaultExcludedTagsRaw == null || defaultExcludedTagsRaw.isBlank()) {
            return Set.of();
        }
        Set<String> tags = new LinkedHashSet<>();
        for (String part : defaultExcludedTagsRaw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                tags.add(trimmed);
            }
        }
        return Collections.unmodifiableSet(tags);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public BigDecimal getDefaultWeeklyBudgetBrl() {
        return defaultWeeklyBudgetBrl;
    }

    public GoalType getDefaultGoal() {
        return defaultGoal;
    }

    public Integer getDefaultDailyProteinTargetGrams() {
        return defaultDailyProteinTargetGrams;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
