import json
import logging
from elasticsearch import Elasticsearch, helpers
from transformers import AutoTokenizer, AutoModel
import torch
from elasticsearch.helpers import BulkIndexError

# 配置日志
LOG_FILE = "es_to_vector.log"

def setup_logging():
    # 创建logger
    logger = logging.getLogger(__name__)
    logger.setLevel(logging.INFO)
    
    # 创建文件处理器
    file_handler = logging.FileHandler(LOG_FILE, encoding='utf-8')
    file_handler.setLevel(logging.INFO)
    
    # 创建控制台处理器
    console_handler = logging.StreamHandler()
    console_handler.setLevel(logging.INFO)
    
    # 创建日志格式
    formatter = logging.Formatter('%(asctime)s - %(levelname)s - %(message)s')
    file_handler.setFormatter(formatter)
    console_handler.setFormatter(formatter)
    
    # 添加处理器
    logger.addHandler(file_handler)
    logger.addHandler(console_handler)
    
    return logger

# ES连接配置
OLD_ES_HOST = "http://172.16.0.11:9200/"
NEW_ES_HOST = "http://172.16.0.11:14617/"
OLD_INDEX = "search_extracttitle_extracttitle_index"
NEW_INDEX = "search_extracttitle_extracttitle_embeddings_index_whrite"
MODEL_PATH = "/root/.cache/modelscope/hub/models/BAAI/bge-m3"
DEVICE = "cuda:1"
SCROLL_SIZE = 1000
BATCH_SIZE = 64
FAILED_LOG_FILE = "failed_docs_newindex.log"

# 创建两个ES连接
old_es = Elasticsearch(OLD_ES_HOST)
new_es = Elasticsearch(NEW_ES_HOST)

tokenizer = AutoTokenizer.from_pretrained(MODEL_PATH)
model = AutoModel.from_pretrained(MODEL_PATH).to(DEVICE)
model.eval()

# 初始化日志
logger = setup_logging()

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

def get_embeddings(texts, batch_size=BATCH_SIZE):
    vectors = []
    for i in range(0, len(texts), batch_size):
        batch = texts[i:i + batch_size]
        inputs = tokenizer(batch, padding=True, truncation=True, return_tensors="pt").to(DEVICE)
        with torch.no_grad():
            outputs = model(**inputs)
            emb = outputs.last_hidden_state.mean(dim=1).cpu().tolist()
            vectors.extend(emb)
    return vectors

def process_and_write():
    # 这里从旧ES获取所有字段（除了text_embedding）都拉出来完整同步
    # 注意如果你的文档字段非常多，这里可以拉 _source: True，表示取全部字段
    page = old_es.search(
        index=OLD_INDEX,
        scroll='5m',
        size=SCROLL_SIZE,
        body={
            "_source": True,  # 取所有字段
            "query": {"match_all": {}}
        }
    )
    sid = page['_scroll_id']
    scroll_size_returned = len(page['hits']['hits'])
    total = 0

    with open(FAILED_LOG_FILE, "w", encoding="utf-8") as f_log:
        while scroll_size_returned > 0:
            hits = page['hits']['hits']

            # 拼接文本，做向量推理
            texts = [build_text(hit["_source"]) for hit in hits]
            vectors = get_embeddings(texts)

            actions = []
            processed_ids = []
            for hit, vector in zip(hits, vectors):
                # 复制旧文档的所有字段
                new_doc = dict(hit["_source"])

                # 新增或覆盖向量字段
                new_doc["text_embedding"] = {"predicted_value": vector}

                actions.append({
                    "_op_type": "index",
                    "_index": NEW_INDEX,
                    "_id": hit["_id"],
                    "_source": new_doc
                })
                processed_ids.append(new_doc.get("a001", ""))

            try:
                success, errors = helpers.bulk(new_es, actions, raise_on_error=False, stats_only=False)
                total += success
                logger.info(f"成功写入: {success}, 失败: {len(errors)}, 累计写入: {total}")

                # 只记录失败文档的a001
                if errors:
                    logger.warning("部分失败详情（前 5 条）：")
                    failed_a001_list = []
                    for e in errors[:5]:
                        action, result = list(e.items())[0]
                        doc_id = result.get('_id', 'unknown')
                        status = result.get('status')
                        error = result.get('error', {})
                        reason = error.get('reason', 'no reason provided')
                        logger.warning(f"文档ID: {doc_id}, 状态码: {status}, 错误原因: {reason}")
                        f_log.write(f"文档ID: {doc_id}, 状态码: {status}, 错误原因: {reason}\n")
                        
                        # 记录失败文档的a001
                        failed_a001 = hit['_source'].get("a001", "unknown")
                        failed_a001_list.append(failed_a001)
                        logger.warning(f"失败文档a001标识: {failed_a001}")
                        
                    # 记录所有失败的a001到主日志
                    logger.warning(f"本批次失败的a001列表: {failed_a001_list}")

            except BulkIndexError as e:
                logger.error(f"批量写入异常，总共失败 {len(e.errors)} 条。")
                failed_a001_list = []
                for err in e.errors[:5]:
                    action, result = list(err.items())[0]
                    doc_id = result.get('_id', 'unknown')
                    status = result.get('status')
                    error = result.get('error', {})
                    reason = error.get('reason', 'no reason provided')
                    logger.error(f"文档ID: {doc_id}, 状态码: {status}, 错误原因: {reason}")
                    f_log.write(f"文档ID: {doc_id}, 状态码: {status}, 错误原因: {reason}\n")

                    # 记录失败的a001
                    failed_a001 = result.get('_source', {}).get('a001', 'unknown')
                    failed_a001_list.append(failed_a001)
                    logger.error(f"失败文档a001标识: {failed_a001}")

                # 记录所有失败的a001
                logger.error(f"本批次失败的a001列表: {failed_a001_list}")

            except BulkIndexError as e:
                logger.error(f"批量写入异常，总共失败 {len(e.errors)} 条。")
                for err in e.errors[:5]:
                    action, result = list(err.items())[0]
                    doc_id = result.get('_id', 'unknown')
                    status = result.get('status')
                    error = result.get('error', {})
                    reason = error.get('reason', 'no reason provided')
                    logger.error(f"文档ID: {doc_id}, 状态码: {status}, 错误原因: {reason}")
                    f_log.write(f"文档ID: {doc_id}, 状态码: {status}, 错误原因: {reason}\n")
                    # 记录失败的a001
                    failed_a001 = new_doc.get("a001", "unknown")
                    logger.error(f"失败文档a001标识: {failed_a001}")

            page = old_es.scroll(scroll_id=sid, scroll='5m')
            sid = page['_scroll_id']
            scroll_size_returned = len(page['hits']['hits'])

        old_es.clear_scroll(scroll_id=sid)
        print(f"完成，总写入文档数: {total}")
        print(f"失败日志写入文件: {FAILED_LOG_FILE}")

if __name__ == "__main__":
    process_and_write()

