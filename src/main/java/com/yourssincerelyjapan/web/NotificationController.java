package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.NotificationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class NotificationController {

    private static final int NOTIFICATIONS_PER_PAGE = 20;

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {

        this.notificationService = notificationService;
    }

    @GetMapping("/users/notifications")
    public ModelAndView notifications(@RequestParam(value = "page", defaultValue = "0") int page,
                                      @AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView("notifications", "notifications", this.notificationService.readNotifications(
                PageRequest.of(Math.max(page, 0), NOTIFICATIONS_PER_PAGE), principal));
    }
}
