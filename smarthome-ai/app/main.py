from datetime import date, timedelta
from collections import defaultdict
from fastapi import FastAPI
from pydantic import BaseModel, ConfigDict, Field

app = FastAPI(title="SmartHomeAI forecasting service", version="1.0.0")


class DailyReading(BaseModel):
    model_config = ConfigDict(allow_inf_nan=False)

    date: date
    kwh: float = Field(ge=0)


class ForecastRequest(BaseModel):
    history: list[DailyReading] = Field(min_length=1, max_length=500)


class ForecastPoint(BaseModel):
    date: date
    kwh: float


class ForecastResponse(BaseModel):
    forecast: list[ForecastPoint]
    daily_average_kwh: float
    trend: str
    model: str
    recommendations: list[str]


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/forecast", response_model=ForecastResponse)
def forecast(request: ForecastRequest) -> ForecastResponse:
    readings = sorted(request.history, key=lambda reading: reading.date)
    first_day = readings[0].date
    last_day = readings[-1].date
    average = sum(reading.kwh for reading in readings) / len(readings)

    # Fit a least-squares daily trend using elapsed calendar days, not list positions.
    x_values = [(reading.date - first_day).days for reading in readings]
    x_mean = sum(x_values) / len(x_values)
    y_mean = average
    denominator = sum((x - x_mean) ** 2 for x in x_values)
    slope = (
        sum((x - x_mean) * (reading.kwh - y_mean) for x, reading in zip(x_values, readings))
        / denominator
        if denominator
        else 0.0
    )
    weekday_totals: dict[int, list[float]] = defaultdict(list)
    for reading in readings:
        weekday_totals[reading.date.weekday()].append(reading.kwh)
    use_weekday_profile = (
        (last_day - first_day).days >= 13 and len(weekday_totals) == 7
    )
    forecast_values = []
    for offset in range(1, 8):
        forecast_date = last_day + timedelta(days=offset)
        if use_weekday_profile:
            predicted_kwh = sum(weekday_totals[forecast_date.weekday()]) / len(
                weekday_totals[forecast_date.weekday()]
            )
        else:
            predicted_kwh = readings[-1].kwh + slope * offset
        forecast_values.append(
            ForecastPoint(date=forecast_date, kwh=round(max(0.0, predicted_kwh), 2))
        )
    trend = "increasing" if slope > max(0.05, average * 0.02) else (
        "decreasing" if slope < -max(0.05, average * 0.02) else "stable"
    )
    recommendations: list[str] = []
    if trend == "increasing":
        recommendations.append("La consommation est en hausse : vérifiez les appareils les plus énergivores.")
    if average > 10:
        recommendations.append("Décalez les appareils non prioritaires vers les heures creuses.")
    if not recommendations:
        recommendations.append("La consommation est stable. Continuez à suivre vos relevés régulièrement.")

    return ForecastResponse(
        forecast=forecast_values,
        daily_average_kwh=round(average, 2),
        trend=trend,
        model=(
            "Profil hebdomadaire personnalisé"
            if use_weekday_profile
            else "Tendance linéaire (historique court)"
        ),
        recommendations=recommendations,
    )
