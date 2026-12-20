package com.yourssincerelyjapan.visits;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class RealReaderTest {

    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";

    private static MockHttpServletRequest request(String method, String browser) {
        final MockHttpServletRequest request = new MockHttpServletRequest(method, "/articles/single-article/1");
        request.addHeader("User-Agent", browser);
        request.addHeader("Accept-Language", "en-GB,en;q=0.9");
        request.addHeader("Sec-Fetch-Dest", "document");
        return request;
    }

    @ParameterizedTest
    @ValueSource(strings = {CHROME,
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.1 Mobile/15E148 Safari/604.1",
            "Mozilla/5.0 (X11; Linux x86_64; rv:145.0) Gecko/20100101 Firefox/145.0",
            "Mozilla/5.0 (Linux; Android 11; CUBOT X30) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36",
            // Links opened inside the Facebook and Instagram apps
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 [FBAN/FBIOS;FBAV/540.0.0.0;FBDV/iPhone17,2]",
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 Instagram 410.0.0.0 (iPhone17,2; iOS 18_7; en_GB)"})
    void peopleCount(String browser) {
        assertThat(RealReader.opens(request("GET", browser))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)",
            "Mozilla/5.0 (compatible; bingbot/2.0; +http://www.bing.com/bingbot.htm)",
            "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; GPTBot/1.2; +https://openai.com/gptbot)",
            "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)", "Twitterbot/1.0",
            "WhatsApp/2.23.20.0", "curl/8.7.1", "python-requests/2.32", "Java-http-client/21.0.5", ""})
    void programsDont(String program) {
        assertThat(RealReader.opens(request("GET", program))).isFalse();
    }

    @Test
    void aRequestWithoutLanguagesOrNameIsAProgram() {

        final MockHttpServletRequest noLanguage = request("GET", CHROME);
        noLanguage.removeHeader("Accept-Language");

        assertThat(RealReader.opens(noLanguage)).isFalse();
        assertThat(RealReader.opens(new MockHttpServletRequest("GET", "/"))).isFalse();
    }

    @Test
    void onlyOpeningThePageItselfCounts() {

        final MockHttpServletRequest saysNothing = request("GET", CHROME);
        saysNothing.removeHeader("Sec-Fetch-Dest");
        final MockHttpServletRequest inTheBackground = request("GET", CHROME);
        inTheBackground.removeHeader("Sec-Fetch-Dest");
        inTheBackground.addHeader("Sec-Fetch-Dest", "empty");
        final MockHttpServletRequest ahead = request("GET", CHROME);
        ahead.addHeader("Sec-Purpose", "prefetch;prerender");

        assertThat(RealReader.opens(request("GET", CHROME))).isTrue();
        assertThat(RealReader.opens(saysNothing)).isFalse();
        assertThat(RealReader.opens(inTheBackground)).isFalse();
        assertThat(RealReader.opens(ahead)).isFalse();
        assertThat(RealReader.opens(request("HEAD", CHROME))).isFalse();
    }
}
