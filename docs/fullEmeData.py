import json
import logging
from flask import Flask, request, jsonify
from transformers import AutoTokenizer, AutoModel
import torch

# --- 配置部分 ---
MODEL_PATH = "/root/.cache/modelscope/hub/models/BAAI/bge-m3"
DEVICE = "cuda:1"

# 日志配置
def setup_logging():
    logger = logging.getLogger(__name__)
    logger.setLevel(logging.INFO)
    console_handler = logging.StreamHandler()
    console_handler.setLevel(logging.INFO)
    formatter = logging.Formatter('%(asctime)s - %(levelname)s - %(message)s')
    console_handler.setFormatter(formatter)
    logger.addHandler(console_handler)
    return logger

logger = setup_logging()

# --- 模型加载 ---
logger.info(f"正在加载模型: {MODEL_PATH} ...")
tokenizer = AutoTokenizer.from_pretrained(MODEL_PATH)
model = AutoModel.from_pretrained(MODEL_PATH).to(DEVICE)
model.eval()
logger.info("模型加载完成。")

# --- 核心逻辑 (保留不变) ---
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

def get_embeddings(texts, batch_size=64):
    vectors = []
    for i in range(0, len(texts), batch_size):
        batch = texts[i:i + batch_size]
        inputs = tokenizer(batch, padding=True, truncation=True, return_tensors="pt").to(DEVICE)
        with torch.no_grad():
            outputs = model(**inputs)
            emb = outputs.last_hidden_state.mean(dim=1).cpu().tolist()
            vectors.extend(emb)
    return vectors

# --- Flask API ---
app = Flask(__name__)

@app.route('/convert_to_vector', methods=['POST'])
def convert_single():
    """单条转换接口 (保留兼容)"""
    try:
        req_data = request.get_json()
        src = req_data['source_data']
        text = build_text(src)
        vectors = get_embeddings([text])
        return jsonify({"text": text, "vector": vectors[0]})
    except Exception as e:
        return jsonify({"error": str(e)}), 500

@app.route('/batch_convert', methods=['POST'])
def batch_convert():
    """
    批量转换接口 (新增)
    接收格式: {"source_list": [doc1, doc2, ...]}
    返回格式: {"vectors": [[vec1], [vec2], ...]}
    """
    try:
        req_data = request.get_json()
        source_list = req_data.get('source_list', [])

        if not source_list:
            return jsonify({"vectors": []})

        # 1. 批量构建文本
        texts = [build_text(src) for src in source_list]

        # 2. 批量生成向量 (利用原有的批量推理逻辑)
        vectors = get_embeddings(texts)

        return jsonify({"vectors": vectors})

    except Exception as e:
        logger.error(f"批量处理异常: {str(e)}")
        return jsonify({"error": str(e)}), 500

if __name__ == '__main__':
    app.run(host='0.0.0.0', port=14612, debug=False)
