package cl.surfreport.forecast.config;

import cl.surfreport.forecast.model.Spot;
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
        try {
            Path p = Path.of(spotsPath);
            if (Files.exists(p)) {
                try (InputStream in = Files.newInputStream(p)) {
                    return mapper.readValue(in, new TypeReference<>() {});
                }
            }
        } catch (Exception ignored) {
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

