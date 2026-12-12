from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware

from app.llm import generate_style_profile, generate_suggestions
from app.models import (
    StyleProfileRequest,
    StyleProfileResponse,
    SuggestRequest,
    SuggestResponse,
)

app = FastAPI(
    title="AI Reply Stateless API",
    description="Zero-knowledge, stateless reply suggestion and style profiling service.",
    version="0.1.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["GET", "POST"],
    allow_headers=["*"],
)


@app.get("/health")
async def health() -> dict[str, str]:
    """Simple health check endpoint."""
    return {"status": "ok", "storage": "stateless-zero-logs"}


@app.post("/api/v1/suggest", response_model=SuggestResponse)
async def suggest_replies(req: SuggestRequest) -> SuggestResponse:
    """Generate 3 human-like reply suggestions without storing chat content."""
    try:
        return await generate_suggestions(req)
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"LLM provider error: {exc}") from exc


@app.post("/api/v1/style-profile", response_model=StyleProfileResponse)
async def build_style_profile(req: StyleProfileRequest) -> StyleProfileResponse:
    """Summarize the user's texting style from scrubbed device examples."""
    try:
        return await generate_style_profile(req)
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"LLM provider error: {exc}") from exc
