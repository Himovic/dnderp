"""Extraction of the header fields of a supplier invoice from the text layer of a PDF (proposals to be checked)."""
from __future__ import annotations

import io
import re

from pypdf import PdfReader

_AMOUNT = r"(-?\d{1,3}(?:[   .]\d{3})*(?:,\d{1,2})?|-?\d+(?:[.,]\d{1,2})?)"
_PATTERNS = {
    "invoice_number": r"(?:facture|invoice|fact\.?)\s*(?:n[°o]\.?|num[ée]ro|no\.?|#)\s*[:\-]?\s*([A-Z0-9][A-Z0-9/\-_.]{2,30})",
    "invoice_date": r"(?:date(?: de facture| facture)?|du)\s*[:\-]?\s*(\d{1,2}[/.\-]\d{1,2}[/.\-]\d{2,4}|\d{4}-\d{2}-\d{2})",
    "nif": r"\bNIF\s*[:\-]?\s*(\d{15,20})",
    "net": r"(?:total\s*)?(?:HT|hors taxes?|net)\s*[:\-]?\s*" + _AMOUNT,
    "vat": r"(?:TVA|VAT)(?:\s*\d{1,2}(?:[.,]\d+)?\s*%)?\s*[:\-]?\s*" + _AMOUNT,
    "gross": r"(?:total\s*)?(?:TTC|toutes taxes|net à payer|total à payer)\s*[:\-]?\s*" + _AMOUNT,
}


def _number(text: str) -> float:
    t = text.replace(" ", "").replace(" ", "").replace(" ", "")
    if "," in t:
        t = t.replace(".", "").replace(",", ".")
    elif t.count(".") > 1 or re.fullmatch(r"-?\d{1,3}(\.\d{3})+", t):
        t = t.replace(".", "")
    return float(t)


def _date(text: str) -> str:
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
        return text
    d, m, y = re.split(r"[/.\-]", text)
    y = ("20" + y) if len(y) == 2 else y
    return f"{int(y):04d}-{int(m):02d}-{int(d):02d}"


def fields_from_text(text: str) -> dict:
    """Fields found with a confidence: 1.0 when amounts are consistent (net + VAT = gross), else 0.5."""
    found: dict = {}
    for name, pattern in _PATTERNS.items():
        m = re.search(pattern, text, flags=re.IGNORECASE)
        if not m:
            continue
        raw = m.group(1)
        try:
            if name in ("net", "vat", "gross"):
                found[name] = _number(raw)
            elif name == "invoice_date":
                found[name] = _date(raw)
            else:
                found[name] = raw.strip()
        except ValueError:
            continue
    consistent = all(k in found for k in ("net", "vat", "gross")) and abs(found["net"] + found["vat"] - found["gross"]) < 0.05
    found["confidence"] = 1.0 if consistent else 0.5
    return found


def text_of_pdf(data: bytes) -> str:
    reader = PdfReader(io.BytesIO(data))
    return "\n".join((page.extract_text() or "") for page in reader.pages)
