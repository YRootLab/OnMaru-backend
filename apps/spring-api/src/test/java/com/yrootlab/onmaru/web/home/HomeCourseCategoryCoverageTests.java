package com.yrootlab.onmaru.web.home;

import com.yrootlab.onmaru.catalog.application.query.hanok.HanokListCategory;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class HomeCourseCategoryCoverageTests {

    @Test
    void everyFilterableCategoryIsAcceptedByCuratedCourseFilter() {
        // filterable=true 카테고리는 /curated-courses?category= 필터에서 거부되면 안 된다(LEISURE_ACTIVITY는 거부됨).
        Set<HanokListCategory> rejectedAsFilter = EnumSet.of(HanokListCategory.LEISURE_ACTIVITY);
        Arrays.stream(HomeCourseCategory.values())
                .filter(HomeCourseCategory::filterable)
                .forEach(category ->
                        assertThat(rejectedAsFilter).doesNotContain(HanokListCategory.valueOf(category.name())));
    }

    @Test
    void catalogCoversEveryHanokListCategoryWithANonBlankLabel() {
        Set<String> cataloged = Arrays.stream(HomeCourseCategory.values())
                .map(Enum::name)
                .collect(Collectors.toSet());
        for (HanokListCategory category : HanokListCategory.values()) {
            assertThat(cataloged)
                    .as("HomeCourseCategory must label %s", category.name())
                    .contains(category.name());
        }
        Arrays.stream(HomeCourseCategory.values())
                .forEach(category -> assertThat(category.label()).isNotBlank());
    }
}
