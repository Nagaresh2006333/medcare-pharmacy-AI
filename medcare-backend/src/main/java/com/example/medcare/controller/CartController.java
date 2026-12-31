package com.example.medcare.controller;

import com.example.medcare.dto.CartDtos;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.CartService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @GetMapping
    public CartDtos.CartSummaryResponse getCart(@AuthenticationPrincipal CustomUserDetails user) {
        return cartService.getCart(user.getId());
    }

    @PostMapping
    public CartDtos.CartSummaryResponse addItem(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody CartDtos.AddToCartRequest request) {
        return cartService.addItem(user.getId(), request);
    }

    @PutMapping("/{itemId}")
    public CartDtos.CartSummaryResponse updateQuantity(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long itemId,
            @Valid @RequestBody CartDtos.UpdateCartQuantityRequest request) {
        return cartService.updateQuantity(user.getId(), itemId, request.quantity());
    }

    @DeleteMapping("/{itemId}")
    public CartDtos.CartSummaryResponse removeItem(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long itemId) {
        return cartService.removeItem(user.getId(), itemId);
    }

    @DeleteMapping
    public ResponseEntity<Void> clearCart(@AuthenticationPrincipal CustomUserDetails user) {
        cartService.clearCart(user.getId());
        return ResponseEntity.noContent().build();
    }
}
