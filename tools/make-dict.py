#!/usr/bin/env python3
"""Builds data/dict/*.txt (suggestion word lists) from word-frequency lists.
Source: hermitdave/FrequencyWords (content/2018), CC-BY-SA-4.0, derived from OpenSubtitles.
Usage: python3 tools/make-dict.py DIR_WITH_en.txt_hi.txt_...   (each line: "word count")
Keeps only plain words of the right script, most frequent first."""
import re, sys, os
src = sys.argv[1]
BLOCK = {'hi': (0x900, 0x97F), 'bn': (0x980, 0x9FF), 'ta': (0xB80, 0xBFF), 'te': (0xC00, 0xC7F), 'ml': (0xD00, 0xD7F)}
LIMIT = {'en': 15000, 'hi': 6000, 'bn': 5000, 'ta': 5000, 'te': 4000, 'ml': 4000}
# A short blocklist so the keyboard never offers the commonest slurs and swear words.
BAD = set("fuck fucking fucked fucker shit shitty bitch bitches bastard asshole assholes dick dicks cock pussy cunt slut whore nigger nigga faggot fag retard retarded damn goddamn bullshit motherfucker piss crap".split())
os.makedirs('data/dict', exist_ok=True)
for lang, limit in LIMIT.items():
    out, seen = [], set()
    for line in open(os.path.join(src, lang + '.txt'), encoding='utf-8'):
        parts = line.split()
        if not parts: continue
        w = parts[0]
        if lang == 'en':
            w = w.lower()
            if not re.fullmatch(r"[a-z][a-z']*", w) or len(w) < 2 or w in BAD or w.endswith("'"): continue
        else:
            lo, hi = BLOCK[lang]
            if len(w) < 2 or len(w) > 20 or not all(lo <= ord(c) <= hi for c in w): continue
            if re.search(r'[\u0964\u0965\u0966-\u096f\u09e6-\u09ef\u0be6-\u0bef\u0c66-\u0c6f\u0d66-\u0d6f]', w): continue
            if w[0] in '\u093e\u093f\u0940\u0941\u0942\u0947\u0948\u094b\u094c\u094d\u0902\u0903': continue
        if w in seen: continue
        seen.add(w); out.append(w)
        if len(out) >= limit: break
    open('data/dict/%s.txt' % lang, 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    print(lang, len(out))
