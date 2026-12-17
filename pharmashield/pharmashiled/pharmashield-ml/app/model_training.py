from pathlib import Path
from typing import Any

import joblib
import pandas as pd
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import classification_report, confusion_matrix
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline

from app.preprocessing import preprocess_text


PROJECT_ROOT = Path(__file__).resolve().parents[1]
DATASET_PATH = PROJECT_ROOT / "data" / "synthetic_adr_dataset.csv"
MODEL_PATH = PROJECT_ROOT / "models" / "adr_review_model.joblib"
CLASS_LABELS = ("REVIEW_REQUIRED", "ROUTINE_REVIEW")
RANDOM_SEED = 42


def build_model() -> Pipeline:
    return Pipeline(
        steps=[
            (
                "tfidf",
                TfidfVectorizer(
                    preprocessor=preprocess_text,
                    lowercase=False,
                    ngram_range=(1, 2),
                    token_pattern=r"(?u)\b\w+\b",
                ),
            ),
            (
                "classifier",
                LogisticRegression(
                    max_iter=1000,
                    class_weight="balanced",
                    random_state=RANDOM_SEED,
                ),
            ),
        ]
    )


def train_model(
    dataset_path: Path = DATASET_PATH,
    model_path: Path = MODEL_PATH,
) -> dict[str, Any]:
    dataset = pd.read_csv(dataset_path)
    required_columns = {"text", "label", "synthetic"}
    missing_columns = required_columns.difference(dataset.columns)
    if missing_columns:
        raise ValueError(f"Dataset is missing required columns: {sorted(missing_columns)}")
    if dataset.empty:
        raise ValueError("The synthetic training dataset is empty.")
    if not dataset["synthetic"].astype(str).str.lower().eq("true").all():
        raise ValueError("Every training row must be marked as synthetic.")

    texts = dataset["text"].fillna("").astype(str).map(preprocess_text)
    labels = dataset["label"].fillna("").astype(str)
    if texts.eq("").any():
        raise ValueError("Training text must not be empty.")
    if set(labels) != set(CLASS_LABELS):
        raise ValueError(f"Dataset labels must be exactly: {', '.join(CLASS_LABELS)}.")
    if labels.value_counts().min() < 2:
        raise ValueError("Each label needs at least two examples for a stratified split.")

    train_texts, test_texts, train_labels, test_labels = train_test_split(
        texts,
        labels,
        test_size=0.25,
        random_state=RANDOM_SEED,
        stratify=labels,
    )

    evaluation_model = build_model()
    evaluation_model.fit(train_texts, train_labels)
    predictions = evaluation_model.predict(test_texts)
    evaluation = {
        "random_seed": RANDOM_SEED,
        "test_examples": len(test_texts),
        "classification_report": classification_report(
            test_labels,
            predictions,
            labels=list(CLASS_LABELS),
            output_dict=True,
            zero_division=0,
        ),
        "confusion_matrix": confusion_matrix(
            test_labels,
            predictions,
            labels=list(CLASS_LABELS),
        ).tolist(),
        "confusion_matrix_labels": list(CLASS_LABELS),
    }

    final_model = build_model()
    final_model.fit(texts, labels)
    model_path.parent.mkdir(parents=True, exist_ok=True)
    joblib.dump(final_model, model_path)
    evaluation["model_path"] = str(model_path)
    return evaluation
