package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.enums.AccountDeletionStatus;
import com.yourssincerelyjapan.service.AccountDeletionService;
import com.yourssincerelyjapan.service.AccountExportService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/** Your own data from My profile: download it, or delete the account. */
@Controller
@RequestMapping("/users/profile")
public class AccountController {

    private final AccountDeletionService accountDeletionService;
    private final AccountExportService accountExportService;

    public AccountController(AccountDeletionService accountDeletionService, AccountExportService accountExportService) {
        this.accountDeletionService = accountDeletionService;
        this.accountExportService = accountExportService;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal UserDetails principal) {

        final String fileName = "yours-sincerely-japan-my-data-" + LocalDate.now() + ".json";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(this.accountExportService.exportAsJson(principal));
    }

    @DeleteMapping("/account")
    public ModelAndView deleteAccount(ModelAndView modelAndView,
                                      @AuthenticationPrincipal UserDetails principal,
                                      @RequestParam(name = "currentPassword", required = false) String currentPassword,
                                      @RequestParam(name = "confirmDeletion", required = false) boolean confirmDeletion,
                                      HttpServletRequest request,
                                      RedirectAttributes redirectAttributes) throws ServletException {

        final AccountDeletionStatus status =
                this.accountDeletionService.deleteOwnAccount(principal, currentPassword, confirmDeletion);

        if (status == AccountDeletionStatus.DELETED) {
            request.logout();
            modelAndView.setViewName("redirect:/?accountDeleted=true");
            return modelAndView;
        }

        redirectAttributes.addFlashAttribute("accountDeletionStatus", status.name());
        modelAndView.setViewName("redirect:/users/profile");
        return modelAndView;
    }
}
