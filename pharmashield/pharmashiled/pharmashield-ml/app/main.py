from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, HTTPException

from app.prediction_service import (
    InvalidPredictionInputError,
    ModelFileMissingError,
    ModelLoadingError,
    PredictionError,
    PredictionService,
)
from app.schemas import PredictionRequest, PredictionResponse


prediction_service = PredictionService()


@asynccontextmanager
async def lifespan(_: FastAPI):
    try:
        prediction_service._load_model()
    except (ModelFileMissingError, ModelLoadingError):
        pass
    yield


app = FastAPI(
    title="PharmaShield AI ADR Demonstration Microservice",
    description=(
        "Experimental text classification using synthetic demonstration examples. "
        "This service does not provide medical advice or establish medicine causation."
    ),
    version="0.1.0",
    lifespan=lifespan,
)


def get_prediction_service() -> PredictionService:
    return prediction_service


@app.get("/health")
def health() -> dict[str, str | bool]:
    return {
        "status": "ok",
        "model_file_present": prediction_service.model_path.is_file(),
    }


@app.post("/predict", response_model=PredictionResponse)
def predict(
    request: PredictionRequest,
    service: PredictionService = Depends(get_prediction_service),
) -> PredictionResponse:
    try:
        return service.predict(request)
    except InvalidPredictionInputError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    except (ModelFileMissingError, ModelLoadingError) as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except PredictionError as exc:
        raise HTTPException(status_code=500, detail=str(exc)) from exc
