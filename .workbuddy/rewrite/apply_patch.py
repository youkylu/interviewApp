# -*- coding: utf-8 -*-
"""Usage: python3 apply_patch.py <seed_file.json> <patch_module.py>
Patch module must define PATCH = { 'key': ('title_keyword', 'answer'), ... }
title_keyword is asserted (case-insensitive) against the question title before applying.
"""
import json, sys, importlib.util

seed_path, patch_path = sys.argv[1], sys.argv[2]
spec = importlib.util.spec_from_file_location('patchmod', patch_path)
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
PATCH = mod.PATCH

data = json.load(open(seed_path, encoding='utf-8'))
by_key = {q['key']: q for q in data}

errors = []
for k, (kw, ans) in PATCH.items():
    if k not in by_key:
        errors.append(f'{k}: key not found')
        continue
    if kw.lower() not in by_key[k]['title'].lower():
        errors.append(f'{k}: title mismatch, expect keyword [{kw}], actual [{by_key[k]["title"]}]')

if errors:
    print('校验失败，未写入：')
    print('\n'.join(errors))
    sys.exit(1)

for k, (_, ans) in PATCH.items():
    by_key[k]['answer'] = ans.strip()

json.dump(data, open(seed_path, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
open(seed_path, 'a', encoding='utf-8').write('\n')
avg = sum(len(q['answer']) for q in data) // len(data)
print(f'OK: 应用 {len(PATCH)} 条到 {seed_path}, 平均答案 {avg} 字')
