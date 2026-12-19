package com.yourssincerelyjapan.constant;

public enum NewsDataConstant {

    ;

    public static final String API_KEY = "?apikey={apikey}";
    //Only news with one of these words in the title. "country" would mean where the news site is, not what it writes about.
    public static final String WORDS_IN_TITLE_PARAM = "&qInTitle={words}";
    //At most 5.
    public static final String EXCLUDE_CATEGORY_PARAM = "&excludecategory={excludeCategories}";
    public static final String LANGUAGE_PARAM = "&language={language}";
}
