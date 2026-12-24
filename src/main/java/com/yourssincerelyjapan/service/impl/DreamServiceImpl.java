package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.dto.DreamDTO;
import com.yourssincerelyjapan.model.dto.DreamFormDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.Dream;
import com.yourssincerelyjapan.model.entity.DreamMeToo;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.ArticleRepository.StoryTitle;
import com.yourssincerelyjapan.repository.DreamMeTooRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.ArticlePictureService;
import com.yourssincerelyjapan.service.DreamService;
import com.yourssincerelyjapan.service.NotificationService;
import com.yourssincerelyjapan.utils.SecurityUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.yourssincerelyjapan.constant.AppConstants.ARTICLE_WITH_ID_NOT_FOUND;
import static com.yourssincerelyjapan.constant.AppConstants.DREAM_CHANGE_NOT_ALLOWED;
import static com.yourssincerelyjapan.constant.AppConstants.DREAM_WITH_ID_NOT_FOUND;

@Service
public class DreamServiceImpl implements DreamService {

    private final DreamRepository dreamRepository;
    private final DreamMeTooRepository meTooRepository;
    private final UserRepository userRepository;
    private final ArticleRepository articleRepository;
    private final ArticlePictureService articlePictureService;
    private final NotificationService notificationService;
    private final TransactionTemplate transaction;

    public DreamServiceImpl(DreamRepository dreamRepository, DreamMeTooRepository meTooRepository,
                            UserRepository userRepository, ArticleRepository articleRepository,
                            ArticlePictureService articlePictureService, NotificationService notificationService,
                            TransactionTemplate transaction) {

        this.dreamRepository = dreamRepository;
        this.meTooRepository = meTooRepository;
        this.userRepository = userRepository;
        this.articleRepository = articleRepository;
        this.articlePictureService = articlePictureService;
        this.notificationService = notificationService;
        this.transaction = transaction;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DreamDTO> findDreams(Pageable pageable, UserDetails principal) {

        final Page<Dream> dreams = this.dreamRepository.findVisible(pageable);
        final Map<Long, List<DreamMeToo>> meToos = this.findMeToos(dreams.getContent());

        return dreams.map(dream -> toDto(dream, meToos.getOrDefault(dream.getId(), List.of()), principal));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DreamDTO> findNewestDreamsOf(Long memberId, UserDetails principal) {

        final List<Dream> dreams = this.dreamRepository.findTop6ByUser_IdOrderByCreatedOnDesc(memberId);
        final Map<Long, List<DreamMeToo>> meToos = this.findMeToos(dreams);

        return dreams.stream()
                .map(dream -> toDto(dream, meToos.getOrDefault(dream.getId(), List.of()), principal))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DreamDTO findDream(Long id, UserDetails principal) {

        // Admins also see dreams that are hidden from readers.
        final Dream dream = this.dreamRepository.findById(id)
                .filter(found -> !found.getUser().isPostsHidden() || SecurityUtils.isAdmin(principal))
                .orElseThrow(() -> notFound(id));

        return toDto(dream, this.meTooRepository.findVisible(List.of(id)), principal);
    }

    @Override
    public Long create(DreamFormDTO form, UserDetails principal) {

        final List<PreparedPicture> photo = form.getPhoto() == null ? List.of()
                : this.articlePictureService.prepare(List.of(form.getPhoto()));

        return this.transaction.execute(status -> this.create(form, photo, principal));
    }

    private Long create(DreamFormDTO form, List<PreparedPicture> prepared, UserDetails principal) {

        final List<ArticlePicture> photo = this.articlePictureService.saveArticlePictures(prepared);

        return this.dreamRepository.save(Dream.builder()
                .user(this.findUser(principal))
                .words(form.getWords())
                .picture(photo.isEmpty() ? null : photo.get(0))
                .createdOn(LocalDateTime.now())
                .build()).getId();
    }

    @Override
    @Transactional
    public void delete(Long id, UserDetails principal) {

        final Dream dream = this.dreamRepository.findById(id).orElseThrow(() -> notFound(id));

        if (!SecurityUtils.isOwnerOrAdmin(dream.getUser(), principal)) {
            throw new AccessDeniedException(DREAM_CHANGE_NOT_ALLOWED);
        }

        this.dreamRepository.delete(dream);
        if (dream.getPicture() != null) {
            this.articlePictureService.deletePictures(List.of(dream.getPicture()));
        }
    }

    @Override
    @Transactional
    public void meToo(Long id, boolean on, UserDetails principal) {

        final User user = this.findUser(principal);

        if (!on) {
            this.meTooRepository.deleteByDream_IdAndUser_Id(id, user.getId());
            this.dreamRepository.findById(id).ifPresent(dream -> this.notificationService.meToo(dream, user, false));
            return;
        }

        // What readers can't see, they can't share either.
        final Dream dream = this.dreamRepository.findById(id)
                .filter(found -> !found.getUser().isPostsHidden())
                .orElseThrow(() -> notFound(id));

        if (!isWriter(dream, principal) && !this.meTooRepository.existsByDream_IdAndUser_Id(id, user.getId())) {
            this.meTooRepository.save(DreamMeToo.builder()
                    .dream(dream)
                    .user(user)
                    .createdOn(LocalDateTime.now())
                    .build());
            this.notificationService.meToo(dream, user, true);
        }
    }

    @Override
    @Transactional
    public void cameTrue(Long id, boolean on, Long storyId, UserDetails principal) {

        final Dream dream = this.dreamRepository.findById(id).orElseThrow(() -> notFound(id));

        if (!isWriter(dream, principal)) {
            throw new AccessDeniedException(DREAM_CHANGE_NOT_ALLOWED);
        }

        if (!on) {
            dream.setCameTrueOn(null);
            dream.setStory(null);
            return;
        }

        final Article story = storyId == null ? null : this.articleRepository.findById(storyId)
                .filter(found -> found.getUser() != null && found.getUser().getId().equals(dream.getUser().getId()))
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, storyId)));

        if (dream.getCameTrueOn() == null) {
            dream.setCameTrueOn(LocalDateTime.now());
        }
        dream.setStory(story);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoryTitle> findOwnStories(UserDetails principal) {

        return this.articleRepository.findTitles(principal.getUsername());
    }

    private Map<Long, List<DreamMeToo>> findMeToos(List<Dream> dreams) {

        return dreams.isEmpty() ? Map.of()
                : this.meTooRepository.findVisible(dreams.stream().map(Dream::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(meToo -> meToo.getDream().getId()));
    }

    private User findUser(UserDetails principal) {

        return this.userRepository.findByEmail(principal.getUsername()).orElseThrow();
    }

    private static ResourceNotFoundException notFound(Long id) {

        return new ResourceNotFoundException(String.format(DREAM_WITH_ID_NOT_FOUND, id));
    }

    private static boolean isWriter(Dream dream, UserDetails principal) {

        return principal != null && dream.getUser().getEmail().equalsIgnoreCase(principal.getUsername());
    }

    private static DreamDTO toDto(Dream dream, List<DreamMeToo> meToos, UserDetails principal) {

        final User writer = dream.getUser();
        final Article story = dream.getStory();

        return new DreamDTO(dream.getId(), dream.getWords(),
                dream.getPicture() == null ? null : dream.getPicture().getId(),
                writer.getId(), writer.getFullName(),
                writer.getProfilePicture() == null ? null : writer.getProfilePicture().getId(),
                dream.getCreatedOn(), dream.getCameTrueOn(),
                story == null ? null : story.getId(),
                story == null ? null : story.getTitle(),
                meToos.stream().map(meToo -> new DreamDTO.Person(meToo.getUser().getId(), meToo.getUser().getFullName())).toList(),
                isWriter(dream, principal),
                principal != null && meToos.stream()
                        .anyMatch(meToo -> meToo.getUser().getEmail().equalsIgnoreCase(principal.getUsername())),
                writer.isPostsHidden());
    }
}
