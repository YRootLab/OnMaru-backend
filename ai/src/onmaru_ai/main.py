import os
from collections.abc import Mapping
from typing import Any

from fastapi import FastAPI

from onmaru_ai.config.secrets import (
    SecretProvider,
    SecretRedactor,
    install_logging_redaction,
    provider_from_environment,
    validate_required_secrets,
)
from onmaru_ai.corpus.index import (
    CorpusIndexService,
    DeterministicEmbeddingProvider,
    FixedWordChunker,
)
from onmaru_ai.corpus.rest import install_corpus_rest
from onmaru_ai.corpus.sync import InMemoryCorpusStore
from onmaru_ai.observability import TelemetrySink, create_telemetry_sink, install_observability
from onmaru_ai.planner import install_planner
from onmaru_ai.providers.gemini.adapter import GeminiAdapter
from onmaru_ai.providers.gemini.models import GeminiConfig, GeminiPricing
from onmaru_ai.providers.gemini.transport import HttpxGeminiTransport
from onmaru_ai.rag import InMemoryRagActivationLog
from onmaru_ai.screenhanok.routes import install_screen_hanok_research
from onmaru_ai.screenhanok.service import ScreenHanokResearchService
from onmaru_ai.security import install_internal_auth
from onmaru_ai.security.internal_auth import RagEvidenceRetriever


def _rag_feature_enabled(environ: Mapping[str, str] | None = None) -> bool:
    source = os.environ if environ is None else environ
    return source.get("ONMARU_RAG_ENABLED", "").strip().lower() == "true"


def _screen_hanok_research_enabled(environ: Mapping[str, str] | None = None) -> bool:
    # ADR-0010 approves fully automated, unreviewed publishing once this is on -- keep it off
    # until a real Gemini API key and cost budget are configured for this environment.
    source = os.environ if environ is None else environ
    return source.get("ONMARU_SCREEN_HANOK_RESEARCH_ENABLED", "").strip().lower() == "true"


def _journey_gemini_enabled(environ: Mapping[str, str] | None = None) -> bool:
    source = os.environ if environ is None else environ
    return source.get("ONMARU_JOURNEY_GEMINI_ENABLED", "").strip().lower() == "true"


def create_app(
    secret_provider: SecretProvider | None = None,
    telemetry_sink: TelemetrySink | None = None,
    rag_activation_log: InMemoryRagActivationLog | None = None,
    rag_retriever: RagEvidenceRetriever | None = None,
    corpus_store: InMemoryCorpusStore | None = None,
    corpus_index: CorpusIndexService | None = None,
    environ: Mapping[str, str] | None = None,
) -> FastAPI:
    provider = secret_provider or provider_from_environment()
    secrets = validate_required_secrets(provider)
    install_logging_redaction(SecretRedactor(secrets))

    app = FastAPI(title="OnMaru AI")
    install_observability(app, telemetry_sink or create_telemetry_sink())
    journey = _journey_llm(provider, environ)
    env = os.environ if environ is None else environ
    writer = None
    if journey is not None:
        writer = GeminiAdapter(
            GeminiConfig(
                model_alias="planner-diary",
                model_name=env.get("ONMARU_GEMINI_MODEL_NAME", "gemini-3.5-flash-lite"),
                max_output_tokens=8192,
                pricing=GeminiPricing(input_micros_per_million=0, output_micros_per_million=0),
            ),
            HttpxGeminiTransport(),
            api_key=provider.get("gemini.api-key").current,
            telemetry_sink=telemetry_sink or create_telemetry_sink(),
        )
    install_planner(app, provider, journey, writer, env)
    install_internal_auth(
        app,
        provider,
        rag_activation_log=rag_activation_log,
        rag_retriever=rag_retriever,
        rag_feature_enabled=_rag_feature_enabled(environ),
        journey_llm=journey,
    )
    install_corpus_rest(
        app,
        provider,
        corpus_store or InMemoryCorpusStore(),
        corpus_index
        or CorpusIndexService(
            FixedWordChunker(max_words=120),
            DeterministicEmbeddingProvider(),
        ),
    )

    if _screen_hanok_research_enabled(environ):
        gemini_secret = provider.get("gemini.api-key")
        gemini_config = GeminiConfig(
            model_alias="screen-hanok-research",
            model_name=(os.environ if environ is None else environ).get(
                "ONMARU_GEMINI_MODEL_NAME", "gemini-2.5-flash"
            ),
            max_output_tokens=4096,
            pricing=GeminiPricing(input_micros_per_million=0, output_micros_per_million=0),
        )
        gemini_adapter = GeminiAdapter(
            gemini_config,
            HttpxGeminiTransport(),
            api_key=gemini_secret.current,
            telemetry_sink=telemetry_sink or create_telemetry_sink(),
        )
        install_screen_hanok_research(app, provider, ScreenHanokResearchService(gemini_adapter))

    @app.get("/health")
    async def health() -> dict[str, str]:
        return {"status": "ok"}

    @app.get("/ready")
    async def readiness() -> dict[str, str]:
        return {"status": "ready"}

    return app


def _journey_llm(secret_provider: SecretProvider, environ: Mapping[str, str] | None) -> Any:
    if not _journey_gemini_enabled(environ):
        return None
    from onmaru_ai.journey_llm import JourneyLlmService

    gemini_secret = secret_provider.get("gemini.api-key")
    config = GeminiConfig(
        model_alias="journey-planner",
        model_name=(os.environ if environ is None else environ).get(
            "ONMARU_GEMINI_MODEL_NAME", "gemini-3.5-flash-lite"
        ),
        max_output_tokens=2048,
        pricing=GeminiPricing(input_micros_per_million=0, output_micros_per_million=0),
    )
    return JourneyLlmService(
        GeminiAdapter(
            config,
            HttpxGeminiTransport(),
            api_key=gemini_secret.current,
            telemetry_sink=create_telemetry_sink(),
        )
    )


app = create_app()
