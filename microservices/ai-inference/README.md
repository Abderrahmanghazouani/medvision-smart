# ai-inference

FastAPI inference API. The CPU image mounts `poids_v2_fp16/` read-only at `/models`.
Run locally from this directory with `MODEL_DIR=../../poids_v2_fp16` (PowerShell:
`$env:MODEL_DIR='../../poids_v2_fp16'; py -m uvicorn app.main:app --port 8000`).

Endpoints: `POST /api/v1/predict` (multipart fields `image`, `modele`, `dataset`),
`GET /api/v1/models`, `GET /health`, `GET /metrics`, and FastAPI `/docs`.
PNG output uses byte values 0 and 255; `surface_px` counts foreground pixels.

Tests: `py -m pytest tests -q`. Set `DEVICE=cpu` to force CPU. `MAX_IMAGE_BYTES`,
`MODEL_DIR`, `CONSUL_URL`, `SERVICE_URL` and `LOG_LEVEL` are configurable.
