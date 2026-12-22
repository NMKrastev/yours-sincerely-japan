package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.model.dto.ReportDTO;
import com.yourssincerelyjapan.model.enums.ReportedType;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.service.ReCaptchaService;
import com.yourssincerelyjapan.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Reporting a story, a comment or a dream, open to everyone. The form has its own page, so the story pages hold only a
 * link and still need no session for visitors.
 */
@Controller
@RequestMapping("/report/{type:story|comment|dream}/{id}")
public class ReportController {

    private final ReportService reportService;
    private final AttemptLimits attemptLimits;
    private final ReCaptchaService reCaptchaService;
    private final ReCaptchaConfig reCaptchaConfig;

    public ReportController(ReportService reportService, AttemptLimits attemptLimits,
                            ReCaptchaService reCaptchaService, ReCaptchaConfig reCaptchaConfig) {

        this.reportService = reportService;
        this.attemptLimits = attemptLimits;
        this.reCaptchaService = reCaptchaService;
        this.reCaptchaConfig = reCaptchaConfig;
    }

    @ModelAttribute("reCaptchaSiteKey")
    public String reCaptchaSiteKey() {
        return this.reCaptchaConfig.getSiteKey();
    }

    @GetMapping
    public ModelAndView form(@PathVariable("type") String type, @PathVariable("id") Long id) {

        return this.page(type, id).addObject("report", new ReportDTO());
    }

    @PostMapping
    public ModelAndView send(@PathVariable("type") String type,
                             @PathVariable("id") Long id,
                             @Valid @ModelAttribute("report") ReportDTO report,
                             BindingResult bindingResult,
                             @AuthenticationPrincipal UserDetails principal,
                             RedirectAttributes redirectAttributes,
                             @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse,
                             HttpServletRequest request) {

        final ModelAndView page = this.page(type, id);

        if (bindingResult.hasErrors()) {
            return page;
        }

        // Before the limit, so programs don't use up the reports of a real person at the same address.
        if (!this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.REPORT_ACTION)) {
            return page.addObject("notChecked", true);
        }

        if (!this.attemptLimits.tryReport(request.getRemoteAddr())) {
            page.addObject("tooMany", true);
            page.setStatus(HttpStatus.TOO_MANY_REQUESTS);
            return page;
        }

        final String reportedPage = this.reportService.findItem(ReportedType.of(type), id).link();
        this.reportService.report(ReportedType.of(type), id, report, principal);
        redirectAttributes.addFlashAttribute("reportSent", true);

        return new ModelAndView("redirect:" + reportedPage);
    }

    private ModelAndView page(String type, Long id) {

        return new ModelAndView("report", "item", this.reportService.findItem(ReportedType.of(type), id));
    }
}
