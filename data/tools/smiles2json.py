import json, math, os, re, sys, collections
from rdkit import Chem
from rdkit.Chem import rdDepictor, rdMolTransforms
rdDepictor.SetPreferCoordGen(True)

_src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/java/com/moldraw/model/Element.java'), encoding='utf-8').read()
CPK = {m.group(1): int(m.group(2), 16) | 0xFF000000 for m in re.finditer(r'"(\w+):([0-9a-f]{6})"', _src)}
SUP = {'+': '⁺', '-': '⁻', '0': '⁰', '1': '¹', '2': '²', '3': '³', '4': '⁴', '5': '⁵', '6': '⁶', '7': '⁷', '8': '⁸', '9': '⁹'}

def r6(x): return round(float(x) + 0.0, 6)

def element(sym, charge):
    if charge == 0: return sym
    s = sym + (str(abs(charge)) if abs(charge) > 1 else '') + ('+' if charge > 0 else '-')
    s = sym + ''.join(SUP[c] for c in s[len(sym):])
    obj = {'symbol': s}
    if sym in CPK: obj['color'] = {'color': CPK[sym] - (1 << 32) if CPK[sym] >= 1 << 31 else CPK[sym], 'optional': True}
    return obj

def counted(el, n): return [el, n] if n != 1 else el

def convert(smiles, polymer=False):
    m = Chem.MolFromSmiles(smiles)
    if m is None: raise ValueError('bad smiles')
    Chem.Kekulize(m, clearAromaticFlags=False)
    pre = [a.GetIdx() for a in m.GetAtoms() if a.GetAtomicNum() == 0] if polymer else []
    if len(pre) == 2:
        steps = len(Chem.GetShortestPath(m, pre[0], pre[1])) - 1
        half = max(steps, 2) * 1.5 * 0.866 / 2
        from rdkit.Geometry import Point2D
        rdDepictor.Compute2DCoords(m, coordMap={pre[0]: Point2D(-half, 0), pre[1]: Point2D(half, 0)})
    else:
        rdDepictor.Compute2DCoords(m)
    conf = m.GetConformer()
    Chem.WedgeMolBonds(m, conf)
    if polymer:
        dum = [a.GetIdx() for a in m.GetAtoms() if a.GetAtomicNum() == 0]
    else:
        dum = []
    pos = {a.GetIdx(): (conf.GetAtomPosition(a.GetIdx()).x, conf.GetAtomPosition(a.GetIdx()).y) for a in m.GetAtoms()}
    blens = [math.dist(pos[b.GetBeginAtomIdx()], pos[b.GetEndAtomIdx()]) for b in m.GetBonds()]
    k = 1.0 / (sum(blens) / len(blens)) if blens else 1.0
    pts = [(x * k, y * k) for x, y in pos.values()]
    cx = sum(p[0] for p in pts) / len(pts); cy = sum(p[1] for p in pts) / len(pts)
    pos = {i: (x * k - cx, y * k - cy) for i, (x, y) in pos.items()}
    stacked = False
    frags = [list(f) for f in Chem.GetMolFrags(m)]
    if not polymer and len(frags) > 1 and max(len(f) for f in frags) > 12:
        big = sorted([f for f in frags if len(f) > 1], key=len, reverse=True)
        small = [f for f in frags if len(f) == 1]
        order_f = big[:1] + small + big[1:]
        y0 = 0.0; newpos = {}
        for f in order_f:
            pts_f = [pos[i] for i in f]
            fx = sum(p[0] for p in pts_f) / len(pts_f); fy = sum(p[1] for p in pts_f) / len(pts_f)
            loc = {i: (pos[i][0] - fx, pos[i][1] - fy) for i in f}
            if len(f) > 2:
                sxx = sum(x * x for x, y in loc.values()); syy = sum(y * y for x, y in loc.values()); sxy = sum(x * y for x, y in loc.values())
                a = -0.5 * math.atan2(2 * sxy, sxx - syy); c, sn = math.cos(a), math.sin(a)
                loc = {i: (x * c - y * sn, x * sn + y * c) for i, (x, y) in loc.items()}
            top = min(y for x, y in loc.values()); bot = max(y for x, y in loc.values())
            off = y0 - top
            for i, (x, y) in loc.items(): newpos[i] = (x, y + off)
            y0 += (bot - top) + 1.6
        pos = newpos; stacked = True
        main = big[0]; rest = [f for f in frags if f is not main]
        charged = [i for i in main if m.GetAtomWithIdx(i).GetFormalCharge() != 0]
        if charged and all(len(f) <= 8 for f in rest):
            mx0 = min(pos[i][0] for i in main); mx1 = max(pos[i][0] for i in main)
            cx = sum(pos[i][0] for i in charged) / len(charged)
            for f in rest:
                fx0 = min(pos[i][0] for i in f); fx1 = max(pos[i][0] for i in f); hw = (fx1 - fx0) / 2
                tx = min(max(cx, mx0 + hw), mx1 - hw) if mx1 - mx0 > 2 * hw else (mx0 + mx1) / 2
                near = [pos[i][1] for i in main if tx - hw - 1.3 <= pos[i][0] <= tx + hw + 1.3]
                fy0 = min(pos[i][1] for i in f)
                dx = tx - (fx0 + fx1) / 2; dy = max(near) + 1.3 - fy0
                for i in f: pos[i] = (pos[i][0] + dx, pos[i][1] + dy)
    # orientation: polymer dummies horizontal, otherwise PCA long axis horizontal
    def rot(a):
        c, s = math.cos(a), math.sin(a)
        return {i: (x * c - y * s, x * s + y * c) for i, (x, y) in pos.items()}
    if len(dum) >= 2:
        far = max(((a, b) for a in dum for b in dum if a < b), key=lambda t: math.dist(pos[t[0]], pos[t[1]]))
        a, b = far
        ang = -math.atan2(pos[b][1] - pos[a][1], pos[b][0] - pos[a][0])
        pos = rot(ang)
        if pos[a][0] > pos[b][0]: pos = rot(math.pi)
    elif len(pos) > 2 and not stacked:
        xs = list(pos.values()); n = len(xs)
        sxx = sum(x * x for x, y in xs); syy = sum(y * y for x, y in xs); sxy = sum(x * y for x, y in xs)
        pos = rot(-0.5 * math.atan2(2 * sxy, sxx - syy))
    elif len(pos) == 2:
        (a, b) = list(pos); pos = rot(-math.atan2(pos[b][1] - pos[a][1], pos[b][0] - pos[a][0]))
    if len(dum) == 2:
        inner = [i for i in pos if i not in dum]
        left, right = sorted(dum, key=lambda d: pos[d][0])
        for d, sign in ((left, -1), (right, 1)):
            n = next(nb.GetIdx() for nb in m.GetAtomWithIdx(d).GetNeighbors())
            edge = min(pos[i][0] for i in inner) if sign < 0 else max(pos[i][0] for i in inner)
            if sign * ((pos[n][0] + pos[d][0]) / 2 - edge) < 0.3:
                pos[d] = (2 * edge + sign * 0.9 - pos[n][0], pos[n][1])
    ri = m.GetRingInfo()
    ring_count = collections.Counter(i for r in ri.AtomRings() for i in r)
    benz = []
    for r in ri.AtomRings():
        if len(r) != 6 or any(ring_count[i] != 1 for i in r): continue
        if not all(m.GetAtomWithIdx(i).GetAtomicNum() == 6 and m.GetAtomWithIdx(i).GetIsAromatic() for i in r): continue
        p = [pos[i] for i in r]
        side = [math.dist(p[j], p[(j + 1) % 6]) for j in range(6)]
        if max(side) - min(side) > 0.08: continue
        benz.append(list(r))
    # index assignment
    order = []; newidx = {}
    benz_of = {i: ring for ring in benz for i in ring}
    for a in m.GetAtoms():
        i = a.GetIdx()
        if i in newidx: continue
        if i in benz_of:
            for j in benz_of[i]:
                newidx[j] = len(order); order.append(j)
        else:
            newidx[i] = len(order); order.append(i)
    contents = []; done_ring = set()
    nb = {a.GetIdx(): [n.GetIdx() for n in a.GetNeighbors()] for a in m.GetAtoms()}
    heavy = m.GetNumAtoms()
    for i in order:
        a = m.GetAtomWithIdx(i)
        if i in benz_of:
            ring = benz_of[i]
            if id(ring) in done_ring: continue
            done_ring.add(id(ring))
            p = [pos[j] for j in ring]
            area = sum(p[j][0] * p[(j + 1) % 6][1] - p[(j + 1) % 6][0] * p[j][1] for j in range(6))
            contents.append({'type': 'benzene', 'indices': [newidx[j] for j in ring],
                             'x0': r6(p[0][0]), 'y0': r6(p[0][1]), 'x1': r6(p[1][0]), 'y1': r6(p[1][1]),
                             'angle': 0.0 if area > 0 else round(math.pi, 6)})
            continue
        e = {'type': 'atom', 'index': newidx[i], 'x': r6(pos[i][0]), 'y': r6(pos[i][1])}
        z = a.GetAtomicNum(); sym = a.GetSymbol(); ch = a.GetFormalCharge()
        label = z != 6 and z != 0 or ch != 0 or heavy == 1 or (z == 6 and a.GetDegree() == 0)
        if z == 0: e['element'] = ''
        elif not label: e['element'] = ''
        else:
            e['element'] = element(sym, ch)
            h = a.GetTotalNumHs()
            if h > 0 and z != 6 or (z == 6 and h > 0 and heavy == 1):
                vecs = [math.atan2(pos[n][1] - pos[i][1], pos[n][0] - pos[i][0]) for n in nb[i]]
                best = None
                for name, ang in (('right', 0), ('left', math.pi), ('above', math.pi / 2), ('below', -math.pi / 2)):
                    clear = min([abs((ang - v + math.pi) % (2 * math.pi) - math.pi) for v in vecs] or [math.pi])
                    pref = {'right': 0.01, 'left': 0.0, 'above': -0.2, 'below': -0.2}[name]
                    if best is None or clear + pref > best[0]: best = (clear + pref, name)
                e[best[1]] = counted('H', h)
        contents.append(e)
    # parens for polymers
    bonds = []
    for b in m.GetBonds():
        a, c = b.GetBeginAtomIdx(), b.GetEndAtomIdx()
        if a in benz_of and c in benz_of and benz_of[a] is benz_of[c]: continue
        o = b.GetBondTypeAsDouble()
        lines = ['solid'] * int(round(o)) if o in (1, 2, 3) else ['solid', 'dotted'] if o == 1.5 else ['solid']
        d = {'type': 'bond', 'a': newidx[a], 'b': newidx[c], 'lines': lines}
        if b.GetBondDir() == Chem.BondDir.BEGINWEDGE: d['lines'] = ['outward']
        elif b.GetBondDir() == Chem.BondDir.BEGINDASH: d['lines'] = ['inward']
        if o == 2:
            ends = (m.GetAtomWithIdx(a), m.GetAtomWithIdx(c))
            ringb = ri.NumBondRings(b.GetIdx()) > 0
            if ringb:
                rr = min((r for r in ri.BondRings() if b.GetIdx() in r), key=len)
                atoms_r = set(); [atoms_r.update([m.GetBondWithIdx(x).GetBeginAtomIdx(), m.GetBondWithIdx(x).GetEndAtomIdx()]) for x in rr]
                tx = sum(pos[j][0] for j in atoms_r) / len(atoms_r); ty = sum(pos[j][1] for j in atoms_r) / len(atoms_r)
            elif min(e_.GetDegree() for e_ in ends) == 1:
                tx = ty = None
            else:
                sx = sy = 0.0
                for e_ in ends:
                    for n in e_.GetNeighbors():
                        if n.GetIdx() not in (a, c):
                            sx += pos[n.GetIdx()][0] - pos[e_.GetIdx()][0]; sy += pos[n.GetIdx()][1] - pos[e_.GetIdx()][1]
                mx = (pos[a][0] + pos[c][0]) / 2; my = (pos[a][1] + pos[c][1]) / 2
                tx, ty = (mx + sx, my + sy) if abs(sx) + abs(sy) > 1e-6 else (None, None)
            if tx is None: d['centered'] = True
            else:
                dx = pos[c][0] - pos[a][0]; dy = pos[c][1] - pos[a][1]
                mx = (pos[a][0] + pos[c][0]) / 2; my = (pos[a][1] + pos[c][1]) / 2
                if (-dy) * (tx - mx) + dx * (ty - my) < 0: d['a'], d['b'] = d['b'], d['a']
        if o == 3: d['centered'] = True
        bonds.append(d)
    contents += bonds
    if polymer:
        inner = [newidx[i] for i in order if i not in dum]
        contents.append({'type': 'parens', 'sub': 'n', 'atoms': inner})
    return {'contents': contents}

if __name__ == '__main__':
    print(json.dumps(convert(sys.argv[1], len(sys.argv) > 2), ensure_ascii=False))
