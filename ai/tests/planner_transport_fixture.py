"""Loopback-only integration fixture. No provider calls or production credentials."""

import json
import os
from typing import Any
from unittest.mock import patch

import uvicorn

from onmaru_ai.providers.gemini.models import GeminiTransportResponse
from onmaru_ai.providers.gemini.transport import HttpxGeminiTransport


async def generate(self: HttpxGeminiTransport, request: Any) -> GeminiTransportResponse:
    if "imageConfig" in request.body["generationConfig"]:
        prompt = request.body["contents"][0]["parts"][0]["text"]
        if "장면 2" in prompt:
            return GeminiTransportResponse(429, {})
        image = (
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1"
            "HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        )
        return GeminiTransportResponse(
            200, {"candidates": [{"content": {"parts": [{"inlineData": {"data": image}}]}}]}
        )
    text = request.body["contents"][0]["parts"][1]["text"]
    data = json.loads(text.splitlines()[1])
    result: dict[str, Any]
    if "places" in data:
        assert len(data["places"]) == 1 and "점심" not in text
        result = {
            "chapters": [
                {
                    "title": str(i),
                    "scene": f"장면 {i}",
                    "paragraphs": ["여행 기록입니다. " * 19] * 3,
                }
                for i in range(4)
            ]
        }
    else:
        query = json.loads(data["query"])
        assert "점심" not in text
        if query["question"] == "이어서 추천":
            assert query["history"][0]["question"] == "추천해 줘"
        result = {
            "narration": "함께 걸어볼까요?",
            "orderedRefs": ["invented", "place:001", "place:001"],
            "title": "산책",
            "summary": "하루",
            "stops": [{"ref": []}],
        }
    return GeminiTransportResponse(
        200, {"candidates": [{"content": {"parts": [{"text": json.dumps(result)}]}}]}
    )


if __name__ == "__main__":
    os.environ.update(
        ONMARU_SECRETS_SOURCE="fake",
        ONMARU_JOURNEY_GEMINI_ENABLED="true",
        ONMARU_DIARY_IMAGE_MODEL="fixture-image",
    )
    with patch.object(HttpxGeminiTransport, "generate", generate):
        uvicorn.run("onmaru_ai.main:app", host="127.0.0.1", port=int(os.environ["AI_TEST_PORT"]))
