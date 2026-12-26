package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.MemberDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.Follow;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.mapper.ArticleMapper;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.FollowRepository;
import com.yourssincerelyjapan.repository.FollowRepository.FollowerCount;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.MemberService;
import com.yourssincerelyjapan.service.NotificationService;
import com.yourssincerelyjapan.utils.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.yourssincerelyjapan.constant.AppConstants.MEMBER_WITH_ID_NOT_FOUND;

@Service
public class MemberServiceImpl implements MemberService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MemberServiceImpl.class);

    private final UserRepository userRepository;
    private final ArticleRepository articleRepository;
    private final FollowRepository followRepository;
    private final ArticleMapper articleMapper;
    private final NotificationService notificationService;

    public MemberServiceImpl(UserRepository userRepository, ArticleRepository articleRepository,
                             FollowRepository followRepository, ArticleMapper articleMapper,
                             NotificationService notificationService) {

        this.userRepository = userRepository;
        this.articleRepository = articleRepository;
        this.followRepository = followRepository;
        this.articleMapper = articleMapper;
        this.notificationService = notificationService;
    }

    @Override
    @Transactional(readOnly = true)
    public MemberDTO findMember(Long id, UserDetails principal) {

        // Admins see every page, and members always see their own.
        final User member = this.userRepository.findById(id)
                .filter(found -> SecurityUtils.isOwnerOrAdmin(found, principal) || this.isPublic(found))
                .orElseThrow(() -> notFound(id));

        return this.toDto(member, principal);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<GetArticleDTO> findStories(Long memberId, Pageable pageable) {

        return this.articleRepository.findByUser_IdOrderByCreatedOnDesc(memberId, pageable)
                .map(this.articleMapper::articleToGetArticleDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Long findOwnId(UserDetails principal) {

        return this.findUser(principal).getId();
    }

    @Override
    @Transactional
    public void follow(Long id, boolean on, UserDetails principal) {

        final User follower = this.findUser(principal);

        if (!on) {
            this.followRepository.deleteByFollower_IdAndMember_Id(follower.getId(), id);
            this.userRepository.findById(id).ifPresent(member -> this.notificationService.followed(member, follower, false));
            return;
        }

        final User member = this.userRepository.findById(id).filter(this::isPublic).orElseThrow(() -> notFound(id));

        if (!member.getId().equals(follower.getId())
                && !this.followRepository.existsByFollower_IdAndMember_Id(follower.getId(), id)) {
            this.followRepository.save(Follow.builder()
                    .follower(follower)
                    .member(member)
                    .createdOn(LocalDateTime.now())
                    .build());
            this.notificationService.followed(member, follower, true);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberDTO> findFollowed(UserDetails principal) {

        final List<User> members = this.followRepository.findFollowed(principal.getUsername());

        if (members.isEmpty()) {
            return List.of();
        }

        final Map<Long, Long> followers = this.followRepository.countByMembers(members.stream().map(User::getId).toList())
                .stream()
                .collect(Collectors.toMap(FollowerCount::getMemberId, FollowerCount::getFollowers));

        // Nobody can follow themselves, so none of these is the reader.
        return members
                .stream()
                .map(member -> toDto(member, followers.getOrDefault(member.getId(), 0L), false, true))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<GetArticleDTO> findFollowedStories(Pageable pageable, UserDetails principal) {

        return this.followRepository.findStories(principal.getUsername(), pageable)
                .map(this.articleMapper::articleToGetArticleDto);
    }

    @Override
    @Transactional
    public boolean updateAbout(String about, UserDetails principal) {

        // Browsers send a line break as two characters but count it as one, so the limit would be off.
        final String text = about.replace("\r\n", "\n").trim();

        if (text.length() > User.MAX_ABOUT_LENGTH) {
            return false;
        }

        this.findUser(principal).setAbout(text.isEmpty() ? null : text);
        return true;
    }

    @Override
    @Transactional
    public void updateCommentEmails(boolean on, UserDetails principal) {

        this.findUser(principal).setCommentEmails(on);
    }

    @Override
    @Transactional
    public void clearAbout(Long id) {

        this.userRepository.findById(id).orElseThrow(() -> notFound(id)).setAbout(null);
        LOGGER.info("An admin removed the \"About me\" text of member {}", id);
    }

    private boolean isPublic(User member) {

        return !member.isPostsHidden() && this.userRepository.hasPosted(member.getId());
    }

    private User findUser(UserDetails principal) {

        return this.userRepository.findByEmail(principal.getUsername()).orElseThrow();
    }

    private static ResourceNotFoundException notFound(Long id) {

        return new ResourceNotFoundException(String.format(MEMBER_WITH_ID_NOT_FOUND, id));
    }

    private MemberDTO toDto(User member, UserDetails principal) {

        return toDto(member, this.followRepository.countByMember_Id(member.getId()),
                principal != null && member.getEmail().equalsIgnoreCase(principal.getUsername()),
                principal != null && this.followRepository.existsByFollower_EmailAndMember_Id(principal.getUsername(), member.getId()));
    }

    private static MemberDTO toDto(User member, long followers, boolean own, boolean followed) {

        return new MemberDTO(member.getId(), member.getFullName(),
                member.getProfilePicture() == null ? null : member.getProfilePicture().getId(),
                member.getCreatedOn(), member.getAbout(),
                followers, own, followed, member.isPostsHidden());
    }
}
