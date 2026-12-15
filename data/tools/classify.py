import json,re,csv,collections,os,sys,difflib
S=sys.argv[1]; OUT=sys.argv[2]; OG=sys.argv[3]
mats=json.load(open(S,encoding='utf-8'))
SUB=str.maketrans('₀₁₂₃₄₅₆₇₈₉','0123456789')
METALS=set('Li Be Na Mg Al K Ca Sc Ti V Cr Mn Fe Co Ni Cu Zn Ga Ge Rb Sr Y Zr Nb Mo Tc Ru Rh Pd Ag Cd In Sn Sb Cs Ba La Ce Pr Nd Pm Sm Eu Gd Tb Dy Ho Er Tm Yb Lu Hf Ta W Re Os Ir Pt Au Hg Tl Pb Bi Po Ac Th Pa U Np Pu Am Cm'.split())
ELEMS=METALS|set('H He B C N O F Ne Si P S Cl Ar As Se Br Kr Te I Xe At Rn D T'.split())
def parse(f):
    f=f.translate(SUB).replace('·','.')
    toks=re.findall(r'[A-Z][a-z]?|\d+|[()\[\]]|n|\.',f)
    if ''.join(toks)!=f: return None
    st=[collections.Counter()]
    i=0
    try:
        while i<len(toks):
            t=toks[i]
            if t in '([': st.append(collections.Counter())
            elif t in ')]':
                top=st.pop(); k=1
                if i+1<len(toks) and toks[i+1].isdigit(): k=int(toks[i+1]); i+=1
                elif i+1<len(toks) and toks[i+1]=='n': i+=1
                for a,c in top.items(): st[-1][a]+=c*k
            elif t=='n' or t=='.': pass
            elif t.isdigit(): return None
            else:
                if t not in ELEMS: return None
                k=1
                if i+1<len(toks) and toks[i+1].isdigit(): k=int(toks[i+1]); i+=1
                st[-1][t]+=k
            i+=1
    except IndexError: return None
    return st[0] if len(st)==1 else None
byid={m['id']:m for m in mats}
def atoms(m,depth=0):
    if depth>6: return None
    if m['comp']:
        tot=collections.Counter()
        for cid,amt in m['comp']:
            c=byid.get(cid)
            if c is None: return None
            if cid.startswith('gregtech:') and not c['comp'] and (parse(c['formula']) or {}) and len(parse(c['formula']))==1 and sum(parse(c['formula']).values())==1:
                tot[list(parse(c['formula']))[0]]+=amt; continue
            sub=atoms(c,depth+1)
            if sub is None: return None
            for a,n in sub.items(): tot[a]+=n*amt
        return tot
    return parse(m['formula']) if m['formula'] else None
MIX=re.compile(r'\b(solution|mixture|slurry|sludge|residue|gas|gases|liquor|brine|mix|blend|concentrate|waste|crude|distillate|fraction|oil|diluted|dilute|impure|raw|mud|ash|steam|flux|plasma|stock|tailings|leachate|spent|syrup|emulsion|cement|extract|dispersion|suspension|feed|stream|bottoms|recycled|wet|dry|cracked|tar|pitch|naphtha|kerosene|diesel|gasoline|petroleum|distillates?)\b',re.I)
rows=[]
for m in mats:
    a=atoms(m)
    p=m['props']; n=m['name']; f=m['formula']
    kind=None
    if not m['comp'] and a and len(a)==1 and sum(a.values())==1: kind='element'
    elif '(' in f.translate(SUB) and m['comp'] and any(not byid.get(c,{'comp':[1]})['comp'] is False and byid.get(c,{}).get('comp') for c,_ in m['comp']): kind='mixture'
    if kind is None:
        nonleaf=any(byid.get(c,{}).get('comp') for c,_ in m['comp'])
        if MIX.search(n) or (nonleaf and len(m['comp'])>1) : kind='mixture'
        elif a is None: kind='nodata'
        else:
            mets=[x for x in a if x in METALS]
            if ('ingot' in p or 'blast' in p) and len(mets)>=2 and 'C' not in a or ('ingot' in p and len(mets)>=2 and set(a)<=METALS|{'C','Si'} ): kind='alloy'
            elif '[' in f.translate(SUB) or 'polymer' in p or re.search(r'\]n$|\)n$',f): kind='polymer'
            elif 'C' in a and 'H' in a and not mets: kind='organic'
            elif 'C' in a and not mets and set(a)<= {'C','N','O','S','F','Cl','Br','I','P'} and 'H' not in a: kind='inorganic'
            elif 'C' in a and mets and 'H' in a and a['C']>=2: kind='organometallic'
            else: kind='inorganic'
    rows.append(dict(id=m['id'],name=n,formula=f,kind=kind,atoms=' '.join(f'{k}{v}' for k,v in sorted(a.items())) if a else '',props='+'.join(p)))
# OG match
ogn=[x[:-5] for x in os.listdir(OG) if x.endswith('.json')]
ogset=set(ogn)
def norm(s): return re.sub(r'[^a-z0-9]','',s.lower())
og_by_norm={norm(x):x for x in ogn}
for r in rows:
    key=r['id'].split(':')[1]
    r['og']=''; r['og_how']=''
    if key in ogset: r['og']=key; r['og_how']='exact id'
    elif norm(r['name']) in og_by_norm: r['og']=og_by_norm[norm(r['name'])]; r['og_how']='exact name'
with open(OUT,'w',newline='',encoding='utf-8') as fh:
    w=csv.DictWriter(fh,fieldnames=list(rows[0])); w.writeheader(); w.writerows(rows)
c=collections.Counter(r['kind'] for r in rows); print(c)
hit=[r for r in rows if r['og']]; print('OG matched',len(hit),'of',len(ogn),'distinct OG files:',len({r['og'] for r in hit}))
print('OG unmatched:',sorted(ogset-{r['og'] for r in hit}))
print('by kind for matched',collections.Counter(r['kind'] for r in hit))
print('namespace of matched',collections.Counter(r['id'].split(':')[0] for r in hit))
