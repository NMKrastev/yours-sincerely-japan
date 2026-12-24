package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.utils.AfterCommit;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.security.UserSignOut;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.MemberBlockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static com.yourssincerelyjapan.constant.AppConstants.ADMIN_CANNOT_BE_BLOCKED;
import static com.yourssincerelyjapan.constant.AppConstants.USER_WITH_ID_NOT_FOUND;

@Service
public class MemberBlockServiceImpl implements MemberBlockService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MemberBlockServiceImpl.class);

    private final UserRepository userRepository;
    private final UserSignOut userSignOut;
    private final EmailService emailService;

    public MemberBlockServiceImpl(UserRepository userRepository, UserSignOut userSignOut, EmailService emailService) {

        this.userRepository = userRepository;
        this.userSignOut = userSignOut;
        this.emailService = emailService;
    }

    @Override
    @Transactional
    public void block(Long id, ReportReason reason, boolean hidePosts, boolean tellMember) {

        final User user = this.findUser(id);

        // The site must always keep its admins: take the role away first.
        if (user.getRoles().stream().anyMatch(role -> role.getName() == UserRoleEnum.ADMIN)) {
            throw new AccessDeniedException(ADMIN_CANNOT_BE_BLOCKED);
        }

        user.setBlockedOn(LocalDateTime.now());
        user.setBlockedReason(reason);
        user.setPostsHidden(hidePosts);
        user.cancelPendingEmailChange();
        user.cancelPasswordReset();
        this.userRepository.saveAndFlush(user);

        this.userSignOut.everywhere(user.getEmail());
        LOGGER.info("Member {} was blocked: {}", id, reason);

        if (tellMember) {
            AfterCommit.send(() -> this.emailService.sendBlockedNotice(
                    user.getFullName(), user.getEmail(), reason.getLabel(), hidePosts));
        }
    }

    @Override
    @Transactional
    public void unblock(Long id) {

        final User user = this.findUser(id);
        if (!user.isBlocked()) {
            return;
        }

        user.setBlockedOn(null);
        user.setBlockedReason(null);
        user.setPostsHidden(false);
        this.userRepository.save(user);
        LOGGER.info("Member {} was unblocked", id);

        AfterCommit.send(() -> this.emailService.sendUnblockedNotice(user.getFullName(), user.getEmail()));
    }

    private User findUser(Long id) {

        return this.userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(USER_WITH_ID_NOT_FOUND, id)));
    }
}
