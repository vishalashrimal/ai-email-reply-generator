package com.email.email_writer_sb.Service;


import com.email.email_writer_sb.model.EmailRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

@Service
public class EmailGeneratorService {

    private final WebClient webClient;
    private final String apiKey;

    public EmailGeneratorService(
            WebClient.Builder webClientBuilder,
            @Value("${gemini.api.url}") String baseUrl,
            @Value("${gemini.api.key}") String geminiApiKey
    ) {
        this.apiKey = geminiApiKey;
        this.webClient = webClientBuilder
                .baseUrl(baseUrl)
                .build();
    }

    public String generateEmailReply(EmailRequest emailRequest) throws JsonProcessingException {

        // Build prompt
        String prompt = buildPrompt(emailRequest);

        // Prepare raw JSON body
        ObjectMapper mapper = new ObjectMapper();

        ObjectNode root = mapper.createObjectNode();
        ArrayNode contents = root.putArray("contents");
        ObjectNode content = contents.addObject();
        ArrayNode parts = content.putArray("parts");

        ObjectNode textNode = parts.addObject();
        textNode.put("text", prompt);

        String requestBody = mapper.writeValueAsString(root);


        // Send request
        String response = webClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1beta/models/gemini-2.5-flash:generateContent")
                        .build())
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        // Extract response
        return extractResponseContent(response);
    }

    private String extractResponseContent(String response) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response);

            return root.path("candidates")
                    .path(0)
                    .path("content")   // ✅ correct
                    .path("parts")
                    .path(0)
                    .path("text")
                    .asText();

        } catch (JsonProcessingException e) {
            throw new RuntimeException("Invalid JSON response", e);
        }
    }


    private String buildPrompt(EmailRequest emailRequest) {
        String tone = emailRequest.getTone() != null ? emailRequest.getTone() : "professional";

        return """
    You are writing a natural, human-sounding email reply.

    Context:
    - This is a reply to a real networking email.
    - The reply should sound friendly, confident, and genuine — not automated.
    - Avoid generic phrases like "Thank you for your email" or "I have received your message".
    - Do NOT mention being an AI.
    - Do NOT include a subject line and regards or greeting should be mandatory.
    - Keep it concise (3–6 sentences).
    - Use a %s tone.

    Original email:
    ---
    %s
    ---

    Write only the email body.
    """.formatted(tone, emailRequest.getEmailContent());
    }
}

