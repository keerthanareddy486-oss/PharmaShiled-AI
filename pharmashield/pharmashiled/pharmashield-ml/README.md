# PharmaShield AI ADR Demonstration Microservice

This separate Python service demonstrates text classification for synthetic ADR-like text. Spring Boot calls its `POST /predict` endpoint for analysis; the frontend calls Spring Boot and does not call this service directly. The Python service does not connect to MySQL.

## Safety and dataset limits

- `data/synthetic_adr_dataset.csv` contains invented demonstration text only; it is not real patient data or clinical research.
- `REVIEW_REQUIRED` and `ROUTINE_REVIEW` are synthetic software-training labels, not clinically validated categories.
- The dataset is small and intentionally simple. Its train/test metrics are highly sensitive to the examples and split, and do not establish real-world accuracy, safety, causation, or clinical confidence.
- The Logistic Regression probabilities describe only this model's output on this synthetic dataset.
- A separate phrase-matching rule flags severe warning phrases. If one is found, the final category is `REVIEW_REQUIRED` even when the classifier predicts `ROUTINE_REVIEW`.
- Phrase matching is a basic demonstration rule, not context-aware clinical NLP. It may miss wording or flag a negated phrase. Severe flags recommend prompt human assessment; the service provides no diagnosis or treatment advice.
- Joblib model files use Python serialization. Load only model artifacts that you created and trust.

## Project files

- `app/main.py` — FastAPI application with `GET /health` and `POST /predict`.
- `app/schemas.py` — Validated request and response data models.
- `app/preprocessing.py` — Shared lowercase, punctuation, and whitespace normalization. It does not remove symptom words or stop words.
- `app/prediction_service.py` — Lazy model loading, predictions, probability reporting, and the independent severe-phrase safety flag.
- `app/model_training.py` — TF-IDF and Logistic Regression pipeline, deterministic evaluation, and Joblib model saving.
- `data/synthetic_adr_dataset.csv` — Small synthetic training dataset with an explicit `synthetic` marker.
- `models/` — Destination for the trained `adr_review_model.joblib` artifact.
- `tests/test_prediction.py` — API tests using FastAPI `TestClient` and a temporary trained model.
- `train.py` — Runs evaluation and trains/saves the final model.
- `requirements.txt` — Python packages used by the service and tests.

## Windows setup and run

Use Python 3.11 and run these commands from the backend folder:

```powershell
cd .\pharmashield-ml
py -3.11 -m venv venv
.\venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python train.py
python -m uvicorn app.main:app --reload --port 8000
```

If `python` already points to Python 3.11, `python -m venv venv` is equivalent to the `py -3.11` command above. In Command Prompt, activate with `venv\Scripts\activate.bat`.

`python train.py` prints precision, recall, F1-score, and a confusion matrix from a reproducible 75/25 stratified train/test split (random seed 42). It then retrains the pipeline on the full synthetic dataset and saves `models/adr_review_model.joblib`.

Open `http://127.0.0.1:8000/docs` to try the endpoints interactively. `GET /health` reports whether the model file exists. Run tests from the project folder with:

```powershell
pytest -q
```

## Prediction API

`POST /predict` accepts JSON such as:

```json
{
  "medicine_name": "DemoMedicine",
  "reported_symptoms": "Headache and nausea",
  "description": "Synthetic demonstration report"
}
```

The response includes the supplied fields, normalized text, the raw model category, the final category after any severe-warning override, model probabilities when available, matched warning phrases, and a human-review recommendation. Empty or invalid fields return HTTP 422. Missing or unloadable model files return HTTP 503; prediction failures return HTTP 500.

The `predicted_category` is an experimental software output, not a medical diagnosis, treatment recommendation, validated clinical risk score, or claim that a medicine caused a symptom.
