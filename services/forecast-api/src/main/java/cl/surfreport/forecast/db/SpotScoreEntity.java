package cl.surfreport.forecast.db;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "spot_scores", uniqueConstraints = {
        @UniqueConstraint(name = "uk_spot_scores_spot_time", columnNames = {"spot_id", "valid_time"})
})
public class SpotScoreEntity extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "spot_id", nullable = false)
    public String spotId;

    @Column(name = "valid_time", nullable = false)
    public Instant validTime;

    @Column(name = "score_0_100", nullable = false)
    public int score;

    @Column(name = "reasons_json", nullable = false, columnDefinition = "jsonb")
    public String reasonsJson;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}

