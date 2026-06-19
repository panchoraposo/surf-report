package cl.surfreport.score;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class SurfScoreHeuristics {

    @Inject
    ObjectMapper mapper;

    public ScoreResult score(
            SpotPrefs prefs,
            double thgt,
            double tper,
            double tdir,
            Double whgt,
            Double windSpeed10m,
            Double windDirection10m,
            Double windGusts10m
    ) {
        double dirScore = directionScore(tdir, prefs.preferredSwellDirDegMin(), prefs.preferredSwellDirDegMax());
        double sizeScore = sizeScore(thgt, tper);
        double windSeaPenalty = (whgt == null) ? 0.0 : windSeaPenalty(whgt);
        double windFromPenalty = windFromPenalty(
                windSpeed10m,
                windDirection10m,
                windGusts10m,
                prefs.preferredWindFromDegMin(),
                prefs.preferredWindFromDegMax()
        );
        double windPenalty = clamp(windSeaPenalty + windFromPenalty, 0.0, 0.85);
        Double powerKwPerM = wavePowerKwPerM(thgt, tper);
        double powerPenalty = powerPenalty(powerKwPerM, prefs.goodMinPowerKwPerM());

        double raw = (0.55 * dirScore + 0.45 * sizeScore) * 100.0;
        raw = raw - windPenalty * 100.0;
        raw = raw - powerPenalty * 100.0;
        int score = (int) Math.round(clamp(raw, 0, 100));

        ObjectNode reasons = mapper.createObjectNode();
        reasons.put("dirScore", dirScore);
        reasons.put("sizeScore", sizeScore);
        reasons.put("windPenalty", windPenalty);
        reasons.put("windSeaPenalty", windSeaPenalty);
        reasons.put("windFromPenalty", windFromPenalty);
        if (powerKwPerM != null) reasons.put("powerKwPerM", powerKwPerM);
        reasons.put("powerPenalty", powerPenalty);
        reasons.put("tdir", tdir);
        reasons.put("thgt", thgt);
        reasons.put("tper", tper);
        if (windSpeed10m != null) reasons.put("windSpeed10m", windSpeed10m);
        if (windDirection10m != null) reasons.put("windDirection10m", windDirection10m);
        if (windGusts10m != null) reasons.put("windGusts10m", windGusts10m);
        if (prefs.preferredSwellDirDegMin() != null) reasons.put("preferredDirMin", prefs.preferredSwellDirDegMin());
        if (prefs.preferredSwellDirDegMax() != null) reasons.put("preferredDirMax", prefs.preferredSwellDirDegMax());
        if (prefs.preferredWindFromDegMin() != null) reasons.put("preferredWindFromMin", prefs.preferredWindFromDegMin());
        if (prefs.preferredWindFromDegMax() != null) reasons.put("preferredWindFromMax", prefs.preferredWindFromDegMax());
        if (prefs.goodMinPowerKwPerM() != null) reasons.put("goodMinPowerKwPerM", prefs.goodMinPowerKwPerM());
        if (prefs.epicMinPowerKwPerM() != null) reasons.put("epicMinPowerKwPerM", prefs.epicMinPowerKwPerM());

        List<String> idealFor = new ArrayList<>(3);
        if (isBeginnerWindow(score, thgt, tper, windPenalty)) idealFor.add("beginner");
        if (isIntermediateWindow(score, thgt, tper, windPenalty)) idealFor.add("intermediate");
        if (isAdvancedWindow(score, thgt, tper, windPenalty)) idealFor.add("advanced");
        reasons.putPOJO("idealFor", idealFor);

        return new ScoreResult(score, reasons.toString(), idealFor);
    }

    private static Double wavePowerKwPerM(double hsMeters, double periodSeconds) {
        if (!Double.isFinite(hsMeters) || !Double.isFinite(periodSeconds)) return null;
        if (hsMeters <= 0.0 || periodSeconds <= 0.0) return null;
        double rho = 1025.0;
        double g = 9.81;
        double k = (rho * g * g) / (64.0 * Math.PI);
        return (k * hsMeters * hsMeters * periodSeconds) / 1000.0;
    }

    private static double powerPenalty(Double powerKwPerM, Double goodMinPowerKwPerM) {
        if (powerKwPerM == null || goodMinPowerKwPerM == null) return 0.0;
        if (goodMinPowerKwPerM <= 0.0) return 0.0;
        double deficit = clamp((goodMinPowerKwPerM - powerKwPerM) / goodMinPowerKwPerM, 0.0, 1.0);
        return deficit * 0.15;
    }

    private static boolean isBeginnerWindow(int score, double thgt, double tper, double windPenalty) {
        return score >= 45 && thgt >= 0.6 && thgt <= 1.4 && tper >= 8.0 && tper <= 13.0 && windPenalty <= 0.20;
    }

    private static boolean isIntermediateWindow(int score, double thgt, double tper, double windPenalty) {
        return score >= 55 && thgt >= 1.0 && thgt <= 2.6 && tper >= 10.0 && tper <= 15.0 && windPenalty <= 0.25;
    }

    private static boolean isAdvancedWindow(int score, double thgt, double tper, double windPenalty) {
        return score >= 70 && thgt >= 1.6 && tper >= 12.0 && windPenalty <= 0.30;
    }

    private static double directionScore(double tdir, Integer min, Integer max) {
        if (min == null || max == null) return 0.6;
        double a = normalizeDeg(tdir);
        double in = inWindow(a, min, max) ? 1.0 : 0.0;
        if (in == 1.0) return 1.0;

        // score drops linearly with angular distance to nearest edge (0..60deg)
        double dist = angularDistanceToWindow(a, min, max);
        return clamp(1.0 - (dist / 60.0), 0.0, 1.0);
    }

    private static boolean inWindow(double angle, int min, int max) {
        double a = normalizeDeg(angle);
        int mn = ((min % 360) + 360) % 360;
        int mx = ((max % 360) + 360) % 360;
        if (mn <= mx) return a >= mn && a <= mx;
        return a >= mn || a <= mx;
    }

    private static double angularDistanceToWindow(double angle, int min, int max) {
        double a = normalizeDeg(angle);
        int mn = ((min % 360) + 360) % 360;
        int mx = ((max % 360) + 360) % 360;
        if (inWindow(a, mn, mx)) return 0.0;
        double dToMin = angularDistance(a, mn);
        double dToMax = angularDistance(a, mx);
        return Math.min(dToMin, dToMax);
    }

    private static double angularDistance(double a, double b) {
        double d = Math.abs(normalizeDeg(a) - normalizeDeg(b));
        return Math.min(d, 360.0 - d);
    }

    private static double sizeScore(double thgt, double tper) {
        // Heurística genérica para Chile: premia periodo 12–18s y altura ~1.5–3.5m (depende del spot, configurable más adelante)
        double h = clamp((thgt - 0.8) / (3.5 - 0.8), 0.0, 1.0);
        double p = clamp((tper - 9.0) / (17.0 - 9.0), 0.0, 1.0);
        return 0.6 * p + 0.4 * h;
    }

    private static double windSeaPenalty(double whgt) {
        // wind-sea alto suele ensuciar. 0 penalty <0.3m, full penalty >=1.2m
        return clamp((whgt - 0.3) / (1.2 - 0.3), 0.0, 1.0) * 0.5;
    }

    private static double windFromPenalty(
            Double windSpeed10m,
            Double windDirection10m,
            Double windGusts10m,
            Integer preferredMin,
            Integer preferredMax
    ) {
        if (windSpeed10m == null && windDirection10m == null && windGusts10m == null) return 0.0;

        double sp = windSpeed10m == null ? 0.0 : windSpeed10m;
        double intensity = clamp((sp - 4.0) / 18.0, 0.0, 1.0);

        double dirScore = (windDirection10m == null || preferredMin == null || preferredMax == null)
                ? 0.6
                : directionScore(windDirection10m, preferredMin, preferredMax);
        double dirPenalty = (1.0 - dirScore) * intensity;

        double speedPenalty = clamp((sp - 10.0) / 18.0, 0.0, 1.0) * 0.35;
        double gustBase = 0.0;
        if (windGusts10m != null) {
            gustBase = Math.max(0.0, windGusts10m - Math.max(sp, 0.0));
        }
        double gustPenalty = clamp((gustBase - 8.0) / 12.0, 0.0, 1.0) * 0.15;

        return clamp(dirPenalty * 0.6 + speedPenalty + gustPenalty, 0.0, 0.65);
    }

    private static double normalizeDeg(double d) {
        double x = d % 360.0;
        return x < 0 ? x + 360.0 : x;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}

