package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.enums.Region;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/** The regions, their prefectures and the map of them, used from templates as {@code ${@places...}}. */
@Component("places")
public class Places {

    private final Map<Prefecture, String> outlines = new EnumMap<>(Prefecture.class);

    public Places() throws IOException {
        final Properties paths = PropertiesLoaderUtils.loadProperties(new ClassPathResource("map/prefectures.properties"));
        for (Prefecture prefecture : Prefecture.values()) {
            this.outlines.put(prefecture, Objects.requireNonNull(paths.getProperty(prefecture.name()), prefecture::name));
        }
    }

    /** The SVG path that draws each prefecture on the map. */
    public Map<Prefecture, String> outlines() {
        return Collections.unmodifiableMap(this.outlines);
    }

    public List<Region> regions() {
        return List.of(Region.values());
    }

    public List<Prefecture> in(Region region) {
        return Arrays.stream(Prefecture.values()).filter(prefecture -> prefecture.getRegion() == region).toList();
    }
}
