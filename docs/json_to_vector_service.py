import torch
import numpy as np
from flask import Flask, request, jsonify
from transformers import AutoTokenizer, AutoModel

# ===============================
# 配置
# ===============================

MODEL_PATH = "/root/.cache/modelscope/hub/models/BAAI/bge-m3"
DEVICE = "cuda:1"
PORT = 14620
BATCH_SIZE = 64

app = Flask(__name__)

tokenizer = None
model = None


# ===============================
# 加载模型
# ===============================
def load_model():
    global tokenizer, model
    print("加载向量模型中...")

    tokenizer = AutoTokenizer.from_pretrained(MODEL_PATH)
    model = AutoModel.from_pretrained(MODEL_PATH).to(DEVICE)
    model.eval()

    print("模型加载完成")


# ===============================
# 文本构建逻辑（完全复用原脚本）
# ===============================
def build_text(src):

    parts = []

    def add_text(label, field):
        value = src.get(field)
        if value and str(value).strip():
            parts.append(f"{label}{value}")

    add_text("标准号：", "a100")
    add_text("英文题名：", "a302")
    add_text("标准状态：", "a000")
    add_text("发布日期：", "a101")
    add_text("实施日期：", "a205")
    add_text("中国标准分类：", "a825cn")
    add_text("国际标准分类：", "a826cn")
    add_text("中文题名：", "a298")
    add_text("适用范围：", "a330")
    add_text("发布单位：", "a104cn")
    add_text("起草人：", "personofdraft")
    add_text("起草单位：", "a209")

    return "；".join(parts)


# ===============================
# 向量生成（完全复用原逻辑）
# ===============================
def get_embeddings(texts):

    vectors = []

    for i in range(0, len(texts), BATCH_SIZE):

        batch = texts[i:i + BATCH_SIZE]

        inputs = tokenizer(
            batch,
            padding=True,
            truncation=True,
            return_tensors="pt"
        ).to(DEVICE)

        with torch.no_grad():
            outputs = model(**inputs)
            emb = outputs.last_hidden_state.mean(dim=1).cpu().numpy()

        vectors.extend(emb.tolist())

    return vectors


# ===============================
# 健康检查
# ===============================
@app.route("/health", methods=["GET"])
def health():
    return jsonify({
        "status": "ok",
        "model_loaded": model is not None
    })


# ===============================
# 单条JSON转向量
# ===============================
@app.route("/encode", methods=["POST"])
def encode():

    data = request.get_json()

    if not data:
        return jsonify({
            "success": False,
            "msg": "请求体不能为空"
        })

    text = build_text(data)

    vector = get_embeddings([text])[0]

    return jsonify({
        "success": True,
        "text": text,
        "vector": vector,
        "vector_length": len(vector)
    })


# ===============================
# 批量JSON转向量
# ===============================
@app.route("/batch_encode", methods=["POST"])
def batch_encode():

    data = request.get_json()

    if not data or "docs" not in data:
        return jsonify({
            "success": False,
            "msg": "缺少 docs 字段"
        })

    docs = data["docs"]

    texts = [build_text(doc) for doc in docs]

    vectors = get_embeddings(texts)

    results = []

    for doc, vector in zip(docs, vectors):

        results.append({
            "a001": doc.get("a001"),
            "vector": vector,
            "vector_length": len(vector)
        })

    return jsonify({
        "success": True,
        "results": results,
        "total": len(results)
    })


# ===============================
# 启动服务
# ===============================
if __name__ == "__main__":

    load_model()

    print(f"服务启动端口: {PORT}")

    app.run(
        host="0.0.0.0",
        port=PORT,
        threaded=True
    )