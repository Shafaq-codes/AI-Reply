import json
import re
import httpx

from app.config import settings
from app.models import (
    StyleProfileRequest,
    StyleProfileResponse,
    SuggestRequest,
    SuggestResponse,
)


def _build_suggest_prompt(req: SuggestRequest) -> str:
    examples_block = ""
    if req.examples:
        lines = [
            f"- {req.contact_alias}: \"{ex.incoming}\" -> User: \"{ex.reply}\""
            for ex in req.examples
        ]
        examples_block = "Past examples of how the user replies:\n" + "\n".join(lines) + "\n\n"

    style_block = (
        f"User texting style: {req.style_profile}\n\n"
        if req.style_profile.strip()
        else "User texting style: Casual, natural, concise.\n\n"
    )

    return (
        f"You are replying as the user in a live {req.app_name} chat.\n"
        "Match the user's exact tone, slang, language (including Hinglish if used), "
        "capitalization, punctuation, and emoji habits. Keep replies natural and short.\n\n"
        f"{style_block}"
        f"{examples_block}"
        f"New message from {req.contact_alias}: \"{req.incoming_message}\"\n\n"
        'Return ONLY valid JSON in this exact format: {"suggestions": ["reply1", "reply2", "reply3"]}'
    )


def _build_style_prompt(req: StyleProfileRequest) -> str:
    lines = [f"- Friend: \"{ex.incoming}\" -> User: \"{ex.reply}\"" for ex in req.examples[:50]]
    return (
        "Analyze these anonymized chat pairs and summarize the user's texting style in 2-3 concise sentences "
        "(cover tone, average length, language/slang, capitalization, punctuation, and emoji habits).\n\n"
        + "\n".join(lines)
    )


def _parse_suggestions_json(raw_text: str) -> list[str]:
    match = re.search(r"\{.*\}", raw_text, re.DOTALL)
    if match:
        try:
            data = json.loads(match.group(0))
            items = data.get("suggestions", [])
            cleaned = [str(s).strip() for s in items if str(s).strip()]
            if cleaned:
                return cleaned[:3]
        except json.JSONDecodeError:
            pass
    lines = [line.strip(" -•1234567890.\"'") for line in raw_text.splitlines() if line.strip()]
    return lines[:3] or ["sounds good", "wait a sec", "haha nice"]


async def _call_gemini(prompt: str) -> str:
    url = (
        f"https://generativelanguage.googleapis.com/v1beta/models/"
        f"{settings.gemini_model}:generateContent"
    )
    payload = {
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {"temperature": 0.7, "maxOutputTokens": 256},
    }
    async with httpx.AsyncClient(timeout=15.0) as client:
        resp = await client.post(
            url,
            params={"key": settings.gemini_api_key},
            json=payload,
        )
        resp.raise_for_status()
        data = resp.json()
        return data["candidates"][0]["content"]["parts"][0]["text"]


async def _call_openai_compatible(base_url: str, api_key: str, model: str, prompt: str) -> str:
    headers = {"Authorization": f"Bearer {api_key}"}
    payload = {
        "model": model,
        "messages": [{"role": "user", "content": prompt}],
        "temperature": 0.7,
        "max_tokens": 256,
    }
    async with httpx.AsyncClient(timeout=15.0) as client:
        resp = await client.post(f"{base_url}/chat/completions", headers=headers, json=payload)
        resp.raise_for_status()
        data = resp.json()
        return data["choices"][0]["message"]["content"]


async def _dispatch_llm(prompt: str) -> tuple[str | None, str]:
    provider = settings.ai_provider.lower().strip()
    if provider == "gemini" and settings.gemini_api_key:
        return await _call_gemini(prompt), "gemini"
    if provider == "groq" and settings.groq_api_key:
        text = await _call_openai_compatible(
            "https://api.groq.com/openai/v1",
            settings.groq_api_key,
            settings.groq_model,
            prompt,
        )
        return text, "groq"
    if provider == "openai" and settings.openai_api_key:
        text = await _call_openai_compatible(
            "https://api.openai.com/v1",
            settings.openai_api_key,
            settings.openai_model,
            prompt,
        )
        return text, "openai"
    return None, "demo-fallback"


async def generate_suggestions(req: SuggestRequest) -> SuggestResponse:
    prompt = _build_suggest_prompt(req)
    raw_text, provider = await _dispatch_llm(prompt)

    if raw_text is None:
        suggestions = [
            "haha yeah fr",
            "wait gimme 5 mins",
            "sounds good bro",
        ]
        return SuggestResponse(
            suggestions=suggestions,
            auto_reply=suggestions[0],
            provider=provider,
        )

    suggestions = _parse_suggestions_json(raw_text)
    while len(suggestions) < 3:
        suggestions.append(suggestions[0])
    return SuggestResponse(
        suggestions=suggestions[:3],
        auto_reply=suggestions[0],
        provider=provider,
    )


async def generate_style_profile(req: StyleProfileRequest) -> StyleProfileResponse:
    prompt = _build_style_prompt(req)
    raw_text, provider = await _dispatch_llm(prompt)

    if raw_text is None:
        return StyleProfileResponse(
            style_profile="Casual, short replies in lowercase with occasional emojis and friendly slang.",
            provider=provider,
        )

    return StyleProfileResponse(style_profile=raw_text.strip(), provider=provider)
