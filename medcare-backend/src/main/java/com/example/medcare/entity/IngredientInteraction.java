package com.example.medcare.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Admin-managed verified ingredient-pair interactions table.
 * Intentionally NOT seeded with any invented interaction data.
 */
@Entity
@Table(name = "ingredient_interactions", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"ingredient_a", "ingredient_b"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngredientInteraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ingredient_a", nullable = false, length = 160)
    private String ingredientA;

    @Column(name = "ingredient_b", nullable = false, length = 160)
    private String ingredientB;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InteractionSeverity severity;

    @Column(nullable = false, length = 1000)
    private String warningText;

    @Column(nullable = false, length = 300)
    private String source;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @PrePersist
    @PreUpdate
    void onSave() {
        this.updatedAt = Instant.now();
    }
}
