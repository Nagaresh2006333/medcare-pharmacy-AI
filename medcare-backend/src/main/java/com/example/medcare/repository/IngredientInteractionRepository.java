package com.example.medcare.repository;

import com.example.medcare.entity.IngredientInteraction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IngredientInteractionRepository extends JpaRepository<IngredientInteraction, Long> {
    List<IngredientInteraction> findByActiveTrueOrderBySeverityDescIdDesc();
    List<IngredientInteraction> findAllByOrderByIdDesc();
    Optional<IngredientInteraction> findByIngredientAIgnoreCaseAndIngredientBIgnoreCase(String ingredientA, String ingredientB);
}
