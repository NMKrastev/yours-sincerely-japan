package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.utils.AfterCommit;
import com.yourssincerelyjapan.security.OwnPasswordCheck;
import java.util.List;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.AccountDeletionStatus;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.repository.ConfirmationRepository;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.AccountDeletionService;
import com.yourssincerelyjapan.security.UserSignOut;
import com.yourssincerelyjapan.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountDeletionServiceImpl implements AccountDeletionService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AccountDeletionServiceImpl.class);

    private final UserRepository userRepository;
    private final ArticleRepository articleRepository;
    private final ArticlePictureRepository articlePictureRepository;
    private final CommentRepository commentRepository;
    private final DreamRepository dreamRepository;
    private final ProfilePictureRepository profilePictureRepository;
    private final ConfirmationRepository confirmationRepository;
    private final EmailRepository emailRepository;
    private final UserSignOut userSignOut;
    private final OwnPasswordCheck ownPasswordCheck;
    private final EmailService emailService;

    public AccountDeletionServiceImpl(UserRepository userRepository, ArticleRepository articleRepository,
                                      ArticlePictureRepository articlePictureRepository,
                                      CommentRepository commentRepository, DreamRepository dreamRepository,
                                      ProfilePictureRepository profilePictureRepository,
                                      ConfirmationRepository confirmationRepository,
                                      EmailRepository emailRepository, UserSignOut userSignOut,
                                      OwnPasswordCheck ownPasswordCheck, EmailService emailService) {

        this.userRepository = userRepository;
        this.articleRepository = articleRepository;
        this.articlePictureRepository = articlePictureRepository;
        this.commentRepository = commentRepository;
        this.dreamRepository = dreamRepository;
        this.profilePictureRepository = profilePictureRepository;
        this.confirmationRepository = confirmationRepository;
        this.emailRepository = emailRepository;
        this.userSignOut = userSignOut;
        this.ownPasswordCheck = ownPasswordCheck;
        this.emailService = emailService;
    }

    @Override
    @Transactional
    public void deleteAccount(Long userId) {

        final User user = this.userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User with id " + userId + " not found"));

        this.confirmationRepository.findByUser(user).ifPresent(this.confirmationRepository::delete);

        // Dreams first: one may point to a story. The "Me too"s on and by this member go with the rows (V14__dreams.sql).
        this.dreamRepository.findByUser_IdOrderByCreatedOnDesc(userId).forEach(dream -> {
            this.dreamRepository.delete(dream);
            if (dream.getPicture() != null) {
                this.articlePictureRepository.delete(dream.getPicture());
            }
        });

        // Articles go with their comments (also other people's) and photos.
        user.getArticles().forEach(article -> {
            this.commentRepository.deleteAll(repliesFirst(article.getComments()));
            this.articleRepository.delete(article);
            if (article.getPictures() != null) {
                this.articlePictureRepository.deleteAll(article.getPictures());
            }
        });

        // The replies of others to these comments go with the rows (V16__replies_and_notifications.sql).
        this.commentRepository.deleteAll(repliesFirst(user.getComments()));

        if (user.getProfilePicture() != null) {
            final var picture = user.getProfilePicture();
            user.setProfilePicture(null);
            this.profilePictureRepository.delete(picture);
        }

        this.emailRepository.deleteAllFor(user.getEmail());
        // Also the email to the new address of a change still waiting. That address isn't confirmed as theirs, so
        // messages received from it stay. If it belongs to another member, the copies are that member's.
        if (user.getPendingEmail() != null
                && this.userRepository.findByEmailIgnoreCase(user.getPendingEmail()).isEmpty()) {
            this.emailRepository.deleteSentTo(user.getPendingEmail());
        }

        // Ends their sessions and removes their "Keep me signed in" tokens.
        this.userSignOut.everywhere(user.getEmail());

        this.userRepository.delete(user);
        LOGGER.info("Deleted account {}", user.getId());
    }

    private static List<Comment> repliesFirst(List<Comment> comments) {

        return comments == null ? List.of() : comments.stream().sorted(Comment.REPLIES_FIRST).toList();
    }

    @Override
    @Transactional
    public AccountDeletionStatus deleteOwnAccount(UserDetails principal, String currentPassword, boolean confirmed) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();

        switch (this.ownPasswordCheck.check(user, currentPassword)) {
            case WRONG -> { return AccountDeletionStatus.WRONG_PASSWORD; }
            case TOO_MANY -> { return AccountDeletionStatus.TOO_MANY_PASSWORDS; }
            case RIGHT -> { }
        }

        if (!confirmed) {
            return AccountDeletionStatus.NOT_CONFIRMED;
        }

        // The site must always keep an admin: admins are removed by another admin.
        if (user.getRoles().stream().anyMatch(role -> role.getName() == UserRoleEnum.ADMIN)) {
            return AccountDeletionStatus.ADMIN_CANNOT_DELETE_SELF;
        }

        final String name = user.getFullName();
        final String email = user.getEmail();

        this.deleteAccount(user.getId());
        AfterCommit.send(() -> this.emailService.sendAccountDeletedNotice(name, email));

        return AccountDeletionStatus.DELETED;
    }
}
