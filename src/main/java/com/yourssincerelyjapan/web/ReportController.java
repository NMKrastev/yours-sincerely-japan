package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.ReportDTO;
import com.yourssincerelyjapan.security.AttemptLimits;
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
 * Reporting a story or a comment, open to everyone. The form has its own page, so the story pages hold only a
 * link and still need no session for visitors.
 */
@Controller
@RequestMapping("/report/{type:story|comment}/{id}")
public class ReportController {

    private final ReportService reportService;
    private final AttemptLimits attemptLimits;

    public ReportController(ReportService reportService, AttemptLimits attemptLimits) {

        this.reportService = reportService;
        this.attemptLimits = attemptLimits;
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
                             HttpServletRequest request) {

        final ModelAndView page = this.page(type, id);

        if (bindingResult.hasErrors()) {
            return page;
        }

        if (!this.attemptLimits.tryReport(request.getRemoteAddr())) {
            page.addObject("tooMany", true);
            page.setStatus(HttpStatus.TOO_MANY_REQUESTS);
            return page;
        }

        final Long storyId = this.reportService.findItem("story".equals(type), id).storyId();
        this.reportService.report("story".equals(type), id, report, principal);
        redirectAttributes.addFlashAttribute("reportSent", true);

        return new ModelAndView(String.format("redirect:/articles/single-article/%d", storyId));
    }

    private ModelAndView page(String type, Long id) {

        return new ModelAndView("report", "item", this.reportService.findItem("story".equals(type), id));
    }
}
