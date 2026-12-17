import re
import unicodedata


def preprocess_text(text: str | None) -> str:
    """Normalize text without removing words that may describe symptoms."""
    if text is None:
        return ""

    normalized = unicodedata.normalize("NFKC", text).lower()
    normalized = re.sub(r"[^\w\s]", " ", normalized, flags=re.UNICODE)
    normalized = re.sub(r"_+", " ", normalized)
    return " ".join(normalized.split())


def combine_report_text(
    medicine_name: str,
    reported_symptoms: str,
    description: str | None = None,
) -> str:
    parts = [medicine_name, reported_symptoms, description or ""]
    return preprocess_text(" ".join(parts))
