package com.yrootlab.onmaru.persistence.journey.exploration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExplorationDisplayTitleTests {

    @Test
    void stripsRequestTailsSoTitlesReadAsTopics() {
        assertEquals("분위기 좋은 한옥 마을 서울쪽", JdbcExplorationStore.displayTitle(null, "분위기 좋은 한옥 마을 서울쪽 추천해줘"));
        assertEquals("서울에서 조용한 한옥", JdbcExplorationStore.displayTitle("서울에서 조용한 한옥 추천해줘", null));
        assertEquals("경주에서 조용한 고택", JdbcExplorationStore.displayTitle(null, "경주에서 조용한 고택 추천해 주세요"));
        assertEquals("비 오는 날 어울리는 고택 코스", JdbcExplorationStore.displayTitle(null, "비 오는 날 어울리는 고택 코스는?"));
        assertEquals("전주 한옥마을 맛집", JdbcExplorationStore.displayTitle(null, "전주 한옥마을 맛집 알려줘"));
        assertEquals("서울에서 분위기 따듯한 있는 한옥", JdbcExplorationStore.displayTitle(null, "서울에서 분위기 따듯한 있는 한옥 추천해주라"));
        assertEquals("분위기 있는 한옥 서울쪽", JdbcExplorationStore.displayTitle(null, "분위기 있는 한옥 추천해줘. 서울쪽"));
        assertEquals("서울 정겨운 시장이랑 한옥 분위기좋은 곳으로", JdbcExplorationStore.displayTitle(null, "서울 정겨운 시장이랑 한옥 추천해줘 분위기좋은 곳으로"));
        assertEquals("숲과 정원이 어우러져 고즈넉하게 머물기 좋은 한옥 스테이…", JdbcExplorationStore.displayTitle(null, "숲과 정원이 어우러져 고즈넉하게 머물기 좋은 한옥 스테이 경상도 쪽으로 찾아줘"));
        assertEquals("서울 정겨운 시장이랑 한옥 분위기좋은 곳으로", JdbcExplorationStore.displayTitle("서울 정겨운 시장이랑 한옥 추천해줘 분위기좋…", "서울 정겨운 시장이랑 한옥 추천해줘 분위기좋은 곳으로"));
        assertEquals("부산 근처 한옥 카페", JdbcExplorationStore.displayTitle(null, "부산 근처 한옥 카페 어디가 좋아?"));
    }

    @Test
    void keepsShortOrGenericFallbacks() {
        assertEquals("여정 탐색", JdbcExplorationStore.displayTitle(null, null));
        assertEquals("추천해줘", JdbcExplorationStore.displayTitle(null, "추천해줘"));
        assertEquals("북촌 산책", JdbcExplorationStore.displayTitle("kr-11 여행", "북촌 산책"));
    }
}
