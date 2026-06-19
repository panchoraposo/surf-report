package cl.surfreport.forecast.db;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "model_runs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_model_runs_source_generated", columnNames = {"source", "generated_at"})
})
public class ModelRunEntity extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "source", nullable = false)
    public String source;

    @Column(name = "generated_at", nullable = false)
    public Instant generatedAt;

    @Column(name = "start_time", nullable = false)
    public Instant startTime;

    @Column(name = "end_time", nullable = false)
    public Instant endTime;
}

