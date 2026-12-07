"""HTTP API of the AI service (internal network only; the ERP calls it and stores the proposals)."""
from __future__ import annotations

import base64

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from .anomalies import anomalies
from .extract import fields_from_text, text_of_pdf
from .forecast import forecast

app = FastAPI(title="D&D ERP AI service", version="1.0.0",
              description="Forecasts, anomalies and document extraction. Proposals only: the ERP user decides.")

MAX_POINTS = 10_000


class ForecastRequest(BaseModel):
    series: list[float] = Field(min_length=1, max_length=MAX_POINTS)
    horizon: int = Field(ge=1, le=120)
    season: int = Field(default=0, ge=0, le=52)


class AnomalyRequest(BaseModel):
    values: list[float | None] = Field(min_length=1, max_length=MAX_POINTS)
    threshold: float = Field(default=3.5, gt=0)


class ExtractRequest(BaseModel):
    content_base64: str | None = None
    text: str | None = None


@app.get("/health")
def health() -> dict:
    return {"status": "UP"}


@app.post("/forecast")
def post_forecast(r: ForecastRequest) -> dict:
    f = forecast(r.series, r.horizon, r.season)
    return f.__dict__


@app.post("/anomalies")
def post_anomalies(r: AnomalyRequest) -> dict:
    return {"anomalies": anomalies(r.values, r.threshold)}


@app.post("/extract")
def post_extract(r: ExtractRequest) -> dict:
    if r.text:
        return fields_from_text(r.text)
    if not r.content_base64:
        raise HTTPException(status_code=400, detail="content_base64 or text required")
    try:
        data = base64.b64decode(r.content_base64, validate=True)
        text = text_of_pdf(data)
    except Exception as e:  # noqa: BLE001 - any unreadable document is a client error
        raise HTTPException(status_code=422, detail=f"unreadable document: {type(e).__name__}") from e
    result = fields_from_text(text)
    result["characters"] = len(text)
    return result
