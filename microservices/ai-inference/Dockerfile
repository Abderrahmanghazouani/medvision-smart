FROM python:3.11-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 MODEL_DIR=/models PORT=8000
WORKDIR /app
COPY microservices/ai-inference/requirements.txt ./requirements.txt
RUN pip install --no-cache-dir -r requirements.txt
COPY deep-learning/models.py /workspace/deep-learning/models.py
COPY microservices/ai-inference/app ./app
ENV PYTHONPATH=/workspace MODEL_FACTORY_DIR=/workspace/deep-learning
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=5s --retries=5 CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=3)"
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
