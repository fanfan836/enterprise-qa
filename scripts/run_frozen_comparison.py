#!/usr/bin/env python3
"""Run the frozen A-D comparison, retaining failures and restoring original indexes."""
import hashlib
import json
import os
import socket
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

from import_corpus_batch import LocalApi, write_json

ROOT = Path(__file__).resolve().parents[1]
ARCHIVE = ROOT / 'docs /实验留证/正式对比_20261010'
DATASET = ROOT / 'docs /实验留证/独立题集正式冻结_20261010.json'
JAR = ROOT / 'backend/target/enterprise-qa-backend-0.1.0-SNAPSHOT.jar'
BASE = 'http://127.0.0.1:8081'
GROUPS = [('A_FIXED_BM25', 'fixed', 'BM25'), ('B_FIXED_VECTOR', 'fixed', 'VECTOR'),
          ('C_FIXED_HYBRID', 'fixed', 'HYBRID'), ('D_POLICY_HYBRID', 'policy', 'HYBRID')]


def now():
    return datetime.now(timezone.utc).isoformat()


def start(mode, directory):
    env = os.environ.copy()
    for line in (ROOT / '.env').read_text().splitlines():
        if line.strip() and not line.lstrip().startswith('#') and '=' in line:
            key, value = line.split('=', 1)
            env[key.strip()] = value.strip().strip('"').strip("'")
    for key in ('TABLE_DIVERSITY', 'CONDITION_QUERY_EXPANSION', 'CONDITION_EVIDENCE_ANCHOR',
                'CONDITION_ANSWER_FOCUS', 'DOCUMENT_INTENT_SCOPE', 'APPROVAL_ANSWER_FOCUS',
                'APPROVAL_THRESHOLD_CHECK', 'APPROVAL_CASE_DECOMPOSITION', 'APPROVAL_CONDITION_CHECK'):
        env['APP_RAG_' + key + '_ENABLED'] = 'false'
    env.update(SERVER_PORT='8081', APP_RAG_RETRIEVAL_MODE=mode,
               APP_STORAGE_BASE_DIR=str(ROOT / 'backend/data'),
               APP_RAG_GENERATION_TRACE_DIRECTORY=str(directory / 'raw-traces'),
               APP_RAG_TOP_K='5', APP_RAG_MAX_DISTANCE='0.75', APP_RAG_RRF_K='60',
               APP_RAG_CANDIDATE_MULTIPLIER='3', OLLAMA_CHAT_MODEL='qwen3:4b',
               OLLAMA_EMBEDDING_MODEL='qwen3-embedding:0.6b', OLLAMA_CHAT_JSON_NUM_PREDICT='192',
               OLLAMA_CHAT_NUM_PREDICT='384', OLLAMA_CHAT_TEMPERATURE='0.2',
               OLLAMA_CHAT_THINK_ENABLED='false')
    directory.mkdir(parents=True, exist_ok=True)
    java_home = subprocess.check_output(['/usr/libexec/java_home'], text=True).strip()
    log = (directory / 'service.log').open('ab')
    proc = subprocess.Popen([java_home + '/bin/java', '-jar', str(JAR)], cwd=ROOT / 'backend',
                            env=env, stdout=log, stderr=subprocess.STDOUT)
    log.close()
    api = LocalApi(BASE)
    for _ in range(120):
        if proc.poll() is not None:
            raise RuntimeError('Research service exited; inspect service.log')
        try:
            api.call('GET', '/api/health', timeout=2)
            api.call('POST', '/api/auth/login', {'username': 'admin', 'password': 'admin123'})
            return proc, api
        except Exception:
            time.sleep(0.5)
    stop(proc)
    raise RuntimeError('Research service startup timed out')


def stop(proc):
    if proc and proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=20)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()


def run_batch(path, directory, traces, repeats):
    subprocess.run([sys.executable, str(ROOT / 'scripts/run_research_batch.py'), str(path),
                    '--base-url', BASE, '--output', str(directory), '--trace-directory', str(traces),
                    '--repeats', str(repeats)], cwd=ROOT, check=True)


def main():
    with socket.socket() as sock:
        if sock.connect_ex(('127.0.0.1', 8081)) == 0:
            raise RuntimeError('Research port 8081 is already occupied')
    ARCHIVE.mkdir(exist_ok=False)
    dataset = json.loads(DATASET.read_text())
    baseline = json.loads((ROOT / 'docs /实验留证/正式方法预检_20261010/运行前索引快照.json').read_text())
    manifest = json.loads((ROOT / 'docs /实验留证/正式实验冻结清单_20261010.json').read_text())
    if hashlib.sha256(DATASET.read_bytes()).hexdigest() != manifest['dataset']['sha256']:
        raise ValueError('Frozen dataset hash differs from the approved manifest')
    progress = {'status': 'smoke_running', 'started_at': now(), 'completed_groups': []}
    write_json(ARCHIVE / 'progress.json', progress)
    proc = None
    try:
        # Only exposed development questions are used to validate every configuration.
        dev = json.loads((ROOT / 'docs /实验留证/单企业开发回归题_20261010.json').read_text())
        dev['questions'] = dev['questions'][:1]
        smoke_path = ARCHIVE / 'smoke-dataset.json'
        write_json(smoke_path, dev)
        group_sources = {}
        for gid, chunking, mode in GROUPS:
            directory = ARCHIVE / 'smoke' / gid
            proc, api = start(mode, directory)
            docs = []
            for source in dataset['documents']:
                detail = api.call('GET', '/api/documents/' + source['document_id'])
                if detail['fileHash'] != source['file_sha256']:
                    raise ValueError('Source document changed')
                if detail['chunkingMode'] != chunking:
                    api.call('POST', '/api/documents/' + source['document_id'] + '/index?chunkingMode=' + chunking)
                docs.append(api.call('GET', '/api/documents/' + source['document_id']))
            group_sources[gid] = docs
            run_batch(smoke_path, directory / 'output', directory / 'raw-traces', 1)
            traces = list((directory / 'output/diagnostics').glob('*.json'))
            if not traces:
                raise ValueError('Smoke test did not exercise model diagnostics')
            trace = json.loads(traces[0].read_text())
            if trace['configured_retrieval']['mode'] != mode or any(trace['research_flags'].values()):
                raise ValueError('Runtime research settings differ from the selected method')
            stop(proc); proc = None
        write_json(ARCHIVE / 'group-source-versions.json', group_sources)
        manifest['status'] = 'method_and_dataset_frozen'
        manifest['groups'] = [dict(id=g, chunking=c, retrieval=m, research_flags='all_false')
                              for g, c, m in GROUPS]
        manifest['method_decisions'] = {'guard_groups': 'development_only_no_eligible_independent_coverage',
                                      'cross_page_questions': 0, 'table_specific_evaluation': 'not_in_core_80'}
        manifest['parameters'].update(generation={'temperature': 0.2, 'num_predict': 192,
                                                  'think_option': False, 'seed': 'not_set'},
                                      hardware={key: subprocess.check_output(['sysctl', '-n', key], text=True).strip()
                                                for key in ['hw.model', 'hw.memsize', 'hw.ncpu']})
        manifest['model_tags'] = LocalApi('http://127.0.0.1:11434').call('GET', '/api/tags')
        manifest['method_frozen_at'] = now()
        manifest['jar_sha256'] = hashlib.sha256(JAR.read_bytes()).hexdigest()
        manifest['group_order'] = [g for g, _, _ in GROUPS]
        manifest['order_limitation'] = 'Groups run sequentially A-D; latency is descriptive, not a causal speed claim'
        write_json(ARCHIVE / 'frozen-method.json', manifest)
        progress['status'] = 'formal_running'
        write_json(ARCHIVE / 'progress.json', progress)
        for gid, chunking, mode in GROUPS:
            progress['current_group'] = gid
            write_json(ARCHIVE / 'progress.json', progress)
            directory = ARCHIVE / gid
            proc, api = start(mode, directory)
            for source in dataset['documents']:
                detail = api.call('GET', '/api/documents/' + source['document_id'])
                if detail['chunkingMode'] != chunking:
                    api.call('POST', '/api/documents/' + source['document_id'] + '/index?chunkingMode=' + chunking)
                actual = api.call('GET', '/api/documents/' + source['document_id'])
                expected = next(d for d in group_sources[gid] if d['id'] == source['document_id'])
                if actual['indexVersionKey'] != expected['indexVersionKey']:
                    raise ValueError('Index differs from the frozen smoke snapshot')
            # Exposed warmup request is kept separate from formal outputs.
            run_batch(smoke_path, directory / 'warmup', directory / 'raw-traces', 1)
            run_batch(DATASET, directory / 'output', directory / 'raw-traces', 3)
            stop(proc); proc = None
            progress['completed_groups'].append(gid)
            write_json(ARCHIVE / 'progress.json', progress)
        progress['status'] = 'completed_pending_manual_scoring'
    except Exception as error:
        progress.update(status='failed_retained', error=str(error))
        raise
    finally:
        stop(proc)
        try:
            normal = LocalApi('http://127.0.0.1:8080')
            normal.call('POST', '/api/auth/login', {'username': 'admin', 'password': 'admin123'})
            restored = []
            for before in baseline:
                doc = before['document']
                normal.call('POST', '/api/documents/' + doc['id'] + '/index?chunkingMode=' + doc['chunkingMode'])
                after = normal.call('GET', '/api/documents/' + doc['id'])
                if after['indexVersionKey'] != doc['indexVersionKey'] or after['fileHash'] != doc['fileHash']:
                    raise ValueError('Restored index differs from baseline')
                restored.append(after)
            write_json(ARCHIVE / 'restored-indexes.json', restored)
            progress['restoration'] = 'verified'
        except Exception as error:
            progress['restoration'] = 'failed: ' + str(error)
        progress['finished_at'] = now()
        write_json(ARCHIVE / 'progress.json', progress)


if __name__ == '__main__':
    main()
