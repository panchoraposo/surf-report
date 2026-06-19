package cl.surfreport.ingest;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@ApplicationScoped
public class SpotCatalog {

    @ConfigProperty(name = "surfreport.spots.path")
    String spotsPath;

    @Inject
    ObjectMapper mapper;

    public List<Spot> loadSpots() {
        // Prefer mounted ConfigMap file, fallback to classpath.
        try {
            Path p = Path.of(spotsPath);
            if (Files.exists(p)) {
                try (InputStream in = Files.newInputStream(p)) {
                    return mapper.readValue(in, new TypeReference<>() {});
                }
            }
        } catch (Exception ignored) {
            // fallback below
        }

        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream("spots.json")) {
            if (in == null) {
                throw new IllegalStateException("spots.json not found (neither " + spotsPath + " nor classpath resource)");
            }
            return mapper.readValue(in, new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load spots catalog", e);
        }
    }
}

