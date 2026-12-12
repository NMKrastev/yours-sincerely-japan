package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.service.MemberBlockService;
import com.yourssincerelyjapan.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Blocking and unblocking a member. Only for admins (see /admin/** in the security rules). */
@Controller
@RequestMapping("/admin/users/{id}")
public class AdminBlockController {

    private final MemberBlockService memberBlockService;
    private final UserService userService;

    public AdminBlockController(MemberBlockService memberBlockService, UserService userService) {

        this.memberBlockService = memberBlockService;
        this.userService = userService;
    }

    @GetMapping("/block")
    public ModelAndView form(@PathVariable("id") Long id) {

        return new ModelAndView("block-member", "member", this.userService.findUser(id));
    }

    @PostMapping("/block")
    public ModelAndView block(@PathVariable("id") Long id,
                              @RequestParam("reason") ReportReason reason,
                              @RequestParam("hidePosts") boolean hidePosts,
                              @RequestParam(value = "tellMember", defaultValue = "false") boolean tellMember,
                              RedirectAttributes redirectAttributes) {

        this.memberBlockService.block(id, reason, hidePosts, tellMember);

        return this.backToMembers(id, "%s is blocked.", redirectAttributes);
    }

    @PostMapping("/unblock")
    public ModelAndView unblock(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {

        this.memberBlockService.unblock(id);

        return this.backToMembers(id, "%s can sign in again.", redirectAttributes);
    }

    private ModelAndView backToMembers(Long id, String message, RedirectAttributes redirectAttributes) {

        final UserDTO member = this.userService.findUser(id);
        redirectAttributes.addFlashAttribute("done", String.format(message, member.getFullName()));

        return new ModelAndView("redirect:/admin/users/all");
    }
}
