package com.example.medcare.ai;

import com.example.medcare.dto.AiDtos;
import com.example.medcare.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final GeminiClientFactory geminiClientFactory;
    private final PharmacyAssistantService assistantService;
    private final CartSafetyService cartSafetyService;

    @GetMapping("/status")
    public AiDtos.AiStatusResponse status() {
        boolean live = geminiClientFactory.isConfigured();
        return new AiDtos.AiStatusResponse(
                geminiClientFactory.getMode(),
                geminiClientFactory.getModelName(),
                live,
                live
                        ? "Connected to Google Gemini (" + geminiClientFactory.getModelName() + ")"
                        : "Running in deterministic LOCAL_DB_FALLBACK mode (set GEMINI_API_KEY for live Gemini responses)"
        );
    }

    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamChat(
            @RequestParam(required = false) String sessionId,
            @RequestParam String message) {
        return assistantService.streamChat(sessionId, message);
    }

    @PostMapping("/safety-check")
    public AiDtos.SafetyCheckResponse safetyCheck(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody(required = false) AiDtos.SafetyCheckRequest request) {
        return cartSafetyService.checkSafety(
                user.getId(),
                request != null ? request.medicineIds() : null
        );
    }
}
