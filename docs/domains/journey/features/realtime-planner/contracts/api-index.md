# 여행 플래너 API · 0.9.2-draft

기본 경로는 /api/v1이다. 필수 항목은 *로 표시한다. 공통 세션과 본문 필드 제약은 [Swagger](swagger.html)에서 확인한다. WS는 연결 후 별도 메시지 계약을 따른다.

|작업|메서드와 경로|쿼리·헤더|본문|성공 상태와 응답 모델|
|---|---|---|---|---|
|createMapRoom|POST /map-rooms|X-CSRF-TOKEN*, X-Onmaru-Planner*|—|201 CreateMapRoomResponse|
|listMyMapRooms|GET /map-rooms/mine|X-Onmaru-Planner*|—|200 MyMapRoomsResponse|
|joinMapRoomByInvite|POST /map-rooms/joins|X-CSRF-TOKEN*, X-Onmaru-Planner*|JoinMapRoomRequest|200 JoinMapRoomResponse|
|getMapRoom|GET /map-rooms/{roomId}|X-Onmaru-Planner*|—|200 MapRoomDetailResponse|
|closePlannerRoom|DELETE /map-rooms/{roomId}|X-CSRF-TOKEN*, X-Onmaru-Planner*|—|204 —|
|getMapRoomSnapshot|GET /map-rooms/{roomId}/snapshot|X-Onmaru-Planner*|—|200 MapRoomSnapshotResponse|
|issueMapRoomInvite|POST /map-rooms/{roomId}/invites|X-CSRF-TOKEN*, X-Onmaru-Planner*|—|201 IssueMapRoomInviteResponse|
|revokeMapRoomInvite|DELETE /map-rooms/{roomId}/invites/{inviteId}|X-CSRF-TOKEN*, X-Onmaru-Planner*|—|204 —|
|addMapRoomPin|POST /map-rooms/{roomId}/pins|X-CSRF-TOKEN*, X-Onmaru-Planner*|AddMapRoomPinRequest|201 MapRoomPinCommandResponse, 200 MapRoomPinCommandResponse|
|removeMapRoomPin|DELETE /map-rooms/{roomId}/pins/{pinId}|opId*, X-CSRF-TOKEN*, X-Onmaru-Planner*|—|200 MapRoomPinRemoveResponse|
|connectMapRoomRealtime|GET /map-rooms/{roomId}/ws|lastSeq, planner*|—|101 —|
|createPlan|POST /map-rooms/{roomId}/trip-plans|X-CSRF-TOKEN*|Create|201 schemaVersion, data|
|findRoomPlan|GET /map-rooms/{roomId}/trip-plans||—|200 schemaVersion, data|
|readPlan|GET /trip-plans/{planId}|cursor, limit, anchorDayId|—|200 schemaVersion, data|
|editPlan|POST /trip-plans/{planId}/commands|X-CSRF-TOKEN*|Command|200 schemaVersion, data|
|listChanges|GET /trip-plans/{planId}/changes|after*, limit|—|200 schemaVersion, data|
|listLeases|GET /trip-plans/{planId}/leases||—|200 schemaVersion, data|
|acquireLease|POST /trip-plans/{planId}/stops/{stopId}/lease|X-CSRF-TOKEN*|Acquire|200 schemaVersion, data|
|renewLease|PUT /trip-plans/{planId}/stops/{stopId}/lease|X-CSRF-TOKEN*|Acquire|200 schemaVersion, data|
|releaseLease|DELETE /trip-plans/{planId}/stops/{stopId}/lease|X-CSRF-TOKEN*, X-Plan-Session*, X-Plan-Lease*|—|204 —|
|saveMemo|PUT /trip-plans/{planId}/stops/{stopId}/memo|X-CSRF-TOKEN*|MemoInput|200 schemaVersion, data|
|reviewPlan|GET /trip-plans/{planId}/review|revision*|—|200 schemaVersion, data|
|saveExport|POST /map-rooms/{roomId}/trip-plan-exports|X-CSRF-TOKEN*|ExportInput|200 schemaVersion, data|
|listExports|GET /me/trip-plan-exports|cursor, limit|—|200 schemaVersion, data|
|getExport|GET /me/trip-plan-exports/{exportId}|version|—|200 schemaVersion, data|
|requestDiary|POST /me/trip-plan-exports/{exportId}/diaries|X-CSRF-TOKEN*|DiaryInput|202 schemaVersion, data|
|getDiary|GET /me/diary-jobs/{jobId}||—|200 schemaVersion, data|
|previewPlan|POST /trip-plans/{planId}/preview|X-CSRF-TOKEN*|PreviewCommand|200 schemaVersion, data|
|listMyPlans|GET /me/trip-plans|cursor, limit|—|200 schemaVersion, data|
|leavePlannerRoom|DELETE /map-rooms/{roomId}/members/me|X-CSRF-TOKEN*, X-Onmaru-Planner*|—|204 —|
|removePlannerMember|DELETE /map-rooms/{roomId}/members/{memberId}|X-CSRF-TOKEN*, X-Onmaru-Planner*|—|204 —|
|transferPlannerOwner|PUT /map-rooms/{roomId}/owner|X-CSRF-TOKEN*, X-Onmaru-Planner*|memberId|204 —|
|searchLocalPlaces|POST /planner/places/kakao/search|X-CSRF-TOKEN*|LocalQuery|200 LocalPage|
|searchCatalogPlaces|POST /planner/places/catalog/search|X-CSRF-TOKEN*|CatalogQuery|200 CatalogPage|
|getPlannerRegionCoverage|GET /planner/places/coverage|regionCode*|—|200 RegionCoverage|
|askPlanner|POST /trip-plans/{planId}/conversations/{threadId}/messages|X-CSRF-TOKEN*|PlannerQuestion|200 schemaVersion, data|
|plannerHistory|GET /trip-plans/{planId}/conversations|threadId, before|—|200 schemaVersion, data|
|getDiaryArt|GET /me/diary-jobs/{jobId}/art/{page}||—|200 파일|
|getSharedIllustration|GET /planner/illustrations/v1/{theme}||—|200 파일, 304 —|
|getPlannerOverview|GET /planner/places/overview|level*, category|—|200 level, cells|
|suggestPlanPlaces|POST /trip-plans/{planId}/suggestions|X-CSRF-TOKEN*|dayId, search|200 schemaVersion, data|
