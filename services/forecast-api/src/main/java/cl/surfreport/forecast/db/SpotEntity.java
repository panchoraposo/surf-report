package cl.surfreport.forecast.db;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "spots")
public class SpotEntity extends PanacheEntityBase {

    @Id
    @Column(name = "id", nullable = false)
    public String id;

    @Column(name = "name", nullable = false)
    public String name;

    @Column(name = "lat", nullable = false)
    public double lat;

    @Column(name = "lon", nullable = false)
    public double lon;

    @Column(name = "preferred_swell_dir_deg_min")
    public Integer preferredSwellDirDegMin;

    @Column(name = "preferred_swell_dir_deg_max")
    public Integer preferredSwellDirDegMax;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}

