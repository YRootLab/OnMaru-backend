# Azimutt exported images

이 디렉터리는 Azimutt에서 사람이 보기 좋게 배치한 뒤 export한 PNG/SVG 이미지를 둔다.

권장 파일명은 다음과 같다.

```text
onmaru-erd-system-overview.png
onmaru-erd-identity-auth.png
onmaru-erd-catalog-kto.png
onmaru-erd-discovery-journey.png
onmaru-erd-map-community.png
onmaru-erd-operations-sync.png
onmaru-erd-ai-rag.png
```

Azimutt project를 수정하거나 DBML schema를 바꾼 뒤에는 `docs/database/azimutt/onmaru-schema.azimutt-strict.sql`을 다시 import하고, 위 PNG들을 다시 export한다.

## #1003 온마루 플래너 v0.7

[검색과 일정 저장 ERD · 30개 테이블과 외래 키 52개](onmaru-planner-v07.pdf) · [현재 SQL](../onmaru-planner.azimutt-strict.sql)

연녹색은 trip_stops에 저장하는 카탈로그 값이다. 화살표는 참조하는 테이블에서 참조 대상으로 향한다. 전체 DBML 변경 후 저장소 루트에서 node scripts/azimutt-export.mjs 및 python3 docs/planning/map-collab/planner-draft/draw_catalog.py를 차례로 실행한다. Graphviz가 필요하다.

## 이전 Azimutt 화면 · 발행 정보 4개 열 추가 전

- [전체 131개 테이블](onmaru-erd-full.pdf) · [원본 입력](../onmaru-schema.azimutt-strict.sql)
- [플래너와 카탈로그 30개 테이블](onmaru-erd-planner.pdf) · [해당 범위 입력](../onmaru-planner.azimutt-strict.sql)

DBML을 strict SQL로 변환한 뒤 Azimutt에서 전체 테이블을 표시하고 캔버스를 한 페이지 PDF로 인쇄했다. 표 이름을 검색하거나 확대해 읽는다. 플래너 범위는 map_room, trip_, diary_, planner_ 테이블과 회원·지역·버전·장소 관계를 포함한다. 양 끝이 범위 안에 있는 외래 키만 표시했다. strict SQL은 표시용 타입을 쓴다. 실제 제약은 V058과 검토용 model.sql, place_search.sql을 확인한다. 이 뷰는 운영 DB 실측이 아니다.
