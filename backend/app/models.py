from pydantic import BaseModel, Field


class ChatExample(BaseModel):
    """A single scrubbed (incoming, user_reply) pair from the user's device."""

    incoming: str = Field(..., min_length=1, max_length=1000)
    reply: str = Field(..., min_length=1, max_length=1000)


class SuggestRequest(BaseModel):
    """Stateless request for reply suggestions."""

    incoming_message: str = Field(..., min_length=1, max_length=1500)
    contact_alias: str = Field(default="Friend", max_length=64)
    style_profile: str = Field(default="", max_length=1500)
    examples: list[ChatExample] = Field(default_factory=list, max_length=10)
    app_name: str = Field(default="Instagram", max_length=64)


class SuggestResponse(BaseModel):
    """Three reply suggestions plus the top auto-reply pick."""

    suggestions: list[str]
    auto_reply: str
    provider: str


class StyleProfileRequest(BaseModel):
    """Batch of scrubbed examples sent after the 3-day learning phase."""

    examples: list[ChatExample] = Field(..., min_length=3, max_length=100)


class StyleProfileResponse(BaseModel):
    """Concise summary of how the user texts."""

    style_profile: str
    provider: str
