#!/usr/bin/env python3
"""Rebuild docs/requirements/exigences_inalca.csv from the INALCA specification PDF.

Usage: python3 scripts/extract_requirements.py <cahier_des_charges.pdf> <out.csv>
Requires pdfplumber. Extracts §9 requirements (FIN/TRS/ACH/VEN/STK/PRO/QUA/MAI/RH/BI/DSI),
Annexe E (EXT-xxxx), Annexe F scenarios (SCE-xxx) and §14 demo scenarios (D01-D09).
"""
import json, re, csv, sys
import pdfplumber

def load_tables(pdf_path):
    out = []
    with pdfplumber.open(pdf_path) as pdf:
        for i, p in enumerate(pdf.pages):
            for t in p.extract_tables():
                out.append({"page": i + 1, "rows": t})
    return out
d=load_tables(sys.argv[1])

DOM={'FIN':'Finance','TRS':'Trésorerie','ACH':'Achats','VEN':'Commercial','STK':'Stock','PRO':'Production','QUA':'Qualité','MAI':'Maintenance','RH':'RH','BI':'BI','DSI':'DSI'}
def clean(s): return re.sub(r'\s+',' ',(s or '').replace('\n',' ')).strip()
reqs={}; order=[]
last=None
for t in d:
    for r in t['rows']:
        cells=[c for c in r if c not in (None,'')]
        if not cells: continue
        first=clean(r[0]) if r[0] else ''
        m=re.fullmatch(r'(FIN|TRS|ACH|VEN|STK|PRO|QUA|MAI|RH|BI|DSI)-\d{3}',first)
        if m and 21<=t['page']<=30:
            pr=clean(r[2]); reqs[first]=dict(id=first,kind='REQUIREMENT',domain=DOM[m.group(1)],object='',aspect='',text=clean(r[1]),priority=pr,section='§9 Exigences fonctionnelles'); order.append(first); last=first; continue
        if 21<=t['page']<=30 and first=='' and last and len(r)>1 and r[1] and clean(r[1]) not in ('Exigence',):
            if not r[2] or clean(r[2])=='':
                reqs[last]['text']+=' '+clean(r[1]); continue
        if re.fullmatch(r'EXT-\d{4}',first):
            vals=[clean(c) for c in r if c not in (None,)]
            vals=[v for v in vals if v!='']
            # id, domain, object, aspect, priority
            _id,dom,obj,asp,pr=vals[:5]
            reqs[_id]=dict(id=_id,kind='REQUIREMENT',domain=dom,object=obj,aspect=asp,text=f"{obj} — {asp}",priority=pr,section='Annexe E Exigences détaillées'); order.append(_id); last=None; continue
        if re.fullmatch(r'SCE-\d{3}',first):
            reqs[first]=dict(id=first,kind='SCENARIO',domain=clean(r[1]),object=clean(r[2]),aspect=clean(r[4]),text=clean(r[3]),priority='MUST',section='Annexe F Scénarios'); order.append(first); last=None; continue
        if re.fullmatch(r'D0\d',first) and t['page']==36:
            vals=[clean(c) for c in r if c]
            reqs[first]=dict(id=first,kind='DEMO',domain='Démonstration',object=vals[1] if len(vals)>1 else '',aspect='',text=' — '.join(vals[1:]),priority='MUST',section='§14 Démonstrations'); order.append(first); last=None
w=csv.writer(open(sys.argv[2],'w',newline=''))
w.writerow(['id','kind','domain','object','aspect','requirement','priority','source_section'])
for i in order:
    x=reqs[i]; w.writerow([x['id'],x['kind'],x['domain'],x['object'],x['aspect'],x['text'],x['priority'],x['section']])
from collections import Counter
print(Counter(reqs[i]['kind'] for i in order), Counter(reqs[i]['priority'] for i in order))
print(len(order),len(set(order)))
