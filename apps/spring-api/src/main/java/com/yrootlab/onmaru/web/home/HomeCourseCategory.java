package com.yrootlab.onmaru.web.home;

/**
 * 홈 큐레이션 코스의 카테고리 카탈로그. 프런트엔드가 필터 칩과 카드 라벨을 하드코딩하지 않고
 * API로 받아 쓰도록 코드·한글 라벨·필터 노출 여부를 백엔드가 단일 출처로 제공한다.
 *
 * <p>선언 순서가 곧 응답 순서이며, {@code filterable == true}인 항목이 선언 순서대로 필터 칩이 된다.
 * 코드 값은 HanokListCategory와 일치해야 하며, HomeCourseCategoryCoverageTests가 이를 강제한다.
 */
enum HomeCourseCategory {
    HANOK_STAY("한옥 숙박", true),
    CULTURE_ART("문화 예술", true),
    TRADITIONAL_FOOD("전통 음식", true),
    HANOK_EXPERIENCE("한옥 체험", true),
    LOCAL_SCENE("지역 생활", true),
    HANOK("한옥", false),
    HANOK_CAFE("한옥 카페", false),
    TRADITIONAL_MARKET("전통 시장", false),
    HISTORIC_SITE("역사 유적", false),
    NATURE_SITE("자연 명소", false),
    GARDEN_ECOLOGY("정원 생태", false),
    LEISURE_ACTIVITY("레저 활동", false);

    private final String label;
    private final boolean filterable;

    HomeCourseCategory(String label, boolean filterable) {
        this.label = label;
        this.filterable = filterable;
    }

    String label() {
        return label;
    }

    boolean filterable() {
        return filterable;
    }
}
