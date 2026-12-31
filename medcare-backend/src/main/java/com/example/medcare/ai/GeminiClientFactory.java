package com.example.medcare.ai;

import com.google.genai.Client;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Slf4j
@Component
public class GeminiClientFactory {

    public static final String MODE_LIVE = "GEMINI_LIVE";
    public static final String MODE_FALLBACK = "LOCAL_DB_FALLBACK";

    @Getter
    private final String modelName;
    @Getter
    private final boolean configured;
    private final ChatClient chatClient;

    public GeminiClientFactory(
            @Value("${medcare.ai.api-key:}") String apiKey,
            @Value("${medcare.ai.model:gemini-3.5-flash-lite}") String modelName,
            SessionMemoryAdvisor sessionMemoryAdvisor,
            PharmacyTools pharmacyTools) {

        this.modelName = (modelName == null || modelName.isBlank()) ? "gemini-3.5-flash-lite" : modelName.trim();

        ChatClient initialized = null;
        boolean isLive = false;

        if (apiKey != null && !apiKey.isBlank()) {
            try {
                Client genAiClient = Client.builder()
                        .apiKey(apiKey.trim())
                        .build();

                // IMPORTANT: Do NOT set temperature, topK, topP, frequencyPenalty, or presencePenalty
                // because gemini-3.5-flash-lite ignores sampling overrides and rejects penalties.
                GoogleGenAiChatOptions options = GoogleGenAiChatOptions.builder()
                        .model(this.modelName)
                        .build();

                GoogleGenAiChatModel chatModel = GoogleGenAiChatModel.builder()
                        .genAiClient(genAiClient)
                        .options(options)
                        .build();

                initialized = ChatClient.builder(chatModel)
                        .defaultSystem(PharmacyGuardrails.ASSISTANT_SYSTEM_PROMPT)
                        .defaultAdvisors(sessionMemoryAdvisor)
                        .defaultTools(pharmacyTools)
                        .build();

                isLive = true;
                log.info("Med-Care Pharmacy AI initialized in {} mode with model {}", MODE_LIVE, this.modelName);
            } catch (Exception ex) {
                log.warn("Could not initialize Google Gemini client; falling back to {}: {}", MODE_FALLBACK, ex.getMessage());
            }
        } else {
            log.info("GEMINI_API_KEY not configured; Med-Care Pharmacy AI running in {} mode", MODE_FALLBACK);
        }

        this.chatClient = initialized;
        this.configured = isLive;
    }

    public String getMode() {
        return configured ? MODE_LIVE : MODE_FALLBACK;
    }

    public Optional<ChatClient> getChatClient() {
        return Optional.ofNullable(chatClient);
    }
}
