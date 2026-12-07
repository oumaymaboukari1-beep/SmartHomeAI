from datetime import date, timedelta

import pytest
from pydantic import ValidationError

from app.dataset import aggregate_household_csv, evaluate_weekday_model
from app.main import ForecastRequest, forecast


def test_forecast_returns_seven_days_and_trend():
    today = date(2026, 1, 10)
    history = [
        {"date": (today - timedelta(days=2 - index)).isoformat(), "kwh": 3 + index}
        for index in range(3)
    ]

    result = forecast(ForecastRequest.model_validate({"history": history}))

    assert len(result.forecast) == 7
    assert result.trend == "increasing"
    assert result.model == "Tendance linéaire (historique court)"
    assert result.forecast[0].date == today + timedelta(days=1)


def test_forecast_uses_personal_weekday_profile_when_history_is_sufficient():
    start = date(2026, 1, 5)
    history = [
        {"date": (start + timedelta(days=index)).isoformat(), "kwh": float(index % 7 + 1)}
        for index in range(21)
    ]

    result = forecast(ForecastRequest.model_validate({"history": history}))

    assert result.model == "Profil hebdomadaire personnalisé"
    assert [point.kwh for point in result.forecast] == [1, 2, 3, 4, 5, 6, 7]


def test_forecast_rejects_negative_reading():
    with pytest.raises(ValidationError):
        ForecastRequest.model_validate({"history": [{"date": "2026-01-01", "kwh": -1}]})


def test_household_csv_energy_is_split_at_midnight(tmp_path):
    source = tmp_path / "house.csv"
    destination = tmp_path / "daily.csv"
    source.write_text(
        "Time,Aggregate,Issues\n"
        "2013-10-09 23:30:00,1000,0\n"
        "2013-10-10 00:30:00,1000,0\n",
        encoding="utf-8",
    )

    days_written, skipped_rows, skipped_gaps = aggregate_household_csv(
        source, destination, min_daily_coverage=0.0, max_gap_seconds=3600
    )

    assert (days_written, skipped_rows, skipped_gaps) == (2, 0, 0)
    assert destination.read_text(encoding="utf-8").splitlines() == [
        "date,kwh,coverage_hours",
        "2013-10-09,0.500000,0.500",
        "2013-10-10,0.500000,0.500",
    ]


def test_weekday_model_uses_only_chronological_training_data():
    start = date(2026, 1, 5)
    observations = [
        (start + timedelta(days=index), 1.0 if index % 7 < 5 else 3.0)
        for index in range(28)
    ]

    result = evaluate_weekday_model(observations)

    assert result["training_days"] == 22
    assert result["test_days"] == 6
    assert result["weekday_model_mae_kwh"] < result["mean_baseline_mae_kwh"]
