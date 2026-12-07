"""Holt (double exponential) smoothing with optional additive seasonality, parameters chosen by grid search."""
from __future__ import annotations

from dataclasses import dataclass
from math import sqrt


@dataclass
class Forecast:
    values: list[float]
    lower: list[float]
    upper: list[float]
    alpha: float
    beta: float
    gamma: float
    season: int
    rmse: float
    method: str


def _fit(series: list[float], alpha: float, beta: float, gamma: float, season: int) -> tuple[float, float, list[float], float]:
    """Runs the smoothing; returns the last level, trend, seasonal factors and the one-step-ahead RMSE."""
    level = series[0]
    trend = (series[1] - series[0]) if len(series) > 1 else 0.0
    seasonal = [0.0] * season if season else []
    if season:
        first = series[:season]
        mean = sum(first) / season
        seasonal = [x - mean for x in first]
        level = mean
    errors: list[float] = []
    for t in range(1, len(series)):
        s = seasonal[t % season] if season else 0.0
        predicted = level + trend + s
        errors.append(series[t] - predicted)
        previous = level
        level = alpha * (series[t] - s) + (1 - alpha) * (level + trend)
        trend = beta * (level - previous) + (1 - beta) * trend
        if season:
            seasonal[t % season] = gamma * (series[t] - level) + (1 - gamma) * s
    rmse = sqrt(sum(e * e for e in errors) / len(errors)) if errors else 0.0
    return level, trend, seasonal, rmse


def forecast(series: list[float], horizon: int, season: int = 0) -> Forecast:
    """Forecast of the next `horizon` periods; seasonality used only with two full seasons of history."""
    if not series:
        raise ValueError("empty series")
    if horizon < 1:
        raise ValueError("horizon must be positive")
    if len(series) == 1:
        v = float(series[0])
        return Forecast([v] * horizon, [v] * horizon, [v] * horizon, 1.0, 0.0, 0.0, 0, 0.0, "naive")
    use_season = season if season and len(series) >= 2 * season else 0
    grid = [0.1, 0.3, 0.5, 0.7, 0.9]
    best = None
    for a in grid:
        for b in [0.0, 0.1, 0.3]:
            for g in (grid if use_season else [0.0]):
                level, trend, seasonal, rmse = _fit(series, a, b, g, use_season)
                if best is None or rmse < best[0]:
                    best = (rmse, a, b, g, level, trend, seasonal)
    rmse, a, b, g, level, trend, seasonal = best
    values, lower, upper = [], [], []
    n = len(series)
    for h in range(1, horizon + 1):
        s = seasonal[(n - 1 + h) % use_season] if use_season else 0.0
        v = level + h * trend + s
        width = 1.96 * rmse * sqrt(h)
        values.append(round(v, 4))
        lower.append(round(v - width, 4))
        upper.append(round(v + width, 4))
    method = "holt-winters" if use_season else "holt"
    return Forecast(values, lower, upper, a, b, g, use_season, round(rmse, 4), method)
