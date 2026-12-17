package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.StoryVisits;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface StoryVisitsRepository extends JpaRepository<StoryVisits, Long> {

    /** How many rows changed: 0 when the story has none for that day yet. */
    @Modifying
    @Query("update StoryVisits v set v.opened = v.opened + :opened, v.visitors = v.visitors + :visitors "
            + "where v.article.id = :storyId and v.date = :date")
    int add(@Param("storyId") Long storyId, @Param("date") LocalDate date,
            @Param("opened") int opened, @Param("visitors") int visitors);

    /** The stories opened since that day, the most visitors first. */
    @Query("select a.id as id, a.title as title, sum(v.opened) as opened, sum(v.visitors) as visitors "
            + "from StoryVisits v join v.article a where v.date >= :from group by a.id, a.title "
            + "order by sum(v.visitors) desc, sum(v.opened) desc, a.id desc")
    List<StoryTotal> findStoriesSince(@Param("from") LocalDate from);

    List<StoryVisits> findByArticle_IdAndDateGreaterThanEqual(Long storyId, LocalDate from);

    interface StoryTotal {

        Long getId();

        String getTitle();

        long getOpened();

        long getVisitors();
    }
}
