package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.ReportDTO;
import com.yourssincerelyjapan.model.dto.ReportedItemDTO;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.enums.ReportedType;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

/** Reports about stories, comments and dreams. Everywhere, type says which of them the id belongs to. */
public interface ReportService {

    /** What is about to be reported, to show it on the form. */
    ReportedItemDTO findItem(ReportedType type, Long id);

    /** Saves a report (a person's second one about the same thing is ignored) and emails the site about the first. */
    void report(ReportedType type, Long id, ReportDTO report, UserDetails principal);

    /** Everything reported and not dealt with yet, the longest waiting first. */
    List<ReportedItemDTO> findReportedItems();

    long countReportedItems();

    /** The admin decided it may stay: its reports are deleted. */
    void keep(ReportedType type, Long id);

    /**
     * Deletes the story, comment or dream with its reports and, if asked to, tells its writer why.
     *
     * @return the writer's id if they could be blocked next, otherwise null
     */
    Long remove(ReportedType type, Long id, ReportReason reason, boolean tellWriter, UserDetails admin);
}
