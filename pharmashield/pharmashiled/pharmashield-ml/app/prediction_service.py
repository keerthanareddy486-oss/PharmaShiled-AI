import os
import pickle
import threading
from pathlib import Path
from typing import Any

import joblib
import numpy as np

from app.preprocessing import combine_report_text, preprocess_text
from app.schemas import PredictionRequest, PredictionResponse, ReviewCategory


PROJECT_ROOT = Path(__file__).resolve().parents[1]
DEFAULT_MODEL_PATH = PROJECT_ROOT / "models" / "adr_review_model.joblib"
ALLOWED_LABELS = {"REVIEW_REQUIRED", "ROUTINE_REVIEW"}
SEVERE_WARNING_PHRASES = (
    "anaphylaxis",
    "difficulty breathing",
    "difficulty in breathing",
    "breathing difficulty",
    "shortness of breath",
    "trouble breathing",
    "unable to breathe",
    "cannot breathe",
    "hospitalization",
    "hospitalized",
)
DISCLAIMER = (
    "Experimental output from a small synthetic dataset. Not a diagnosis, "
    "treatment recommendation, clinical risk score, or evidence that a medicine caused a symptom."
)
PROBABILITY_NOTE = (
    "Probabilities describe this experimental model's output on synthetic training data; "
    "they are not real-world clinical confidence."
)


class ModelFileMissingError(Exception):
    """Raised when the trained model file does not exist."""


class ModelLoadingError(Exception):
    """Raised when the saved model cannot be loaded or is not a classifier pipeline."""


class PredictionError(Exception):
    """Raised when model prediction cannot be completed."""


class InvalidPredictionInputError(Exception):
    """Raised when supplied text becomes empty after preprocessing."""


class PredictionService:
    def __init__(self, model_path: Path | None = None) -> None:
        configured_path = os.getenv("ADR_MODEL_PATH")
        if model_path is not None:
            self.model_path = model_path
        elif configured_path:
            self.model_path = Path(configured_path)
        else:
            self.model_path = DEFAULT_MODEL_PATH
        self._model: Any | None = None
        self._load_lock = threading.Lock()

    def predict(self, request: PredictionRequest) -> PredictionResponse:
        normalized_text = combine_report_text(
            request.medicine_name,
            request.reported_symptoms,
            request.description,
        )
        if not preprocess_text(request.reported_symptoms):
            raise InvalidPredictionInputError(
                "Reported symptoms must contain words after text normalization."
            )

        model = self._load_model()
        try:
            model_prediction = str(model.predict([normalized_text])[0])
            if model_prediction not in ALLOWED_LABELS:
                raise PredictionError("The saved model returned an unsupported category.")

            class_probabilities: dict[str, float] | None = None
            if hasattr(model, "predict_proba") and hasattr(model, "classes_"):
                raw_probabilities = np.asarray(
                    model.predict_proba([normalized_text])[0],
                    dtype=float,
                )
                if not np.isfinite(raw_probabilities).all():
                    raise PredictionError("The model returned invalid probability values.")
                class_probabilities = {
                    str(label): float(probability)
                    for label, probability in zip(model.classes_, raw_probabilities, strict=True)
                }
        except PredictionError:
            raise
        except (ValueError, TypeError, AttributeError, IndexError, KeyError) as exc:
            raise PredictionError("The experimental model could not complete this prediction.") from exc

        symptom_text = preprocess_text(
            f"{request.reported_symptoms} {request.description or ''}"
        )
        matched_severe_phrases = self._find_severe_phrases(symptom_text)
        severe_warning_matched = bool(matched_severe_phrases)
        predicted_category: ReviewCategory = (
            "REVIEW_REQUIRED" if severe_warning_matched else model_prediction
        )
        requires_human_review = (
            severe_warning_matched or predicted_category == "REVIEW_REQUIRED"
        )

        explanation = (
            f"The synthetic-text classifier returned {model_prediction}. "
            "This output does not establish that the medicine caused any symptom."
        )
        if severe_warning_matched:
            explanation += (
                " Separate safety rules matched: "
                f"{', '.join(matched_severe_phrases)}. The final category is REVIEW_REQUIRED "
                "regardless of the model prediction."
            )

        if severe_warning_matched:
            human_review_recommendation = (
                "Prompt human assessment is recommended for the matched severe warning phrase(s)."
            )
        elif requires_human_review:
            human_review_recommendation = (
                "Human review is recommended for this experimental REVIEW_REQUIRED output."
            )
        else:
            human_review_recommendation = (
                "ROUTINE_REVIEW is not clinical clearance; use appropriate human review of the full case."
            )

        symptoms_have_vocabulary_match = self._has_known_vocabulary(
            model,
            preprocess_text(request.reported_symptoms),
        )
        if not symptoms_have_vocabulary_match:
            explanation += (
                " No training vocabulary terms matched the reported symptoms, so the model output "
                "may be uninformative."
            )

        return PredictionResponse(
            medicine_name=request.medicine_name,
            reported_symptoms=request.reported_symptoms,
            description=request.description,
            normalized_text=normalized_text,
            model_prediction=model_prediction,
            predicted_category=predicted_category,
            model_probabilities=class_probabilities,
            probability_note=PROBABILITY_NOTE,
            rule_based_safety_flag=(
                "SEVERE_WARNING_MATCHED"
                if severe_warning_matched
                else "NO_SEVERE_WARNING_MATCHED"
            ),
            matched_severe_phrases=matched_severe_phrases,
            requires_human_review=requires_human_review,
            human_review_recommendation=human_review_recommendation,
            explanation=explanation,
            disclaimer=DISCLAIMER,
        )

    def _load_model(self) -> Any:
        if self._model is not None:
            return self._model
        with self._load_lock:
            if self._model is not None:
                return self._model
            if not self.model_path.is_file():
                raise ModelFileMissingError(
                    "The trained model file is missing. Run `python train.py` before making predictions."
                )
            try:
                loaded_model = joblib.load(self.model_path)
            except (
                OSError,
                EOFError,
                ValueError,
                ImportError,
                AttributeError,
                KeyError,
                pickle.UnpicklingError,
            ) as exc:
                raise ModelLoadingError(
                    "The trained model file could not be loaded. Retrain it with `python train.py`."
                ) from exc
            if not callable(getattr(loaded_model, "predict", None)):
                raise ModelLoadingError("The saved file does not contain a prediction model.")
            self._model = loaded_model
            return self._model

    @staticmethod
    def _find_severe_phrases(text: str) -> list[str]:
        padded_text = f" {text} "
        return [
            phrase
            for phrase in SEVERE_WARNING_PHRASES
            if f" {phrase} " in padded_text
        ]

    @staticmethod
    def _has_known_vocabulary(model: Any, text: str) -> bool:
        pipeline_steps = getattr(model, "named_steps", {})
        vectorizer = pipeline_steps.get("tfidf") if hasattr(pipeline_steps, "get") else None
        if vectorizer is None:
            return True
        try:
            return bool(vectorizer.transform([text]).nnz)
        except (ValueError, TypeError, AttributeError) as exc:
            raise PredictionError("The model vocabulary could not process this input.") from exc
