package com.yourssincerelyjapan.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

/** How often stories were opened on one day, and by how many different visitors, for all stories together. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "daily_visits", uniqueConstraints =
        @UniqueConstraint(name = "uk_daily_visits", columnNames = "visit_date"))
public class DailyVisits extends BaseEntity {

    @Column(name = "visit_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private int opened;

    @Column(nullable = false)
    private int visitors;
}
