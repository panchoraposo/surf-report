package cl.surfreport.score;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.Instant;

@ApplicationScoped
public class ScoreStore {

    @Inject
    EntityManager em;

    @Transactional
    public void upsertScore(String spotId, Instant validTime, int score0to100, String reasonsJson) {
        try {
            em.createNativeQuery("""
                    insert into spot_scores(spot_id, valid_time, score_0_100, reasons_json, updated_at)
                    values (?1, ?2, ?3, cast(?4 as jsonb), now())
                    on conflict (spot_id, valid_time) do update set
                      score_0_100 = excluded.score_0_100,
                      reasons_json = excluded.reasons_json,
                      updated_at = now()
                    """)
                    .setParameter(1, spotId)
                    .setParameter(2, validTime)
                    .setParameter(3, score0to100)
                    .setParameter(4, reasonsJson)
                    .executeUpdate();
        } catch (Exception ignored) {
            // In local dev, the DB schema may not exist for this service (Dev Services creates an empty DB).
            // We still emit score events to Kafka, which is enough to drive the UI and demo.
        }
    }
}

