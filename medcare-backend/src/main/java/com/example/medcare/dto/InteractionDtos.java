package com.example.medcare.dto;

import com.example.medcare.entity.IngredientInteraction;
import com.example.medcare.entity.InteractionSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class InteractionDtos {
    private InteractionDtos() {}

    public record InteractionRequest(
            @NotBlank(message = "Ingredient A is required")
            @Size(max = 160)
            String ingredientA,

            @NotBlank(message = "Ingredient B is required")
            @Size(max = 160)
            String ingredientB,

            @NotNull(message = "Severity is required")
            InteractionSeverity severity,

            @NotBlank(message = "Warning text is required")
            @Size(max = 1000)
            String warningText,

            @NotBlank(message = "Source citation is required")
            @Size(max = 300)
            String source,

            Boolean active
    ) {}

    public record InteractionResponse(
            Long id,
            String ingredientA,
            String ingredientB,
            InteractionSeverity severity,
            boolean serious,
            String warningText,
            String source,
            boolean active,
            Instant updatedAt
    ) {
        public static InteractionResponse from(IngredientInteraction e) {
            return new InteractionResponse(
                    e.getId(),
                    e.getIngredientA(),
                    e.getIngredientB(),
                    e.getSeverity(),
                    e.getSeverity().isSerious(),
                    e.getWarningText(),
                    e.getSource(),
                    e.isActive(),
                    e.getUpdatedAt()
            );
        }
    }

    public record InteractionMatch(
            Long interactionId,
            String ingredientA,
            String ingredientB,
            InteractionSeverity severity,
            boolean serious,
            String warningText,
            String source,
            List<String> matchedMedicines
    ) {}

    public record InteractionCheckResponse(
            boolean hasMatches,
            boolean requiresPharmacistReview,
            int totalRulesChecked,
            List<InteractionMatch> matches,
            String notice
    ) {}
}
