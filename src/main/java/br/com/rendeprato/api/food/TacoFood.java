package br.com.rendeprato.api.food;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Registro oficial de composicao nutricional por 100g da Tabela TACO (NEPA/UNICAMP).
 */
@Entity
@Table(name = "taco_foods")
public class TacoFood {

    @Id
    @Column(name = "taco_code", nullable = false)
    private Integer tacoCode;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(name = "taco_category", nullable = false, length = 100)
    private String tacoCategory;

    @Column(name = "kcal_per_100g", nullable = false, precision = 10, scale = 2)
    private BigDecimal kcalPer100g;

    @Column(name = "protein_per_100g", nullable = false, precision = 10, scale = 2)
    private BigDecimal proteinPer100g;

    @Column(name = "carbs_per_100g", nullable = false, precision = 10, scale = 2)
    private BigDecimal carbsPer100g;

    @Column(name = "fat_per_100g", nullable = false, precision = 10, scale = 2)
    private BigDecimal fatPer100g;

    @Column(name = "fiber_per_100g", nullable = false, precision = 10, scale = 2)
    private BigDecimal fiberPer100g;

    @Column(name = "sodium_mg_per_100g", nullable = false, precision = 10, scale = 2)
    private BigDecimal sodiumMgPer100g;

    protected TacoFood() {
    }

    public Integer getTacoCode() {
        return tacoCode;
    }

    public String getDescription() {
        return description;
    }

    public String getTacoCategory() {
        return tacoCategory;
    }

    public BigDecimal getKcalPer100g() {
        return kcalPer100g;
    }

    public BigDecimal getProteinPer100g() {
        return proteinPer100g;
    }

    public BigDecimal getCarbsPer100g() {
        return carbsPer100g;
    }

    public BigDecimal getFatPer100g() {
        return fatPer100g;
    }

    public BigDecimal getFiberPer100g() {
        return fiberPer100g;
    }

    public BigDecimal getSodiumMgPer100g() {
        return sodiumMgPer100g;
    }
}
