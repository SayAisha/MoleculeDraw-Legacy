import json,glob,csv,os,collections,sys,re
sys.path.insert(0,'tools')
from smiles2json import convert
from rdkit import Chem
from rdkit.Chem.rdMolDescriptors import CalcMolFormula
chunks={}
for f in sorted(glob.glob('chunks/chunk_*.json')):
    for m in json.load(open(f,encoding='utf-8')): chunks[m['id']]=m
res={}
for f in sorted(glob.glob('results/chunk_*.json')):
    for r in json.load(open(f,encoding='utf-8')): res.setdefault(r['id'],r)
for f in sorted(glob.glob('results2/hard_*.json')):
    for r in json.load(open(f,encoding='utf-8')):
        if r['id'] in res: res[r['id']]=r
missing=[i for i in chunks if i not in res]
print('chunk materials',len(chunks),'results',len(res),'missing',len(missing))
def atoms_of(smi):
    m=Chem.AddHs(Chem.MolFromSmiles(smi))
    c=collections.Counter(a.GetSymbol() for a in m.GetAtoms() if a.GetAtomicNum()!=0)
    return c
OG=os.environ.get('MOLDRAW_OG','og')
def og_skeleton(d,poly=False):
    inner=None
    if poly:
        ps=[e for e in d['contents'] if e['type']=='parens']
        if not ps: return None
        inner=set(ps[0]['atoms'])
    m=Chem.RWMol(); idx={}
    for e in d['contents']:
        if inner is not None and e['type']=='atom' and e['index'] not in inner: continue
        if inner is not None and e['type']=='benzene' and not set(e['indices'])<=inner: continue
        if e['type']=='atom':
            el=e.get('element','')
            if isinstance(el,list): el=el[0]
            if isinstance(el,dict): el=re.sub(r'[⁺⁻⁰¹²³⁴⁵⁶⁷⁸⁹]','',el['symbol'])
            idx[e['index']]=m.AddAtom(Chem.Atom(el or 'C'))
        elif e['type']=='benzene':
            ids=e['indices']
            for i in ids: idx[i]=m.AddAtom(Chem.Atom('C'))
            for j in range(len(ids)): m.AddBond(idx[ids[j]],idx[ids[(j+1)%len(ids)]],Chem.BondType.SINGLE)
    for e in d['contents']:
        if e['type']=='bond' and e['a'] in idx and e['b'] in idx and m.GetBondBetweenAtoms(idx[e['a']],idx[e['b']]) is None:
            m.AddBond(idx[e['a']],idx[e['b']],Chem.BondType.SINGLE)
    return skel(m)
def skel(m):
    m=Chem.RWMol(m)
    for a in reversed([a.GetIdx() for a in m.GetAtoms() if a.GetAtomicNum()==0]): m.RemoveAtom(a)
    for a in m.GetAtoms(): a.SetFormalCharge(0); a.SetNoImplicit(True); a.SetIsAromatic(False)
    for b in m.GetBonds(): b.SetBondType(Chem.BondType.SINGLE); b.SetIsAromatic(False)
    return Chem.MolToSmiles(m,canonical=True,allHsExplicit=False)
def heavy(d,poly=False): return og_skeleton(d,poly)
def heavy_smiles(smi,poly): return skel(Chem.MolFromSmiles(smi))
stats=collections.Counter(); rows=[]; bad=[]
os.makedirs('out',exist_ok=True)
for i,r in res.items():
    row={'id':i,'name':chunks[i]['name'],'susy_formula':chunks[i]['formula'],'verdict':r['verdict'],'smiles':r.get('smiles') or '','polymer':r.get('polymer',False),'og_file':r.get('og_file') or '','confidence':r.get('confidence',''),'formula_ok':r.get('formula_ok',''),'note':r.get('note') or r.get('reason') or '','status':''}
    if r['verdict']=='draw':
        try:
            doc=convert(r['smiles'],bool(r.get('polymer')))
            og=r.get('og_file')
            if og and os.path.exists(f'{OG}/{og}.json'):
                od=json.load(open(f'{OG}/{og}.json',encoding='utf-8'))
                if og!='nitrochlorobenzene' and heavy(od,bool(r.get('polymer')))==heavy_smiles(r['smiles'],False):
                    doc=od; row['source']='og'
                else: row['source']='rdkit (og mismatch: '+og+')'
            else: row['source']='rdkit'
            ns,key=i.split(':')
            os.makedirs(f'out/{ns}',exist_ok=True)
            json.dump(doc,open(f'out/{ns}/{key}.json','w',encoding='utf-8'),ensure_ascii=False)
            row['status']='ok'; row['atoms_drawn']=sum(1 for e in doc['contents'] if e['type']=='atom')+6*sum(1 for e in doc['contents'] if e['type']=='benzene')
        except Exception as e:
            row['status']='convert-fail: '+str(e)[:80]; bad.append((i,row['status']))
    else: row['status']='skip'
    stats[row['status'] if row['status'] in('ok','skip') else 'fail']+=1
    rows.append(row)
print(stats); print(bad[:20])
keys=list(dict.fromkeys(list(rows[0])+['atoms_drawn','source']))
with open('structures.csv','w',newline='',encoding='utf-8') as fh:
    w=csv.DictWriter(fh,fieldnames=keys,extrasaction='ignore'); w.writeheader(); w.writerows(rows)
print('confidence',collections.Counter(r['confidence'] for r in rows if r['verdict']=='draw'))
print('source',collections.Counter(r.get('source','') for r in rows)); print('polymers',sum(1 for r in rows if r['polymer'] and r['status']=='ok'),'og reuse',sum(1 for r in rows if r['og_file']))
