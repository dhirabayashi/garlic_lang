"""Check that docs/spec/terms.md lists every defined term of the specification.

A term is defined where it appears in italics (*term*) outside code. Each row of
terms.md names the sections where the term is italicized. The script reports
terms that are defined but not listed, listed but not defined, and listed with
different sections. Run it from docs/: python3 spec/tools/check_terms.py
"""
import glob, re, sys

def defined():
    found = {}
    for f in sorted(glob.glob('spec/[0-9]*.md')):
        sec, block = '', False
        for line in open(f, encoding='utf-8'):
            if line.startswith('```'):
                block = not block
                continue
            if block:
                continue
            m = re.match(r'^#+ (\d+(?:\.\d+)*) ', line)
            if m:
                sec = m.group(1)
                continue
            t = re.sub(r'`[^`]*`', lambda m: 'C' * len(m.group(0)) if '*' in m.group(0) else m.group(0), line)
            t = re.sub(r'\*\*[^*]+\*\*', lambda m: ' ' * len(m.group(0)), t)
            for m in re.finditer(r'(?<![*\w])\*([^*\s][^*]*?)\*(?![*\w])', t):
                found.setdefault(line[m.start(1):m.end(1)].lower(), set()).add(sec)
    return found

def listed():
    rows = {}
    for line in open('spec/terms.md', encoding='utf-8'):
        m = re.match(r'^\| (.+?) \| (.+?) \|', line)
        if not m or m.group(1) in ('Term', '---'):
            continue
        rows[m.group(1).lower()] = set(re.findall(r'\[(\d+(?:\.\d+)*)\]', m.group(2)))
    return rows

d, l = defined(), listed()
bad = 0
for t in sorted(d.keys() - l.keys()):
    print('NOT LISTED', t, sorted(d[t])); bad += 1
for t in sorted(l.keys() - d.keys()):
    print('NOT DEFINED', t); bad += 1
for t in sorted(d.keys() & l.keys()):
    if d[t] != l[t]:
        print('SECTIONS DIFFER', t, 'spec:', sorted(d[t]), 'terms.md:', sorted(l[t])); bad += 1
print('checked', len(d), 'terms')
sys.exit(1 if bad else 0)
