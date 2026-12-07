package com.yrootlab.onmaru.web.home;

import java.util.List;

record HomeCourseCategoriesResponse(String schemaVersion, List<Item> items) {

    record Item(String code, String label, boolean filterable) {
    }

    static HomeCourseCategoriesResponse of(String schemaVersion) {
        List<Item> items = java.util.Arrays.stream(HomeCourseCategory.values())
                .map(category -> new Item(category.name(), category.label(), category.filterable()))
                .toList();
        return new HomeCourseCategoriesResponse(schemaVersion, items);
    }
}
