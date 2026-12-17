from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator


ReviewCategory = Literal["REVIEW_REQUIRED", "ROUTINE_REVIEW"]
SafetyFlag = Literal["SEVERE_WARNING_MATCHED", "NO_SEVERE_WARNING_MATCHED"]


class PredictionRequest(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True)

    medicine_name: str = Field(min_length=1, max_length=255)
    reported_symptoms: str = Field(min_length=1, max_length=5000)
    description: str | None = Field(default=None, max_length=5000)

    @field_validator("medicine_name", "reported_symptoms")
    @classmethod
    def require_non_blank_text(cls, value: str) -> str:
        if not value.strip():
            raise ValueError("This field must not be blank.")
        return value


class PredictionResponse(BaseModel):
    medicine_name: str
    reported_symptoms: str
    description: str | None
    normalized_text: str
    model_prediction: ReviewCategory
    predicted_category: ReviewCategory
    model_probabilities: dict[str, float] | None
    probability_note: str
    rule_based_safety_flag: SafetyFlag
    matched_severe_phrases: list[str]
    requires_human_review: bool
    human_review_recommendation: str
    explanation: str
    disclaimer: str
