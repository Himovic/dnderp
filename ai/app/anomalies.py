"""Robust anomaly detection: distance to the median in median absolute deviations (MAD)."""
from __future__ import annotations

from statistics import median


def anomalies(values: list[float | None], threshold: float = 3.5) -> list[dict]:
    """Indexes whose modified z-score (0.6745 × |x − median| / MAD) exceeds the threshold."""
    points = [(i, float(v)) for i, v in enumerate(values) if v is not None]
    if len(points) < 4:
        return []
    xs = [v for _, v in points]
    med = median(xs)
    mad = median(abs(x - med) for x in xs)
    out = []
    for i, x in points:
        if mad == 0:
            score = 0.0 if x == med else float("inf")
        else:
            score = 0.6745 * abs(x - med) / mad
        if score > threshold:
            out.append({"index": i, "value": x, "median": med,
                        "score": round(score, 2) if score != float("inf") else None,
                        "direction": "HIGH" if x > med else "LOW"})
    return out
