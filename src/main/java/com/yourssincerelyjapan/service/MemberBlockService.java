package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.enums.ReportReason;

/** Blocking a member who breaks the house rules, and undoing it. */
public interface MemberBlockService {

    /**
     * Signs the member out everywhere and keeps them out. Admins can't be blocked.
     *
     * @param hidePosts  show their stories and comments to admins only
     * @param tellMember email them the reason
     */
    void block(Long id, ReportReason reason, boolean hidePosts, boolean tellMember);

    /** Lets the member sign in again, shows their posts again, and tells them by email. */
    void unblock(Long id);
}
