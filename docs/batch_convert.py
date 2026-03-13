import json
import logging
import time
import requests
from elasticsearch import Elasticsearch, helpers
from elasticsearch.helpers import BulkIndexError

# --- 配置日志 ---
LOG_FILE = "es_to_vector_client.log"

def setup_logging():
    logger = logging.getLogger(__name__)
    if logger.handlers:
        return logger
    logger.setLevel(logging.INFO)
    file_handler = logging.FileHandler(LOG_FILE, encoding='utf-8')
    file_handler.setLevel(logging.INFO)
    console_handler = logging.StreamHandler()
    console_handler.setLevel(logging.INFO)
    formatter = logging.Formatter('%(asctime)s - %(levelname)s - %(message)s')
    file_handler.setFormatter(formatter)
    console_handler.setFormatter(formatter)
    logger.addHandler(file_handler)
    logger.addHandler(console_handler)
    return logger

logger = setup_logging()

# --- ES连接配置 ---
OLD_ES_HOST = "http://172.16.0.11:9200/"
NEW_ES_HOST = "http://172.16.0.11:14617/"
OLD_INDEX = "search_extracttitle_extracttitle_index"
NEW_INDEX = "search_extracttitle_extracttitle_embeddings_index_whrite_test"

# API 配置
# 这里使用新的批量接口
VECTOR_API_URL = "http://127.0.0.1:14612/batch_convert"

SCROLL_SIZE = 1000      # ES滚动大小
API_BATCH_SIZE = 100    # 调用接口的批次大小 (建议100-500之间，避免HTTP请求体过大)
FAILED_LOG_FILE = "failed_docs_newindex.log"
ES_REQUEST_TIMEOUT = 120
ES_BULK_REQUEST_TIMEOUT = 300
ES_MAX_RETRIES = 3
ES_RETRY_BACKOFF_SECONDS = 5

# 创建ES连接
old_es = Elasticsearch(
    OLD_ES_HOST,
    request_timeout=ES_REQUEST_TIMEOUT,
    retry_on_timeout=True,
    max_retries=ES_MAX_RETRIES
)
new_es = Elasticsearch(
    NEW_ES_HOST,
    request_timeout=ES_REQUEST_TIMEOUT,
    retry_on_timeout=True,
    max_retries=ES_MAX_RETRIES
)


def run_with_retry(operation_name, fn, *args, **kwargs):
    """简单重试封装，避免瞬时网络抖动导致任务中断。"""
    for attempt in range(1, ES_MAX_RETRIES + 1):
        try:
            return fn(*args, **kwargs)
        except Exception as e:
            if attempt == ES_MAX_RETRIES:
                logger.error(f"{operation_name}失败，已重试{ES_MAX_RETRIES}次: {str(e)}")
                raise
            wait_seconds = ES_RETRY_BACKOFF_SECONDS * attempt
            logger.warning(
                f"{operation_name}第{attempt}次失败: {str(e)}，{wait_seconds}秒后重试..."
            )
            time.sleep(wait_seconds)

def get_vectors_batch_from_api(source_list):
    """
    调用批量接口获取向量
    :param source_list: _source 字典列表
    :return: 向量列表 或 None
    """
    try:
        payload = {"source_list": source_list}
        # 增加超时时间，因为批处理可能耗时较长
        response = requests.post(VECTOR_API_URL, json=payload, timeout=300)

        if response.status_code == 200:
            result = response.json()
            return result.get("vectors")
        else:
            logger.error(f"API调用失败，状态码: {response.status_code}, 返回: {response.text}")
            return None
    except Exception as e:
        logger.error(f"API调用异常: {str(e)}")
        return None

def process_and_write():
    # 从旧ES获取数据
    sid = None
    total_written = 0
    try:
        page = run_with_retry(
            "初始化ES搜索",
            old_es.search,
            index=OLD_INDEX,
            scroll='5m',
            request_timeout=ES_REQUEST_TIMEOUT,
            body={
                "size": SCROLL_SIZE,
                "_source": True,
                "query": {"match_all": {}}
            }
        )
        sid = page['_scroll_id']
        scroll_size_returned = len(page['hits']['hits'])

        with open(FAILED_LOG_FILE, "w", encoding="utf-8") as f_log:
            while scroll_size_returned > 0:
                hits = page['hits']['hits']

                # 1. 提取当前滚动页的所有 source 数据
                # 注意：如果 SCROLL_SIZE 很大(如1000)，建议分小块调用API，避免单次HTTP请求过大
                # 这里演示将 hits 分块处理

                all_actions = []

                # 将 hits 分成小批次调用接口 (例如每次发100条)
                for i in range(0, len(hits), API_BATCH_SIZE):
                    chunk_hits = hits[i : i + API_BATCH_SIZE]
                    chunk_sources = [hit["_source"] for hit in chunk_hits]

                    # 2. 调用批量接口
                    vectors = get_vectors_batch_from_api(chunk_sources)

                    if vectors is None:
                        logger.error(f"获取向量失败，跳过本批次 {len(chunk_hits)} 条数据")
                        # 记录失败日志
                        for h in chunk_hits:
                            f_log.write(f"文档ID: {h['_id']}, 获取向量失败 (API Error)\n")
                        continue

                    if len(vectors) != len(chunk_hits):
                        logger.error(
                            f"向量数量不匹配，期望 {len(chunk_hits)}，实际 {len(vectors)}，跳过本批次"
                        )
                        for h in chunk_hits:
                            f_log.write(
                                f"文档ID: {h['_id']}, 获取向量失败 (Count Mismatch)\n"
                            )
                        continue

                    # 3. 组装写入数据
                    for hit, vector in zip(chunk_hits, vectors):
                        new_doc = dict(hit["_source"])
                        new_doc["text_embedding"] = {"predicted_value": vector}

                        all_actions.append({
                            "_op_type": "index",
                            "_index": NEW_INDEX,
                            "_id": hit["_id"],
                            "_source": new_doc
                        })

                # 4. 批量写入新ES
                if not all_actions:
                    logger.info("本批次无有效数据写入。")
                else:
                    try:
                        success, errors = run_with_retry(
                            "批量写入新ES",
                            helpers.bulk,
                            new_es,
                            all_actions,
                            raise_on_error=False,
                            stats_only=False,
                            request_timeout=ES_BULK_REQUEST_TIMEOUT
                        )
                        total_written += success
                        logger.info(f"成功写入: {success}, 失败: {len(errors)}, 累计写入: {total_written}")

                        if errors:
                            for e in errors[:5]:
                                action, result = list(e.items())[0]
                                doc_id = result.get('_id', 'unknown')
                                reason = result.get('error', {}).get('reason', 'unknown')
                                logger.warning(f"写入失败 - 文档ID: {doc_id}, 原因: {reason}")
                                f_log.write(f"文档ID: {doc_id}, 写入失败, 原因: {reason}\n")

                    except BulkIndexError as e:
                        logger.error(f"批量写入异常: {str(e)}")
                    except Exception as e:
                        logger.error(f"批量写入异常: {str(e)}")

                # 滚动获取下一页
                page = run_with_retry(
                    "ES滚动查询",
                    old_es.scroll,
                    scroll_id=sid,
                    scroll='5m',
                    request_timeout=ES_REQUEST_TIMEOUT
                )
                sid = page['_scroll_id']
                scroll_size_returned = len(page['hits']['hits'])

        print(f"完成，总写入文档数: {total_written}")
    finally:
        if sid:
            try:
                old_es.clear_scroll(scroll_id=sid, request_timeout=ES_REQUEST_TIMEOUT)
            except Exception as e:
                logger.warning(f"清理scroll失败: {str(e)}")

if __name__ == "__main__":
    process_and_write()
