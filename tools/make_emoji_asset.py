"""Builds app/src/main/assets/emoji/emoji.tsv from Unicode's emoji-test.txt.

Output lines:
  <TAB>@<group name>  (a line starting with a tab is never an emoji)
  <emoji>\t<name>\t<skin-tone variants, space separated (may be empty)>
Only fully-qualified emoji; skin-tone variants are folded under their base emoji.
"""
import sys

SKIN = {'\U0001F3FB', '\U0001F3FC', '\U0001F3FD', '\U0001F3FE', '\U0001F3FF'}

src, dst = sys.argv[1], sys.argv[2]
groups = []          # [(name, [[emoji, name, [variants]]])]
by_base = {}
by_name = {}
version = ''
for line in open(src, encoding='utf-8'):
    line = line.rstrip('\n')
    if line.startswith('# Version:'):
        version = line.split(':', 1)[1].strip()
    if line.startswith('# group:'):
        name = line.split(':', 1)[1].strip()
        groups.append((name, []))
        continue
    if not line or line.startswith('#') or not groups:
        continue
    codes, rest = line.split(';', 1)
    status, comment = rest.split('#', 1)
    if status.strip() != 'fully-qualified':
        continue
    emoji = ''.join(chr(int(c, 16)) for c in codes.split())
    # comment: " 😀 E1.0 grinning face"
    parts = comment.strip().split(' ', 2)
    ename = parts[2] if len(parts) > 2 else ''
    # Toned forms drop the U+FE0F of their base (victory hand), and two-person forms with two
    # tones have no untoned twin (handshake): match on the emoji without tones and without FE0F.
    key = ''.join(ch for ch in emoji if ch not in SKIN and ch != '️')
    toned = any(ch in SKIN for ch in emoji)
    owner = by_base.get(key) or (by_name.get(ename.split(':')[0]) if toned else None)
    if toned and owner is not None:
        owner[2].append(emoji)
        continue
    entry = [emoji, ename, []]
    by_base.setdefault(key, entry)
    by_name.setdefault(ename, entry)
    groups[-1][1].append(entry)

with open(dst, 'w', encoding='utf-8', newline='\n') as out:
    out.write('\t// Generated from Unicode emoji-test.txt, version %s. See NOTICE in this folder.\n' % version)
    n = 0
    for name, items in groups:
        if name == 'Component':
            continue
        out.write('\t@%s\n' % name)
        for e, nm, var in items:
            out.write('%s\t%s\t%s\n' % (e, nm, ' '.join(var)))
            n += 1
print('emoji:', n, 'version', version)
