from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app, get_prediction_service
from app.model_training import train_model
from app.prediction_service import PredictionService


@pytest.fixture(scope="session")
def trained_model_path(tmp_path_factory: pytest.TempPathFactory) -> Path:
    model_path = tmp_path_factory.mktemp("trained-model") / "adr_review_model.joblib"
    train_model(model_path=model_path)
    return model_path


@pytest.fixture
def client(trained_model_path: Path):
    service = PredictionService(model_path=trained_model_path)
    app.dependency_overrides[get_prediction_service] = lambda: service
    with TestClient(app) as test_client:
        yield test_client, service
    app.dependency_overrides.clear()


class RoutineModelStub:
    classes_ = ("REVIEW_REQUIRED", "ROUTINE_REVIEW")

    def predict(self, texts: list[str]) -> list[str]:
        return ["ROUTINE_REVIEW"]

    def predict_proba(self, texts: list[str]) -> list[list[float]]:
        return [[0.1, 0.9]]


class BrokenModelStub:
    def predict(self, texts: list[str]) -> list[str]:
        raise ValueError("Synthetic test-only prediction failure.")


def make_request(
    reported_symptoms: str = "Headache and nausea",
    medicine_name: str = "DemoMedicine",
) -> dict[str, str]:
    return {
        "medicine_name": medicine_name,
        "reported_symptoms": reported_symptoms,
        "description": "Synthetic demonstration report",
    }


def test_health_endpoint(client) -> None:
    test_client, _ = client
    response = test_client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"


def test_normal_symptom_input_returns_experimental_prediction(client) -> None:
    test_client, _ = client
    response = test_client.post("/predict", json=make_request())

    assert response.status_code == 200
    body = response.json()
    assert body["medicine_name"] == "DemoMedicine"
    assert body["reported_symptoms"] == "Headache and nausea"
    assert body["model_prediction"] in {"REVIEW_REQUIRED", "ROUTINE_REVIEW"}
    assert body["predicted_category"] in {"REVIEW_REQUIRED", "ROUTINE_REVIEW"}
    assert set(body["model_probabilities"]) == {"REVIEW_REQUIRED", "ROUTINE_REVIEW"}
    assert "synthetic" in body["probability_note"]
    assert "not a diagnosis" in body["disclaimer"].casefold()


def test_multiple_symptom_input_is_processed(client) -> None:
    test_client, _ = client
    response = test_client.post(
        "/predict",
        json=make_request("Headache, nausea, and vomiting"),
    )

    assert response.status_code == 200
    assert "headache nausea and vomiting" in response.json()["normalized_text"]


def test_empty_symptoms_are_rejected(client) -> None:
    test_client, _ = client
    response = test_client.post("/predict", json=make_request("   "))
    assert response.status_code == 422


def test_severe_warning_overrides_routine_model_output(client) -> None:
    test_client, service = client
    service._model = RoutineModelStub()

    response = test_client.post(
        "/predict",
        json=make_request("Difficulty breathing"),
    )

    assert response.status_code == 200
    body = response.json()
    assert body["model_prediction"] == "ROUTINE_REVIEW"
    assert body["predicted_category"] == "REVIEW_REQUIRED"
    assert body["rule_based_safety_flag"] == "SEVERE_WARNING_MATCHED"
    assert body["matched_severe_phrases"] == ["difficulty breathing"]
    assert body["requires_human_review"] is True
    assert "Prompt human assessment" in body["human_review_recommendation"]


def test_unknown_symptom_words_do_not_crash_prediction(client) -> None:
    test_client, _ = client
    response = test_client.post(
        "/predict",
        json=make_request("quartzblorpxyz"),
    )

    assert response.status_code == 200
    assert "No training vocabulary terms matched" in response.json()["explanation"]


def test_missing_model_file_returns_service_unavailable(client, tmp_path: Path) -> None:
    test_client, _ = client
    missing_service = PredictionService(tmp_path / "missing.joblib")
    app.dependency_overrides[get_prediction_service] = lambda: missing_service

    response = test_client.post("/predict", json=make_request())
    assert response.status_code == 503
    assert "Run `python train.py`" in response.json()["detail"]


def test_unreadable_model_file_returns_service_unavailable(client, tmp_path: Path) -> None:
    test_client, _ = client
    broken_model_path = tmp_path / "broken.joblib"
    broken_model_path.write_text("not a valid model artifact", encoding="utf-8")
    app.dependency_overrides[get_prediction_service] = lambda: PredictionService(broken_model_path)

    response = test_client.post("/predict", json=make_request())

    assert response.status_code == 503
    assert "could not be loaded" in response.json()["detail"]


def test_prediction_failure_returns_server_error(client) -> None:
    test_client, service = client
    service._model = BrokenModelStub()

    response = test_client.post("/predict", json=make_request())

    assert response.status_code == 500
    assert "could not complete this prediction" in response.json()["detail"]


def test_missing_fields_and_invalid_json_are_rejected(client) -> None:
    test_client, _ = client
    missing_field_response = test_client.post(
        "/predict",
        json={"reported_symptoms": "Headache"},
    )
    invalid_json_response = test_client.post(
        "/predict",
        content="{",
        headers={"Content-Type": "application/json"},
    )

    assert missing_field_response.status_code == 422
    assert invalid_json_response.status_code == 422
