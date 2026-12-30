# 여정 상세 설명 복구

FE #657 · BE #1061 · YRootLab/onmaru-ai-engine#210

추천 실행이 완료된 뒤 같은 탐색과 실행의 설명을 조회한다. 공개 경로는 기존 GET `/api/v1/explorations/{explorationId}/runs/{runId}/curation` 및 뒤에 `/stream`을 붙인 SSE다. 기존 세션과 탐색 소유자 확인을 유지한다. 설명 재조회에서는 새 턴 생성, 순위 변경, 추천 크레딧 차감을 호출하지 않는다.

## 부분 성공 예시

SSE는 overview, place, reviews를 내보낸 뒤 done으로 끝난다. place 도착 순서가 추천 순서와 다를 수 있어 placeId와 1부터 시작하는 rank를 대조한다.

```json
{"generated":true,"places":3,"expectedPlaces":5,"status":"PARTIAL","failedRanks":[1,4],"retryableRanks":[1,4]}
```

일반 JSON에서는 places가 기존처럼 배열이다. generated는 하나 이상 생성됐다는 뜻이다. COMPLETE만 완성본으로 저장한다. PARTIAL은 일부 누락, FAILED는 모든 장소의 설명 누락이다. 후기와 선택 항목의 유무는 성공 판정에서 제외한다. HTTP 200만으로 성공을 판단하지 않는다. 스트림 중단이나 구버전 응답으로 메타데이터가 없다면 완성본으로 캐시하지 않는다.

## 재조회

누락된 장소는 기본 추천 이유와 사진을 유지한다. retryableRanks에 있는 경우 5초 후 같은 경로로 다시 조회한다. 한 번의 재조회로 재시도 가능한 누락분을 모두 복구한다. 이미 받은 항목은 placeId로 병합한다. 재시도 불가 항목에는 버튼을 숨긴다.

AI는 같은 run과 동일한 순서의 장소 목록에 대해 성공분을 재생하고 누락분만 재처리한다. 최초 생성 이후 최대 두 차례 복구한다. 같은 프로세스의 동시 요청은 잠금으로 합친다. 메모리 캐시 500개 한도와 서버 재시작, 다른 인스턴스로의 전환 때문에 전역 중복 호출 방지는 보장하지 않는다. AI 엔진, Spring, FE 순으로 반영한다.
