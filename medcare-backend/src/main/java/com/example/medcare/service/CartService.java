package com.example.medcare.service;

import com.example.medcare.dto.CartDtos;
import com.example.medcare.entity.CartItem;
import com.example.medcare.entity.Medicine;
import com.example.medcare.entity.User;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.CartItemRepository;
import com.example.medcare.repository.MedicineRepository;
import com.example.medcare.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CartService {

    private final CartItemRepository cartItemRepository;
    private final MedicineRepository medicineRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public CartDtos.CartSummaryResponse getCart(Long userId) {
        List<CartItem> items = cartItemRepository.findByUserIdOrderByIdAsc(userId);
        List<CartDtos.CartItemResponse> responses = items.stream()
                .map(CartDtos.CartItemResponse::from)
                .toList();

        int totalItems = responses.stream().mapToInt(response -> response.quantity()).sum();
        BigDecimal totalAmount = responses.stream()
                .map(response -> response.lineTotal())
                .reduce(BigDecimal.ZERO, (left, right) -> left.add(right));
        boolean requiresRx = items.stream().anyMatch(i -> i.getMedicine().isRxRequired());
        boolean requiresSubApproval = items.stream().anyMatch(i -> i.getSubstitutedFromMedicineId() != null);

        return new CartDtos.CartSummaryResponse(responses, totalItems, totalAmount, requiresRx, requiresSubApproval);
    }

    @Transactional
    public CartDtos.CartSummaryResponse addItem(Long userId, CartDtos.AddToCartRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Medicine medicine = medicineRepository.findById(req.medicineId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found: " + req.medicineId()));

        if (!medicine.isActive()) {
            throw new BadRequestException(medicine.getName() + " is currently discontinued");
        }
        if (medicine.getStockQuantity() <= 0) {
            throw new BadRequestException(medicine.getName() + " is out of stock. Check available substitutes.");
        }

        CartItem item = cartItemRepository.findByUserIdAndMedicineId(userId, medicine.getId())
                .orElseGet(() -> CartItem.builder()
                        .user(user)
                        .medicine(medicine)
                        .quantity(0)
                        .build());

        int newQty = item.getQuantity() + req.quantity();
        if (newQty > medicine.getStockQuantity()) {
            throw new BadRequestException("Only " + medicine.getStockQuantity() + " unit(s) of "
                    + medicine.getName() + " available in stock");
        }

        if (req.substitutedFromMedicineId() != null) {
            Medicine original = medicineRepository.findById(req.substitutedFromMedicineId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Original medicine for substitution not found: " + req.substitutedFromMedicineId()));
            item.setSubstitutedFromMedicineId(original.getId());
            item.setSubstitutedFromMedicineName(original.getName());
        }

        item.setQuantity(newQty);
        cartItemRepository.save(item);
        return getCart(userId);
    }

    @Transactional
    public CartDtos.CartSummaryResponse updateQuantity(Long userId, Long itemId, int quantity) {
        CartItem item = cartItemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found"));
        Medicine medicine = item.getMedicine();
        if (quantity > medicine.getStockQuantity()) {
            throw new BadRequestException("Only " + medicine.getStockQuantity() + " unit(s) of "
                    + medicine.getName() + " available in stock");
        }
        item.setQuantity(quantity);
        cartItemRepository.save(item);
        return getCart(userId);
    }

    @Transactional
    public CartDtos.CartSummaryResponse removeItem(Long userId, Long itemId) {
        CartItem item = cartItemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found"));
        cartItemRepository.delete(item);
        return getCart(userId);
    }

    @Transactional
    public void clearCart(Long userId) {
        cartItemRepository.deleteByUserId(userId);
    }
}
