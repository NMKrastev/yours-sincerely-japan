package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.enums.ReportedType;
import com.yourssincerelyjapan.service.ReportService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Where admins deal with reports: keep what was reported, or remove it. Only for admins (see /admin/** in the security rules). */
@Controller
@RequestMapping("/admin/reports")
public class AdminReportController {

    private final ReportService reportService;

    public AdminReportController(ReportService reportService) {

        this.reportService = reportService;
    }

    @GetMapping
    public ModelAndView reports() {

        return new ModelAndView("admin-reports", "items", this.reportService.findReportedItems());
    }

    @PostMapping("/{type:story|comment|dream}/{id}/keep")
    public ModelAndView keep(@PathVariable("type") String type, @PathVariable("id") Long id,
                             RedirectAttributes redirectAttributes) {

        this.reportService.keep(ReportedType.of(type), id);
        redirectAttributes.addFlashAttribute("done", String.format("The %s stays, and its reports are closed.", type));

        return new ModelAndView("redirect:/admin/reports");
    }

    @PostMapping("/{type:story|comment|dream}/{id}/remove")
    public ModelAndView remove(@PathVariable("type") String type, @PathVariable("id") Long id,
                               @RequestParam("reason") ReportReason reason,
                               @RequestParam(value = "tellWriter", defaultValue = "false") boolean tellWriter,
                               @AuthenticationPrincipal UserDetails admin,
                               RedirectAttributes redirectAttributes) {

        final Long writerId = this.reportService.remove(ReportedType.of(type), id, reason, tellWriter, admin);
        redirectAttributes.addFlashAttribute("writerId", writerId);
        redirectAttributes.addFlashAttribute("done", String.format("The %s was removed%s.", type,
                tellWriter ? ", and its writer gets an email" : ""));

        return new ModelAndView("redirect:/admin/reports");
    }
}
