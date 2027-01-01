package com.yrootlab.onmaru.web.locale;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

/** Exact catalog identities and original titles. Never apply display aliases to arbitrary text. */
final class CatalogWorkTitles {
    private record Title(String original, String en, String ja, String zh) {}

    private static final Map<String, Title> TITLES = Map.of(
            "a48fcfc4-4383-ff7e-4325-d688698e2d0e",
            new Title("신데렐라와 네 명의 기사", "Cinderella and Four Knights", "シンデレラと4人の騎士", "灰姑娘与四骑士"),
            "84717a37-e85d-dade-3287-84e0fad2aec7",
            new Title("달의 연인 - 보보경심 려", "Moon Lovers: Scarlet Heart Ryeo",
                    "麗〈レイ〉〜花萌ゆる8人の皇子たち〜", "月之恋人：步步惊心·丽"),
            "7490c317-717a-cfae-792f-9a60312ed45c",
            new Title("1박2일 시즌4", "2 Days & 1 Night Season 4", "1泊2日 シーズン4", "两天一夜 第四季"));

    private CatalogWorkTitles() {}

    static String lookup(JsonNode parent, String field, String text, String locale) {
        if (!"workTitle".equals(field) && !"canonicalTitle".equals(field)
                && !"displayTitle".equals(field) && !"title".equals(field)) return null;
        Title title = TITLES.get(parent.path("workId").asText(""));
        if (title == null || !title.original().equals(text)) return null;
        return switch (locale) {
            case "en" -> title.en();
            case "ja" -> title.ja();
            case "zh" -> title.zh();
            default -> null;
        };
    }
}
