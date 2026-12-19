package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.model.dto.UserRegistrationDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.service.ReCaptchaService;
import com.yourssincerelyjapan.service.UserAccountConfirmationService;
import com.yourssincerelyjapan.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The sign-up form sent twice at the same moment: the database accepts only one of them. */
class DoubleSignUpTest {

    private final UserService userService = mock(UserService.class);
    private final ReCaptchaService reCaptcha = mock(ReCaptchaService.class);
    private final AttemptLimits limits = mock(AttemptLimits.class);
    private final UserRegistrationController controller = new UserRegistrationController(this.userService,
            mock(UserAccountConfirmationService.class), this.reCaptcha, mock(ReCaptchaConfig.class), this.limits);
    private final UserRegistrationDTO form = new UserRegistrationDTO();

    @BeforeEach
    void setUp() throws Exception {
        this.form.setEmail("yuki@test.bg");
        when(this.reCaptcha.isHuman(any(), any())).thenReturn(true);
        when(this.limits.trySignUp(any())).thenReturn(true);
        when(this.userService.registerUser(this.form)).thenThrow(new DataIntegrityViolationException("uk_users_email"));
    }

    private ModelAndView signUp() throws Exception {
        return this.controller.userRegistration(new ModelAndView(), this.form,
                new BeanPropertyBindingResult(this.form, "userRegistrationDTO"),
                new RedirectAttributesModelMap(), new MockHttpServletRequest(), "token");
    }

    @Test
    void theSecondOneGetsTheSameAnswerAsTheFirst() throws Exception {
        when(this.userService.findUserByEmail("yuki@test.bg")).thenReturn(Optional.of(new User()));

        assertThat(signUp().getViewName()).isEqualTo("redirect:/users/login?isRegistered=true");
    }

    @Test
    void anyOtherProblemIsNotHidden() {
        when(this.userService.findUserByEmail("yuki@test.bg")).thenReturn(Optional.empty());

        assertThatThrownBy(this::signUp).isInstanceOf(DataIntegrityViolationException.class);
    }
}
