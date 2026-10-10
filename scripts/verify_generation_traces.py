#!/usr/bin/env python3
"""Validate v2 diagnostic links and count actual model attempts, not answer correctness."""
import argparse
import json
from pathlib import Path


def verify(directory):
    records = {}
    for path in sorted(directory.glob('*.json')):
        trace = json.loads(path.read_text(encoding='utf-8'))
        if trace.get('schema_version') != 2:
            raise ValueError(f'{path.name}: requires schema_version=2; legacy traces cannot be linked by ID')
        trace_id = trace['trace_id']
        if path.name != trace_id + '.json' or trace_id in records:
            raise ValueError(f'{path.name}: invalid filename or duplicate trace ID')
        records[trace_id] = trace
    if not records:
        raise ValueError('No diagnostic records found')
    linked_children = set()
    model_calls = 0
    roots = 0
    for trace_id, trace in records.items():
        parent = trace['parent_trace_id']
        if parent is None:
            roots += 1
            if trace['root_trace_id'] != trace_id or trace['case_index'] != 0:
                raise ValueError(f'{trace_id}: invalid root')
        elif parent not in records or trace['root_trace_id'] != records[parent]['root_trace_id']:
            raise ValueError(f'{trace_id}: missing or mismatched parent')
        if trace['record_type'] == 'generation':
            attempts = trace['attempts']
            if not attempts or [a['attempt_index'] for a in attempts] != list(range(1, len(attempts) + 1)):
                raise ValueError(f'{trace_id}: invalid attempt order')
            model_calls += len(attempts)
        elif trace['record_type'] == 'comparison':
            if parent is not None or len(trace['attempts']) < 2:
                raise ValueError(f'{trace_id}: invalid comparison root')
            for index, item in enumerate(trace['attempts'], 1):
                child_id = item['child_trace_id']
                child = records.get(child_id)
                if child is None or child_id in linked_children:
                    raise ValueError(f'{trace_id}: missing or reused child')
                if (child['parent_trace_id'] != trace_id or child['case_index'] != index
                        or item['case_index'] != index or child['record_type'] != 'generation'
                        or child['question'] != item['subquestion']
                        or child['final_answer'] != item['answer']
                        or child['candidates'] != trace['candidates']):
                    raise ValueError(f'{child_id}: inconsistent child metadata, answer or shared evidence')
                linked_children.add(child_id)
        else:
            raise ValueError(f'{trace_id}: unknown record type')
    if linked_children != {i for i, t in records.items() if t['parent_trace_id'] is not None}:
        raise ValueError('Orphaned child records')
    return {'schema_version': 2, 'records': len(records), 'requests': roots,
            'linked_children': len(linked_children), 'model_calls': model_calls,
            'meaning': 'Record consistency only; not answer correctness or formal accuracy'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(verify(args.directory), ensure_ascii=False, indent=2))
    except (ValueError, KeyError, OSError, json.JSONDecodeError) as error:
        parser.exit(1, f'Trace validation failed: {error}\n')


if __name__ == '__main__':
    main()
