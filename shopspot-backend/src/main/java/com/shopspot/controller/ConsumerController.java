package com.shopspot.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.shopspot.dto.NearbyProductResult;
import com.shopspot.model.Product;
import com.shopspot.repository.ProductRepository;
import com.shopspot.service.GroqService;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/consumer")
public class ConsumerController {

    private final ProductRepository productRepository;
    private final GroqService groqService;

    private static final String SMART_SEARCH_SYSTEM_PROMPT =
        "You are a search query parser for a local grocery/shop discovery app. " +
        "Given the user's query, output ONLY valid JSON with this exact shape, no other text, no markdown: " +
        "{\"keywords\": [\"...\"]} " +
        "The keywords should be 1-3 concrete, searchable product name fragments that best capture what the " +
        "person is looking for, expanding vague or indirect phrasing into likely product names. " +
        "For example \"something for cooking\" -> {\"keywords\": [\"oil\", \"rice\", \"dal\"]}, " +
        "\"cold medicine\" -> {\"keywords\": [\"paracetamol\", \"cough syrup\"]}, " +
        "\"milk\" -> {\"keywords\": [\"milk\"]}.";

    public ConsumerController(ProductRepository productRepository, GroqService groqService) {
        this.productRepository = productRepository;
        this.groqService = groqService;
    }

    /**
     * Search for a product by name, restricted to shops within radiusKm of
     * the consumer's current location. Results are sorted nearest-first and
     * each includes a ready-to-use Google Maps directions link.
     *
     * Example: /api/consumer/search?product=milk&lat=12.97&lng=80.22&radiusKm=0.5
     */
    @GetMapping("/search")
    public List<NearbyProductResult> search(@RequestParam String product,
                                             @RequestParam double lat,
                                             @RequestParam double lng,
                                             @RequestParam(defaultValue = "0.5") double radiusKm) {
        List<Product> matches = productRepository.findNearbyInStock(product, lat, lng, radiusKm);
        return matches.stream()
                .map(p -> new NearbyProductResult(p, lat, lng))
                .sorted(Comparator.comparingDouble(NearbyProductResult::getDistanceKm))
                .collect(Collectors.toList());
    }

    /**
     * Same as /search, but accepts free-form natural language (e.g. "something
     * for a headache" or "stuff for breakfast") and uses Groq to expand it
     * into concrete product keywords before searching. Falls back to treating
     * the raw query as a single keyword if Groq isn't configured or fails,
     * so this endpoint always returns *something* rather than erroring out.
     */
    @GetMapping("/smart-search")
    public Map<String, Object> smartSearch(@RequestParam String query,
                                            @RequestParam double lat,
                                            @RequestParam double lng,
                                            @RequestParam(defaultValue = "300") double radiusKm) {
        List<String> keywords = new ArrayList<>();
        boolean usedAi = false;

        if (groqService.isConfigured()) {
            try {
                JsonNode json = groqService.completeAsJson(SMART_SEARCH_SYSTEM_PROMPT, query);
                json.path("keywords").forEach(node -> keywords.add(node.asText()));
                usedAi = !keywords.isEmpty();
            } catch (Exception e) {
                // Fall through to the plain-text fallback below
            }
        }

        if (keywords.isEmpty()) {
            keywords.add(query);
        }

        // Search each keyword and merge results, deduping by product id,
        // keeping nearest-first order across all keyword matches.
        Map<Long, NearbyProductResult> merged = new LinkedHashMap<>();
        for (String keyword : keywords) {
            List<Product> matches = productRepository.findNearbyInStock(keyword, lat, lng, radiusKm);
            for (Product p : matches) {
                merged.putIfAbsent(p.getId(), new NearbyProductResult(p, lat, lng));
            }
        }

        List<NearbyProductResult> results = new ArrayList<>(merged.values());
        results.sort(Comparator.comparingDouble(NearbyProductResult::getDistanceKm));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("results", results);
        response.put("interpretedKeywords", keywords);
        response.put("usedAi", usedAi);
        return response;
    }
}
