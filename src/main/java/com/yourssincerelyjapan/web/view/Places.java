package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.enums.Region;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/** The regions and their prefectures, used from templates as {@code ${@places...}}. */
@Component("places")
public class Places {

    public List<Region> regions() {
        return List.of(Region.values());
    }

    public List<Prefecture> in(Region region) {
        return Arrays.stream(Prefecture.values()).filter(prefecture -> prefecture.getRegion() == region).toList();
    }
}
