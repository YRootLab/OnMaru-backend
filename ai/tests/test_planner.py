from fastapi.testclient import TestClient

from onmaru_ai.main import app


def test_planner_rejects_unsigned_calls_before_body_decode() -> None:
    with TestClient(app) as client:
        for endpoint in ("chat", "diary"):
            result = client.post(f"/internal/planner/{endpoint}", content=b"{")
            assert result.status_code == 401


def test_shared_art_is_deterministic_and_contains_no_private_input() -> None:
    from onmaru_ai.planner import shared_art

    scenes = ["개인 이름과 국밥 시장", "기와지붕", "대나무", "밤 성벽"]
    assert shared_art(scenes) == [
        "/api/v1/planner/illustrations/v1/" + name for name in ["market", "hanok", "garden", "gate"]
    ]
    assert len(set(shared_art(["시장"] * 4))) == 4
