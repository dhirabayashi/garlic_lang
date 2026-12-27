"""Check the format of the case files in docs/spec/cases/ (see cases/README.md).

For each case (a level-3 heading), the script checks that:
- the name is lowercase words joined by hyphens, and unique in its file
- the first line after the heading begins with "Section: [" and links to the chapter
- the case has exactly one code block marked kotlin, and otherwise only blocks
  marked java, each beginning with "// file: "
- the java blocks before the kotlin block have none of the comments below
- a case with java blocks after the kotlin block has no "fun main", and
  "// error" in at most one java block, and then no "// prints:" or "// panics"
- a block with "// error" has no "// prints:" and no "// panics"
- "// prints:" appears only in a block with a main function or tests, and is written exactly so
- "// fails" appears only on the first line of a test, in a block without a main function
  and without "// error". "// panics" does not appear in such a block with tests
- a block has at most one "// panics"

If a file has the section "## Rules covered", the script also checks that its
table lists every case of the file at least once, that it names no other case,
and that a row without cases says why ("not checked: ...").

Run it from docs/: python3 spec/tools/check_cases.py
"""
import glob, os, re, sys

bad = 0

def report(f, name, msg):
    global bad
    print(f'{f}: {name}: {msg}')
    bad += 1

def check_rules(f, names, table):
    listed = set()
    for line in table:
        m = re.match(r'^\|\s*(.+?)\s*\|\s*(.*?)\s*\|$', line)
        if not m or m.group(1) in ('Rule', '---'):
            continue
        cases = re.findall(r'`([a-z0-9-]+)`', m.group(2))
        if not cases and not m.group(2).startswith('not checked: '):
            report(f, m.group(1), 'a rule without cases must say "not checked: ..."')
        for c in cases:
            if c not in names:
                report(f, c, 'listed in "Rules covered", but there is no such case')
            listed.add(c)
    for n in names:
        if n not in listed:
            report(f, n, 'not listed in "Rules covered"')

def check_file(f):
    chapter = os.path.basename(f)[:2].lstrip('0')
    lines = open(f, encoding='utf-8').read().split('\n')
    cases, cur, rules, in_rules = [], None, [], False
    for line in lines:
        if line.startswith('## '):
            in_rules = line == '## Rules covered'
            cur = None
            continue
        if in_rules:
            rules.append(line)
        elif line.startswith('### '):
            cur = [line[4:].strip(), []]
            cases.append(cur)
        elif cur is not None:
            cur[1].append(line)
    names = []
    for name, body in cases:
        if not re.fullmatch(r'[a-z0-9]+(-[a-z0-9]+)*', name):
            report(f, name, 'the name must be lowercase words joined by hyphens')
        if name in names:
            report(f, name, 'duplicate name')
        names.append(name)
        text = [l for l in body if l.strip()]
        if not text or not text[0].startswith('Section: ['):
            report(f, name, 'the first line must begin with "Section: ["')
        elif f'(../0{chapter}-' not in text[0] and f'(../{chapter}-' not in text[0]:
            report(f, name, f'the Section line does not link to chapter {chapter}')
        blocks, block, kind = [], None, None
        for l in body:
            if l.startswith('```'):
                if block is None:
                    kind = l[3:]
                    block = []
                else:
                    blocks.append((kind, block))
                    block = None
            elif block is not None:
                block.append(l)
        kinds = [k for k, _ in blocks]
        if block is not None or kinds.count('kotlin') != 1 \
                or any(k not in ('kotlin', 'java') for k in kinds):
            report(f, name, 'a case must have one block marked kotlin, and otherwise only blocks marked java')
            continue
        for k, b in blocks:
            if k == 'java' and (not b or not b[0].startswith('// file: ')):
                report(f, name, 'a java block must begin with "// file: "')
        at = kinds.index('kotlin')
        for _, b in blocks[:at]:
            if any(re.search(r'//\s*((error|prints|panics)\b|fails$)', l) for l in b):
                report(f, name, 'a java block before the kotlin block must not have "// error", "// prints:", "// panics", or "// fails"')
        if len(blocks) > at + 1:
            if 'fun main' in '\n'.join(blocks[at][1]):
                report(f, name, 'a case with java blocks after the kotlin block must not have "fun main"')
            errors = [k for k, b in blocks[at:] if any(re.search(r'//\s*error\b', l) for l in b)]
            if 'kotlin' in errors:
                report(f, name, 'a case with java blocks after the kotlin block must not have "// error" in the kotlin block')
            if len(errors) > 1:
                report(f, name, '"// error" in more than one block')
            if errors and any(re.search(r'//\s*(prints|panics)\b', l) for _, b in blocks for l in b):
                report(f, name, 'a case with "// error" must not have "// prints:" or "// panics" in any block')
        for kind, code in blocks[at:]:
            check_block(f, name, kind, code)
    if rules:
        check_rules(f, set(names), rules)
    return len(names)

def check_block(f, name, kind, code):
    main = 'fun main' if kind == 'kotlin' else 'void main('
    joined = '\n'.join(code)
    has_error = any(re.search(r'//\s*error\b', l) for l in code)
    prints = [l for l in code if re.search(r'//\s*prints\b', l)]
    panics = [l for l in code if re.search(r'//\s*panics\b', l)]
    if has_error and (prints or panics):
        report(f, name, 'a block with "// error" must not have "// prints:" or "// panics"')
    tests = kind == 'kotlin' and re.search(r'^test "', joined, re.M)
    if prints and main not in joined and not tests:
        report(f, name, '"// prints:" needs a main function or a test')
    if panics and tests and main not in joined:
        report(f, name, 'write "// fails" instead of "// panics" for a test')
    fails = [l for l in code if re.search(r'//\s*fails$', l)]
    if fails and (has_error or main in joined or any(not re.match(r'test ".*// fails$', l) for l in fails)):
        report(f, name, '"// fails" is only permitted on the first line of a test, without "// error" and a main function')
    for l in prints:
        if not re.search(r'// prints: ', l):
            report(f, name, 'write "// prints: " exactly: ' + l.strip())
    if len(panics) > 1:
        report(f, name, 'at most one "// panics"')

files = sorted(glob.glob('spec/cases/[0-9]*.md'))
total = sum(check_file(f) for f in files)
print('checked', total, 'cases in', len(files), 'files')
sys.exit(1 if bad else 0)
