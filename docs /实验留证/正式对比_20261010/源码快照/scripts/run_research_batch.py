#!/usr/bin/env python3
"""Run local single-enterprise checks with immutable outputs and explicit diagnostic links."""
import argparse
import hashlib
import json
import shutil
import subprocess
import time
from datetime import datetime, timezone
from pathlib import Path
from import_corpus_batch import LocalApi
from verify_generation_traces import verify

ROOT = Path(__file__).resolve().parents[1]


def validate_dataset(dataset):
    if dataset['kind'] not in {'development', 'frozen_independent'}:
        raise ValueError('Candidate questions must be reviewed and frozen before execution')
    questions = dataset['questions']
    ids = [q['id'] for q in questions]
    if not questions or len(ids) != len(set(ids)):
        raise ValueError('Questions must have unique IDs')
    allowed = {d['document_id'] for d in dataset['documents']}
    if any(q['document_id'] not in allowed for q in questions):
        raise ValueError('Every question must use a declared enterprise document')
    if dataset['kind'] == 'frozen_independent' and (
            not dataset.get('reviewed_by') or not dataset.get('frozen_at')
            or any(q.get('reference_review_status') != 'approved' for q in questions)):
        raise ValueError('Independent execution requires recorded review and freezing')


def write_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def archive_trace(response, trace_directory, destination):
    trace_id = response.get('generationTraceId')
    if not trace_id:
        if response['status'] == 'INSUFFICIENT_EVIDENCE':
            return {'model_calls': 0, 'trace': 'generation_skipped'}
        raise ValueError('Generated response has no trace ID; enable local diagnostics')
    # An ID is an opaque filename, never a path supplied by the response.
    import uuid
    uuid.UUID(trace_id)
    root_path = trace_directory / (trace_id + '.json')
    root = json.loads(root_path.read_text(encoding='utf-8'))
    if (root['trace_id'] != trace_id or root['root_trace_id'] != trace_id
            or root['parent_trace_id'] is not None or root['question'] != response['question']
            or root['final_answer'] != response['answer'] or root['candidates'] != response['candidates']):
        raise ValueError('Response and root diagnostic are inconsistent')
    files = [root_path]
    if root['record_type'] == 'comparison':
        for child in root['attempts']:
            child_id = child['child_trace_id']
            uuid.UUID(child_id)
            files.append(trace_directory / (child_id + '.json'))
    for path in files:
        target = destination / path.name
        if target.exists():
            raise ValueError('A diagnostic ID was reused across requests')
        shutil.copy2(path, target)
    return {'trace_id': trace_id, 'record_type': root['record_type'],
            'configured_retrieval': root.get('configured_retrieval'),
            'research_flags': root.get('research_flags'),
            'json_generation_settings': root.get('json_generation_settings')}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('dataset', type=Path)
    parser.add_argument('--output', required=True, type=Path)
    parser.add_argument('--trace-directory', required=True, type=Path)
    parser.add_argument('--repeats', type=int, default=1)
    parser.add_argument('--base-url', default='http://127.0.0.1:8080')
    args = parser.parse_args()
    dataset = json.loads(args.dataset.read_text(encoding='utf-8'))
    validate_dataset(dataset)
    if args.repeats < 1:
        raise ValueError('Repeats must be positive')
    api = LocalApi(args.base_url)
    api.call('POST', '/api/auth/login', {'username': 'admin', 'password': 'admin123'})
    documents = []
    allowed = set()
    for source in dataset['documents']:
        document = api.call('GET', '/api/documents/' + source['document_id'])
        if (document['fileHash'] != source['file_sha256']
                or document['knowledgeBaseId'] != dataset['knowledge_base_id']):
            raise ValueError('Source hash or enterprise scope changed')
        documents.append(document)
        allowed.add(document['id'])
    args.output.mkdir(parents=True, exist_ok=False)
    traces = args.output / 'diagnostics'
    traces.mkdir()
    code_files = list((ROOT / 'backend/src/main').rglob('*.java')) + [Path(__file__).resolve()]
    code_files += list((ROOT / 'backend/src/main/resources').rglob('*.json'))
    code_files += [ROOT / 'backend/src/main/resources/application.yml']
    manifest = {'started_at': datetime.now(timezone.utc).isoformat(), 'kind': dataset['kind'],
                'dataset_sha256': hashlib.sha256(args.dataset.read_bytes()).hexdigest(),
                'git_head': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
                'code_sha256': {str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest() for p in code_files},
                'documents': documents, 'top_k': dataset.get('top_k', 5), 'repeats': args.repeats,
                'review_status': 'pending_manual_scoring', 'index_consistency': 'pending'}
    write_json(args.output / 'manifest.json', manifest)
    results = []
    for repeat in range(1, args.repeats + 1):
        for question in dataset['questions']:
            started = time.monotonic()
            row = {'id': question['id'], 'repeat': repeat, 'question': question['question'],
                   'reference': question, 'manual_score': None, 'response': None, 'error': None}
            try:
                response = api.call('POST', '/api/documents/' + question['document_id'] + '/ask',
                                    {'question': question['question'], 'topK': manifest['top_k']})
                row['response'] = response
                if any(e.get('documentId') not in allowed for e in response['candidates'] + response['evidences']):
                    raise ValueError('Evidence outside the declared enterprise corpus')
                row['diagnostic'] = archive_trace(response, args.trace_directory, traces)
                history = api.call('GET', '/api/qa/sessions/' + response['sessionId']
                                   + '/messages/' + response['messageId'])
                if (history['answer'] != response['answer']
                        or history.get('generationTraceId') != response.get('generationTraceId')):
                    raise ValueError('Persisted history differs from response')
                row['history_verified'] = True
            except Exception as error:
                row['error'] = str(error)
            row['wall_seconds'] = round(time.monotonic() - started, 3)
            row['completed_at'] = datetime.now(timezone.utc).isoformat()
            # Ordinals are filenames; question IDs cannot escape the output directory.
            write_json(args.output / f'result-{len(results)+1:04d}.json', row)
            results.append(row)
            write_json(args.output / 'results.json', results)
            print(json.dumps({'id': row['id'], 'repeat': repeat, 'error': row['error']}, ensure_ascii=False), flush=True)
    for before in documents:
        after = api.call('GET', '/api/documents/' + before['id'])
        if after['indexVersionKey'] != before['indexVersionKey'] or after['fileHash'] != before['fileHash']:
            raise ValueError('Source index changed during the run; results are not a controlled comparison')
    manifest['index_consistency'] = 'verified'
    manifest['completed_at'] = datetime.now(timezone.utc).isoformat()
    manifest['error_count'] = sum(r['error'] is not None for r in results)
    manifest['trace_validation'] = verify(traces) if any(traces.glob('*.json')) else {'model_calls': 0}
    write_json(args.output / 'manifest.json', manifest)
    if manifest['error_count']:
        raise SystemExit('Run retained errors; inspect results before using it')


if __name__ == '__main__':
    main()
