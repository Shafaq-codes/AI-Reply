from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health() -> None:
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json()["status"] == "ok"


def test_suggest_fallback_without_api_key() -> None:
    payload = {
        "incoming_message": "bro where are u?",
        "contact_alias": "Friend",
        "style_profile": "short casual lowercase",
        "examples": [
            {"incoming": "coming?", "reply": "omw 5 min"}
        ],
    }
    resp = client.post("/api/v1/suggest", json=payload)
    assert resp.status_code == 200
    data = resp.json()
    assert len(data["suggestions"]) == 3
    assert data["auto_reply"] == data["suggestions"][0]


def test_style_profile_fallback_without_api_key() -> None:
    payload = {
        "examples": [
            {"incoming": "hey", "reply": "yo"},
            {"incoming": "free today?", "reply": "nah busy rn"},
            {"incoming": "ok", "reply": "cool"},
        ]
    }
    resp = client.post("/api/v1/style-profile", json=payload)
    assert resp.status_code == 200
    assert len(resp.json()["style_profile"]) > 0
