import base64
import logging
import os
import time
from contextlib import asynccontextmanager
from pathlib import Path

import cv2
import numpy as np
import torch
from fastapi import FastAPI, File, Form, HTTPException, Request, UploadFile
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from prometheus_fastapi_instrumentator import Instrumentator

MAX_BYTES = int(os.getenv("MAX_IMAGE_BYTES", str(10 * 1024 * 1024)))
MODEL_DIR = Path(os.getenv("MODEL_DIR", "/models"))
CONSUL_URL = os.getenv("CONSUL_URL", "http://localhost:8500")
SERVICE_URL = os.getenv("SERVICE_URL", "http://localhost:8000")
MEAN = np.array([.485, .456, .406], np.float32)
STD = np.array([.229, .224, .225], np.float32)
logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"), format="%(asctime)s %(levelname)s %(message)s")
log = logging.getLogger("ai-inference")
models: dict[tuple[str, str], torch.nn.Module] = {}
model_errors: dict[tuple[str, str], str] = {}
device = torch.device("cuda" if torch.cuda.is_available() and os.getenv("DEVICE", "auto") != "cpu" else "cpu")


def load_models() -> None:
    import sys
    factory_dir = os.getenv("MODEL_FACTORY_DIR")
    if factory_dir is None:
        factory_dir = str(Path(__file__).resolve().parents[3] / "deep-learning")
    sys.path.insert(0, factory_dir)
    from models import creer_modele

    for dataset in ("busi", "kvasir"):
        for name in ("unet", "unetpp", "segformer"):
            key = (name, dataset)
            path = MODEL_DIR / f"{dataset}_{name}_graine0_fp16.pth"
            try:
                if not path.is_file():
                    raise FileNotFoundError(path.name)
                net = creer_modele(name, pretrained=False)
                weights = torch.load(path, map_location="cpu", weights_only=True)
                net.load_state_dict({k: v.float() for k, v in weights.items()}, strict=True)
                net.to(device).eval()
                models[key] = net
            except Exception as exc:
                model_errors[key] = type(exc).__name__
                log.error("Model unavailable model=%s dataset=%s error=%s", name, dataset, type(exc).__name__)


def register_consul() -> None:
    import httpx
    try:
        response = httpx.put(f"{CONSUL_URL}/v1/agent/service/register", json={
            "Name": "ai-inference", "Address": os.getenv("CONSUL_ADDRESS", "ai-inference"),
            "Port": int(os.getenv("PORT", "8000")), "Check": {
                "HTTP": f"{SERVICE_URL}/health", "Interval": "10s", "DeregisterCriticalServiceAfter": "1m"}})
        response.raise_for_status()
    except Exception as exc:
        log.warning("Consul registration unavailable error=%s", type(exc).__name__)


@asynccontextmanager
async def lifespan(_: FastAPI):
    load_models()
    register_consul()
    yield


app = FastAPI(title="MedVision AI Inference", version="1.0.0", lifespan=lifespan)
Instrumentator().instrument(app).expose(app, endpoint="/metrics")


@app.exception_handler(RequestValidationError)
async def invalid_request(_: Request, __: RequestValidationError):
    return JSONResponse(status_code=400, content={"detail": {"code": "PARAMETRES_INVALIDES"}})


@app.get("/health")
def health():
    if model_errors:
        raise HTTPException(503, detail={"code": "MODELS_UNAVAILABLE", "count": len(model_errors)})
    return {"status": "UP", "modeles_charges": len(models)}


@app.get("/api/v1/models")
def list_models():
    return {"modeles": [{"modele": m, "dataset": d} for m, d in sorted(models)]}


@app.post("/api/v1/predict")
async def predict(image: UploadFile = File(...), modele: str = Form(...), dataset: str = Form(...)):
    if modele not in ("unet", "unetpp", "segformer"):
        raise HTTPException(404, detail={"code": "MODELE_INTROUVABLE"})
    if dataset not in ("busi", "kvasir"):
        raise HTTPException(400, detail={"code": "PARAMETRES_INVALIDES"})
    if image.content_type not in ("image/png", "image/jpeg"):
        raise HTTPException(400, detail={"code": "FORMAT_IMAGE_INVALIDE"})
    raw = await image.read(MAX_BYTES + 1)
    if len(raw) > MAX_BYTES:
        raise HTTPException(413, detail={"code": "IMAGE_TROP_VOLUMINEUSE"})
    arr = cv2.imdecode(np.frombuffer(raw, np.uint8), cv2.IMREAD_COLOR)
    if arr is None:
        raise HTTPException(400, detail={"code": "IMAGE_ILLISIBLE"})
    h, w = arr.shape[:2]
    rgb = cv2.resize(cv2.cvtColor(arr, cv2.COLOR_BGR2RGB), (256, 256), interpolation=cv2.INTER_AREA)
    x = torch.from_numpy(((rgb.astype(np.float32) / 255 - MEAN) / STD).transpose(2, 0, 1).copy()).unsqueeze(0).to(device)
    net = models.get((modele, dataset))
    if net is None:
        if (modele, dataset) in model_errors:
            raise HTTPException(503, detail={"code": "MODELE_INDISPONIBLE"})
        raise HTTPException(404, detail={"code": "MODELE_INTRouvable"})
    start = time.perf_counter()
    try:
        with torch.no_grad():
            mask = (torch.sigmoid(net(x))[0, 0] > .5).byte().cpu().numpy()
        latency = (time.perf_counter() - start) * 1000
    except Exception as exc:
        log.exception("Inference failed")  # pas de valeur saisie par l'utilisateur dans les logs (injection de log)
        raise HTTPException(503, detail={"code": "INFERENCE_INDISPONIBLE"}) from exc
    mask = cv2.resize(mask, (w, h), interpolation=cv2.INTER_NEAREST)
    ok, png = cv2.imencode(".png", mask * 255)
    if not ok:
        raise HTTPException(503, detail={"code": "ENCODAGE_INDISPONIBLE"})
    return {"modele": modele, "dataset": dataset, "masque_png": base64.b64encode(png).decode(),
            "largeur": w, "hauteur": h, "surface_px": int(mask.sum()), "latence_ms": round(latency, 2)}
