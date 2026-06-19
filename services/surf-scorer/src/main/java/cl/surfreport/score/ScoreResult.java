package cl.surfreport.score;

import java.util.List;

public record ScoreResult(int score0to100, String reasonsJson, List<String> idealFor) {}

