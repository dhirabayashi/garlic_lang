"""Check the links between the Markdown files of the specification.

Every link to another file of docs/spec/ must name an existing file, and every
link with #anchor must name an existing heading. Run it from docs/:
python3 spec/tools/check_links.py
"""
import glob, os, re, sys

def anchors(path):
    text = re.sub(r'```.*?```', '', open(path, encoding='utf-8').read(), flags=re.S)
    return {re.sub(r'[^\w\- ]', '', h.lower()).replace(' ', '-') for h in re.findall(r'^#+ (.*)$', text, re.M)}

files = sorted(glob.glob('spec/**/*.md', recursive=True))
cache = {os.path.normpath(f): anchors(f) for f in files}
bad = 0
for f in files:
    text = re.sub(r'```.*?```', '', open(f, encoding='utf-8').read(), flags=re.S)
    for target, anchor in re.findall(r'\]\(([^)#:]*\.md)?(?:#([^)]+))?\)', text):
        path = os.path.normpath(os.path.join(os.path.dirname(f), target)) if target else os.path.normpath(f)
        if not path.startswith('spec') and target:
            continue
        if path not in cache:
            if os.path.exists(path):
                continue
            print('BAD FILE', f, target); bad += 1
        elif anchor and anchor not in cache[path]:
            print('BAD ANCHOR', f, target, anchor); bad += 1
print('checked', len(files), 'files')
sys.exit(1 if bad else 0)
