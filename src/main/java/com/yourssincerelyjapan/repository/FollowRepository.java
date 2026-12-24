package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Follow;
import com.yourssincerelyjapan.model.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface FollowRepository extends JpaRepository<Follow, Long> {

    List<Follow> findByFollower_IdOrderByCreatedOnDesc(Long followerId);

    boolean existsByFollower_IdAndMember_Id(Long followerId, Long memberId);

    boolean existsByFollower_EmailAndMember_Id(String followerEmail, Long memberId);

    // One DELETE: reading the row first and then deleting it fails when a second click has just deleted it.
    @Modifying
    @Query("delete from Follow f where f.follower.id = :followerId and f.member.id = :memberId")
    void deleteByFollower_IdAndMember_Id(@Param("followerId") Long followerId, @Param("memberId") Long memberId);

    long countByMember_Id(Long memberId);

    /** The same for many members in one query. Leaves out members nobody follows. */
    @Query("select f.member.id as memberId, count(f) as followers from Follow f where f.member.id in :memberIds "
            + "group by f.member.id")
    List<FollowerCount> countByMembers(@Param("memberIds") Collection<Long> memberIds);

    interface FollowerCount {

        Long getMemberId();

        long getFollowers();
    }

    // The lists leave out members whose posts are hidden (User.postsHidden).

    @Query("select m from Follow f join f.member m where f.follower.email = :email and m.postsHidden = false "
            + "order by lower(m.fullName), m.id")
    List<User> findFollowed(@Param("email") String email);

    @Query(value = "select a from Article a join a.user u where u.postsHidden = false "
            + "and exists (select f.id from Follow f where f.member = u and f.follower.email = :email) "
            + "order by a.createdOn desc, a.id desc",
            countQuery = "select count(a) from Article a join a.user u where u.postsHidden = false "
                    + "and exists (select f.id from Follow f where f.member = u and f.follower.email = :email)")
    Page<Article> findStories(@Param("email") String email, Pageable pageable);
}
