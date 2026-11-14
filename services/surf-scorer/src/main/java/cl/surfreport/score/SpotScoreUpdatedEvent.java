package cl.surfreport.score;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

public record SpotScoreUpdatedEvent(
        String spotId,
        String spotName,
        String validTime,
        int score,
        List<String> idealFor,
        JsonNode reasons
) {}

