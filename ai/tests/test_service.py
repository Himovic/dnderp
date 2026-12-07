from fastapi.testclient import TestClient

from app.anomalies import anomalies
from app.extract import fields_from_text
from app.forecast import forecast
from app.main import app

client = TestClient(app)


def test_linear_trend_is_extrapolated():
    f = forecast([10, 12, 14, 16, 18, 20], 3)
    assert f.method == "holt"
    assert abs(f.values[0] - 22) < 1 and abs(f.values[2] - 26) < 1.5
    assert all(lo <= v <= hi for lo, v, hi in zip(f.lower, f.values, f.upper))


def test_seasonality_used_with_two_full_seasons():
    series = [10, 20, 30, 10, 20, 30, 10, 20, 30]
    f = forecast(series, 3, season=3)
    assert f.method == "holt-winters"
    assert f.values[0] < f.values[1] < f.values[2]


def test_single_point_is_a_naive_forecast():
    assert forecast([5], 2).values == [5.0, 5.0]


def test_anomalies_robust_to_outliers():
    out = anomalies([100, 102, 98, 101, 99, 250, 100, None])
    assert [a["index"] for a in out] == [5]
    assert out[0]["direction"] == "HIGH"
    assert anomalies([1, 2, 3]) == []


def test_invoice_fields_extracted_with_consistency_check():
    text = "SARL EMBALLAGES\nNIF : 000216001234567\nFacture N° FA-2026/0042\nDate : 03/11/2026\n" \
           "Total HT : 100 000,00\nTVA 19 % : 19 000,00\nTotal TTC : 119 000,00"
    f = fields_from_text(text)
    assert f["invoice_number"] == "FA-2026/0042"
    assert f["invoice_date"] == "2026-11-03"
    assert f["nif"] == "000216001234567"
    assert (f["net"], f["vat"], f["gross"]) == (100000.0, 19000.0, 119000.0)
    assert f["confidence"] == 1.0


def test_inconsistent_amounts_lower_the_confidence():
    f = fields_from_text("Total HT : 100,00\nTVA : 19,00\nTotal TTC : 150,00")
    assert f["confidence"] == 0.5


def test_api_endpoints_and_validation():
    assert client.get("/health").json() == {"status": "UP"}
    r = client.post("/forecast", json={"series": [1, 2, 3, 4], "horizon": 2})
    assert r.status_code == 200 and len(r.json()["values"]) == 2
    assert client.post("/forecast", json={"series": [], "horizon": 2}).status_code == 422
    assert client.post("/anomalies", json={"values": [1, 1, 1, 1, 9]}).json()["anomalies"][0]["index"] == 4
    assert client.post("/extract", json={}).status_code == 400
    assert client.post("/extract", json={"content_base64": "bm90IGEgcGRm"}).status_code == 422
