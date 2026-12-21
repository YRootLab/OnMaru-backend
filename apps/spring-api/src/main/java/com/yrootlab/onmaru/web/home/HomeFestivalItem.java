package com.yrootlab.onmaru.web.home;

record HomeFestivalItem(
        String id,
        String name,
        String category,
        Double lat,
        Double lng,
        String addr,
        String thumbnailUrl,
        String eventStartDate,
        String eventEndDate) {
}
