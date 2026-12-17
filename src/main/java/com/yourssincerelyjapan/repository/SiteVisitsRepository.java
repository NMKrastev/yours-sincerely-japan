package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.SiteVisits;
import com.yourssincerelyjapan.model.enums.VisitedPart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface SiteVisitsRepository extends JpaRepository<SiteVisits, Long> {

    /** How many rows changed: 0 when there is none for that day yet. */
    @Modifying
    @Query("update SiteVisits v set v.opened = v.opened + :opened, v.visitors = v.visitors + :visitors "
            + "where v.part = :part and v.date = :date")
    int add(@Param("part") VisitedPart part, @Param("date") LocalDate date,
            @Param("opened") int opened, @Param("visitors") int visitors);

    List<SiteVisits> findByDateGreaterThanEqual(LocalDate from);

    /** The day counting began. */
    @Query("select min(v.date) from SiteVisits v")
    Optional<LocalDate> findFirstDate();
}
