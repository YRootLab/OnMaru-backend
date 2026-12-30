package com.yrootlab.onmaru.web.saved;

import com.yrootlab.onmaru.catalog.application.query.detail.PlaceDetailStore;

/** 저장과 목록, 타임라인은 같은 공개 스냅샷을 사용하며 외부 상세 보강을 호출하지 않는다. */
public record SavedCatalog(PlaceDetailStore store) {}
