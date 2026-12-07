# syntax=docker/dockerfile:1.7
# AI service (forecasts, anomalies, document extraction). Internal network only: the ERP calls it, never the browser.
FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /srv
COPY requirements.txt .
# Optional corporate/proxy CA certificate (PEM) passed as build secret "extra_ca".
RUN --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then cat /etc/ssl/certs/ca-certificates.crt /run/secrets/extra_ca > /tmp/ca.pem; \
    else cp /etc/ssl/certs/ca-certificates.crt /tmp/ca.pem; fi \
    && PIP_CERT=/tmp/ca.pem pip install --no-cache-dir -r requirements.txt \
    && rm /tmp/ca.pem \
    && useradd --system --uid 10001 ai
COPY app ./app
USER 10001
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=3s CMD python -c "import urllib.request;urllib.request.urlopen('http://localhost:8000/health')"
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
