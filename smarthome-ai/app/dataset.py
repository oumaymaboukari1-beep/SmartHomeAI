import argparse
import csv
import json
import math
from collections import defaultdict
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta
from pathlib import Path
from typing import Sequence


@dataclass
class DailyTotal:
    energy_kwh: float = 0.0
    covered_seconds: float = 0.0


def aggregate_household_csv(
    input_path: Path,
    output_path: Path,
    min_daily_coverage: float = 0.95,
    max_gap_seconds: int = 60,
) -> tuple[int, int, int]:
    if not 0 <= min_daily_coverage <= 1:
        raise ValueError("min_daily_coverage must be between 0 and 1")
    if max_gap_seconds <= 0:
        raise ValueError("max_gap_seconds must be positive")

    daily_totals: dict[date, DailyTotal] = defaultdict(DailyTotal)
    skipped_rows = 0
    skipped_gaps = 0
    previous: tuple[datetime, float] | None = None

    with input_path.open("r", newline="", encoding="utf-8-sig") as source:
        reader = csv.DictReader(source)
        required_columns = {"Time", "Aggregate"}
        if not reader.fieldnames or not required_columns.issubset(reader.fieldnames):
            raise ValueError("CSV must contain Time and Aggregate columns")

        for row in reader:
            try:
                if row.get("Issues", "0").strip() not in ("", "0"):
                    raise ValueError("row is marked with an issue")
                timestamp = datetime.strptime(row["Time"], "%Y-%m-%d %H:%M:%S")
                power_watts = float(row["Aggregate"])
                if not math.isfinite(power_watts) or power_watts < 0:
                    raise ValueError("Aggregate must be a finite non-negative watt value")
            except (KeyError, TypeError, ValueError):
                skipped_rows += 1
                previous = None
                continue

            if previous is not None:
                previous_time, previous_power = previous
                interval_seconds = (timestamp - previous_time).total_seconds()
                if interval_seconds <= 0:
                    skipped_rows += 1
                elif interval_seconds <= max_gap_seconds:
                    _add_interval_energy(
                        daily_totals, previous_time, timestamp, previous_power
                    )
                else:
                    skipped_gaps += 1
            previous = (timestamp, power_watts)

    output_path.parent.mkdir(parents=True, exist_ok=True)
    written_days = 0
    with output_path.open("w", newline="", encoding="utf-8") as destination:
        writer = csv.writer(destination)
        writer.writerow(("date", "kwh", "coverage_hours"))
        for day, total in sorted(daily_totals.items()):
            if total.covered_seconds < 86400 * min_daily_coverage:
                continue
            writer.writerow(
                (
                    day.isoformat(),
                    f"{total.energy_kwh:.6f}",
                    f"{total.covered_seconds / 3600:.3f}",
                )
            )
            written_days += 1

    if written_days == 0:
        raise ValueError(
            "No complete days were produced; check CSV units, timestamps, and coverage threshold"
        )
    return written_days, skipped_rows, skipped_gaps


def _add_interval_energy(
    daily_totals: dict[date, DailyTotal],
    start: datetime,
    end: datetime,
    power_watts: float,
) -> None:
    cursor = start
    while cursor < end:
        next_day = datetime.combine(cursor.date() + timedelta(days=1), time.min)
        interval_end = min(end, next_day)
        seconds = (interval_end - cursor).total_seconds()
        total = daily_totals[cursor.date()]
        total.energy_kwh += power_watts * seconds / 3_600_000
        total.covered_seconds += seconds
        cursor = interval_end


def evaluate_weekday_model(
    observations: Sequence[tuple[date, float]],
) -> dict[str, float | int]:
    ordered = sorted(observations)
    split_index = int(len(ordered) * 0.8)
    training = ordered[:split_index]
    testing = ordered[split_index:]
    if len(training) < 7 or not testing:
        raise ValueError("At least 7 training days and 1 chronological test day are required")

    weekday_totals = [0.0] * 7
    weekday_counts = [0] * 7
    for observed_day, energy_kwh in training:
        weekday_totals[observed_day.weekday()] += energy_kwh
        weekday_counts[observed_day.weekday()] += 1
    if any(count == 0 for count in weekday_counts):
        raise ValueError("Training data must include at least one observation for every weekday")

    weekday_averages = [
        weekday_totals[index] / weekday_counts[index] for index in range(7)
    ]
    baseline = sum(energy for _, energy in training) / len(training)
    model_errors = [
        weekday_averages[observed_day.weekday()] - actual
        for observed_day, actual in testing
    ]
    baseline_errors = [baseline - actual for _, actual in testing]
    model_mae = sum(abs(error) for error in model_errors) / len(model_errors)
    baseline_mae = sum(abs(error) for error in baseline_errors) / len(baseline_errors)
    model_rmse = math.sqrt(sum(error * error for error in model_errors) / len(model_errors))

    return {
        "training_days": len(training),
        "test_days": len(testing),
        "weekday_model_mae_kwh": round(model_mae, 4),
        "weekday_model_rmse_kwh": round(model_rmse, 4),
        "mean_baseline_mae_kwh": round(baseline_mae, 4),
        "weekday_model_beats_baseline": model_mae < baseline_mae,
        "mae_improvement_percent": round(
            (baseline_mae - model_mae) / baseline_mae * 100, 2
        )
        if baseline_mae
        else 0.0,
    }


def load_daily_observations(path: Path) -> list[tuple[date, float]]:
    with path.open("r", newline="", encoding="utf-8") as source:
        reader = csv.DictReader(source)
        if not reader.fieldnames or not {"date", "kwh"}.issubset(reader.fieldnames):
            raise ValueError("Daily dataset must contain date and kwh columns")
        return [
            (date.fromisoformat(row["date"]), float(row["kwh"]))
            for row in reader
        ]


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Aggregate House 1 power readings and evaluate a weekday model."
    )
    parser.add_argument("--input", type=Path, required=True, help="Path to CLEAN_House1.csv")
    parser.add_argument("--output", type=Path, required=True, help="Output daily CSV path")
    parser.add_argument("--min-daily-coverage", type=float, default=0.95)
    parser.add_argument("--max-gap-seconds", type=int, default=60)
    args = parser.parse_args()

    written_days, skipped_rows, skipped_gaps = aggregate_household_csv(
        args.input,
        args.output,
        min_daily_coverage=args.min_daily_coverage,
        max_gap_seconds=args.max_gap_seconds,
    )
    metrics = evaluate_weekday_model(load_daily_observations(args.output))
    print(
        json.dumps(
            {
                "daily_dataset": str(args.output),
                "days_written": written_days,
                "rows_skipped": skipped_rows,
                "long_gaps_skipped": skipped_gaps,
                "evaluation": metrics,
            },
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
