import base64
import io

import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

from app import main


@pytest.fixture
def client(monkeypatch):
    class FakeModel:
        def __call__(self, tensor):
            import torch
            return torch.ones((1, 1, 256, 256), device=tensor.device)
    monkeypatch.setattr(main, "models", {("unet", "busi"): FakeModel()})
    monkeypatch.setattr(main, "model_errors", {})
    monkeypatch.setattr(main, "load_models", lambda: None)
    monkeypatch.setattr(main, "register_consul", lambda: None)
    with TestClient(main.app) as c:
        yield c


def png_bytes(width=48, height=32):
    ok, buf = cv2.imencode(".png", np.zeros((height, width, 3), np.uint8))
    assert ok
    return buf.tobytes()


def test_predict_dimensions_binary_base64(client):
    response = client.post("/api/v1/predict", files={"image": ("x.png", png_bytes(), "image/png")},
                           data={"modele": "unet", "dataset": "busi"})
    assert response.status_code == 200
    body = response.json()
    decoded = base64.b64decode(body["masque_png"], validate=True)
    mask = cv2.imdecode(np.frombuffer(decoded, np.uint8), cv2.IMREAD_GRAYSCALE)
    assert (body["largeur"], body["hauteur"]) == (48, 32)
    assert set(np.unique(mask)) <= {0, 255}
    assert body["surface_px"] == 48 * 32


def test_invalid_model_is_404(client):
    r = client.post("/api/v1/predict", files={"image": ("x.png", png_bytes(), "image/png")},
                    data={"modele": "bad", "dataset": "busi"})
    assert r.status_code == 404


def test_invalid_dataset_is_400(client):
    r = client.post("/api/v1/predict", files={"image": ("x.png", png_bytes(), "image/png")},
                    data={"modele": "unet", "dataset": "bad"})
    assert r.status_code == 400


def test_missing_prediction_fields_are_400(client):
    r = client.post("/api/v1/predict", files={"image": ("x.png", png_bytes(), "image/png")},
                    data={"modele": "unet"})
    assert r.status_code == 400
    assert r.json()["detail"]["code"] == "PARAMETRES_INVALIDES"

    r = client.post("/api/v1/predict", data={"modele": "unet", "dataset": "busi"})
    assert r.status_code == 400

    r = client.post("/api/v1/predict", files={"image": ("x.png", png_bytes(), "image/png")},
                    data={"dataset": "busi"})
    assert r.status_code == 400


def test_unsupported_or_unreadable_image_is_400(client):
    r = client.post("/api/v1/predict", files={"image": ("x.txt", b"text", "text/plain")},
                    data={"modele": "unet", "dataset": "busi"})
    assert r.status_code == 400

    r = client.post("/api/v1/predict", files={"image": ("x.png", b"not a png", "image/png")},
                    data={"modele": "unet", "dataset": "busi"})
    assert r.status_code == 400


def test_too_large_is_413(client, monkeypatch):
    monkeypatch.setattr(main, "MAX_BYTES", 10)
    r = client.post("/api/v1/predict", files={"image": ("x.png", png_bytes(), "image/png")},
                    data={"modele": "unet", "dataset": "busi"})
    assert r.status_code == 413


def test_unavailable_is_503(client, monkeypatch):
    monkeypatch.setattr(main, "models", {})
    monkeypatch.setattr(main, "model_errors", {("unet", "busi"): "missing"})
    r = client.post("/api/v1/predict", files={"image": ("x.png", png_bytes(), "image/png")},
                    data={"modele": "unet", "dataset": "busi"})
    assert r.status_code == 503


def test_health_and_list(client):
    assert client.get("/health").json()["modeles_charges"] == 1
    assert client.get("/api/v1/models").json() == {"modeles": [{"modele": "unet", "dataset": "busi"}]}
    assert client.get("/metrics").status_code == 200
    assert client.get("/docs").status_code == 200


@pytest.mark.integration
def test_all_real_weights_and_predictions(monkeypatch):
    from pathlib import Path
    monkeypatch.setattr(main, "MODEL_DIR", Path(__file__).resolve().parents[3] / "poids_v2_fp16")
    monkeypatch.setattr(main, "device", __import__("torch").device("cpu"))
    monkeypatch.setattr(main, "models", {})
    monkeypatch.setattr(main, "model_errors", {})
    monkeypatch.setattr(main, "register_consul", lambda: None)
    main.load_models()
    assert len(main.models) == 6, main.model_errors
    monkeypatch.setattr(main, "load_models", lambda: None)
    with TestClient(main.app) as c:
        for name, dataset in main.models:
            response = c.post("/api/v1/predict", files={"image": ("synthetic.png", png_bytes(), "image/png")},
                              data={"modele": name, "dataset": dataset})
            assert response.status_code == 200, response.text
            body = response.json()
            decoded = base64.b64decode(body["masque_png"], validate=True)
            mask = cv2.imdecode(np.frombuffer(decoded, np.uint8), cv2.IMREAD_GRAYSCALE)
            assert mask.shape == (32, 48)
            assert set(np.unique(mask)) <= {0, 255}
            assert body["surface_px"] == int((mask > 0).sum())
