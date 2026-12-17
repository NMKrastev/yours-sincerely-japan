package com.yourssincerelyjapan.model.entity;

import com.yourssincerelyjapan.model.enums.VisitedPart;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;

/** How often pages in a part of the site were opened on one day, and by how many different visitors. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "site_visits", uniqueConstraints =
        @UniqueConstraint(name = "uk_site_visits", columnNames = {"part", "visit_date"}))
public class SiteVisits extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private VisitedPart part;

    @Column(name = "visit_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private int opened;

    @Column(nullable = false)
    private int visitors;
}
