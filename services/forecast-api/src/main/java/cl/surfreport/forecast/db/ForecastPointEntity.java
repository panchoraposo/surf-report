package cl.surfreport.forecast.db;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "forecast_points", uniqueConstraints = {
        @UniqueConstraint(name = "uk_forecast_points_spot_run_time", columnNames = {"spot_id", "model_run_id", "valid_time"})
})
public class ForecastPointEntity extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "spot_id", nullable = false)
    public String spotId;

    @Column(name = "model_run_id", nullable = false)
    public Long modelRunId;

    @Column(name = "valid_time", nullable = false)
    public Instant validTime;

    @Column(name = "thgt")
    public Double thgt;

    @Column(name = "tper")
    public Double tper;

    @Column(name = "tdir")
    public Double tdir;

    @Column(name = "shgt")
    public Double shgt;

    @Column(name = "sper")
    public Double sper;

    @Column(name = "sdir")
    public Double sdir;

    @Column(name = "whgt")
    public Double whgt;

    @Column(name = "wper")
    public Double wper;

    @Column(name = "wdir")
    public Double wdir;
}

