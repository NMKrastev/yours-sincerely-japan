package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.StampDTO;
import com.yourssincerelyjapan.model.enums.Prefecture;

import java.util.Map;

/**
 * A member's stamp book: one stamp for each prefecture they have written about. It is read from their stories, so a
 * stamp goes away when its last story does.
 */
public interface StampBookService {

    /** The stamps by place, each from the member's first story there. */
    Map<Prefecture, StampDTO> findStamps(Long memberId);
}
