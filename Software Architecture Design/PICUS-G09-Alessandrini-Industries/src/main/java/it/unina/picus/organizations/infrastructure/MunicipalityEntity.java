package it.unina.picus.organizations.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "municipalities")
public class MunicipalityEntity {

    @Id
    @Column(name = "istat_code", length = 10, nullable = false)
    private String istatCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    protected MunicipalityEntity() {}

    public MunicipalityEntity(String istatCode, String name, double latitude, double longitude) {
        this.istatCode = istatCode;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getIstatCode() { return istatCode; }
    public String getName() { return name; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
}
