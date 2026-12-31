package com.example.medcare.controller;

import com.example.medcare.dto.InteractionDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.entity.Role;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.IngredientOverlapService;
import com.example.medcare.service.InteractionCheckService;
import com.example.medcare.service.OrderBillPdfService;
import com.example.medcare.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final OrderBillPdfService orderBillPdfService;
    private final IngredientOverlapService ingredientOverlapService;
    private final InteractionCheckService interactionCheckService;

    @GetMapping("/check-ingredient-overlap")
    public OrderDtos.IngredientOverlapResponse checkIngredientOverlap(
            @AuthenticationPrincipal CustomUserDetails user) {
        return ingredientOverlapService.checkCartAgainstActiveOrders(user.getId());
    }

    @GetMapping("/check-interactions")
    public InteractionDtos.InteractionCheckResponse checkInteractions(
            @AuthenticationPrincipal CustomUserDetails user) {
        return interactionCheckService.checkCartAndActiveOrders(user.getId());
    }

    @PostMapping
    public ResponseEntity<OrderDtos.OrderResponse> placeOrder(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody OrderDtos.PlaceOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.placeOrder(user.getId(), request));
    }

    @GetMapping("/my")
    public List<OrderDtos.OrderResponse> myOrders(@AuthenticationPrincipal CustomUserDetails user) {
        return orderService.listMyOrders(user.getId());
    }

    @GetMapping("/{id}")
    public OrderDtos.OrderResponse getOrder(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        return orderService.getOrderForUser(user.getId(), id, user.getRole() == Role.ROLE_ADMIN);
    }

    @GetMapping("/{id}/bill")
    public ResponseEntity<byte[]> downloadBill(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        OrderDtos.OrderResponse order = orderService.getOrderForUser(
                user.getId(), id, user.getRole() == Role.ROLE_ADMIN);
        byte[] pdf = orderBillPdfService.generateBillPdf(order);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"medcare-bill-order-" + order.id() + ".pdf\"")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0")
                .body(pdf);
    }

    @PostMapping("/{id}/cancel")
    public OrderDtos.OrderResponse cancelOrder(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        return orderService.cancelOrder(user.getId(), id, user.getRole() == Role.ROLE_ADMIN);
    }
}
