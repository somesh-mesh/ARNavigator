"""Generates the 3D models in app/src/main/assets/models/:
- arrow.glb: a flat, unlit amber turn arrow lying on the ground (XZ plane), 1.2 m long,
  pointing toward -Z (north in ARCore's East-Up-South frame).
- dot.glb: a flat, unlit mint disc (0.32 m across) for the route trail.
Run: python3 tools/make_arrow_glb.py"""
import json, math, struct, sys

OUT_DIR = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/models"

def build(name, outline, top_tris, color, H):
    pos, nrm, idx = [], [], []

    def add_tri(a, b, c, n):
        base = len(pos)
        pos.extend([a, b, c]); nrm.extend([n, n, n]); idx.extend([base, base + 1, base + 2])

    def cross_y(a, b, c):  # y of (b-a) x (c-a)
        return (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2])

    for t in top_tris:
        a, b, c = [(outline[i][0], H, outline[i][1]) for i in t]
        if cross_y(a, b, c) < 0: b, c = c, b
        add_tri(a, b, c, (0, 1, 0))
        a2, b2, c2 = [(p[0], 0.0, p[2]) for p in (a, c, b)]
        add_tri(a2, b2, c2, (0, -1, 0))

    n = len(outline)
    signed = sum(outline[i][0] * outline[(i + 1) % n][1] - outline[(i + 1) % n][0] * outline[i][1] for i in range(n))
    for i in range(n):
        p, q = outline[i], outline[(i + 1) % n]
        dx, dz = q[0] - p[0], q[1] - p[1]
        l = (dx * dx + dz * dz) ** 0.5
        out = (dz / l, 0, -dx / l) if signed < 0 else (-dz / l, 0, dx / l)
        p0, p1 = (p[0], 0.0, p[1]), (q[0], 0.0, q[1])
        p2, p3 = (q[0], H, q[1]), (p[0], H, p[1])
        for tri in ((p0, p1, p2), (p0, p2, p3)):
            a, b, c = tri
            # orient so the face normal matches `out`
            e1 = [b[k] - a[k] for k in range(3)]; e2 = [c[k] - a[k] for k in range(3)]
            cr = (e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0])
            if sum(cr[k] * out[k] for k in range(3)) < 0: b, c = c, b
            add_tri(a, b, c, out)

    pb = b"".join(struct.pack("<3f", *v) for v in pos)
    nb = b"".join(struct.pack("<3f", *v) for v in nrm)
    ib = b"".join(struct.pack("<H", i) for i in idx)
    while len(ib) % 4: ib += b"\0"
    binbuf = pb + nb + ib
    mins = [min(v[k] for v in pos) for k in range(3)]
    maxs = [max(v[k] for v in pos) for k in range(3)]
    gltf = {
        "asset": {"version": "2.0", "generator": "make_arrow_glb.py"},
        "extensionsUsed": ["KHR_materials_unlit"],
        "scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"mesh": 0, "name": name}],
        "meshes": [{"primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1}, "indices": 2, "material": 0}]}],
        "materials": [{"name": "arrow", "pbrMetallicRoughness": {"baseColorFactor": color,
                       "metallicFactor": 0.0, "roughnessFactor": 1.0},
                       "extensions": {"KHR_materials_unlit": {}}}],
        "buffers": [{"byteLength": len(binbuf)}],
        "bufferViews": [
            {"buffer": 0, "byteOffset": 0, "byteLength": len(pb), "target": 34962},
            {"buffer": 0, "byteOffset": len(pb), "byteLength": len(nb), "target": 34962},
            {"buffer": 0, "byteOffset": len(pb) + len(nb), "byteLength": len(idx) * 2, "target": 34963},
        ],
        "accessors": [
            {"bufferView": 0, "componentType": 5126, "count": len(pos), "type": "VEC3", "min": mins, "max": maxs},
            {"bufferView": 1, "componentType": 5126, "count": len(nrm), "type": "VEC3"},
            {"bufferView": 2, "componentType": 5123, "count": len(idx), "type": "SCALAR"},
        ],
    }
    js = json.dumps(gltf, separators=(",", ":")).encode()
    while len(js) % 4: js += b" "
    glb = struct.pack("<III", 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(binbuf))
    glb += struct.pack("<II", len(js), 0x4E4F534A) + js + struct.pack("<II", len(binbuf), 0x004E4942) + binbuf
    out = f"{OUT_DIR}/{name}.glb"
    open(out, "wb").write(glb)
    print(out, len(glb), "bytes,", len(idx) // 3, "triangles")


# Arrow: outline in (x, z), counter-clockwise when viewed from +Y.
build("arrow",
      [(0.0, -0.6), (-0.4, -0.1), (-0.15, -0.1), (-0.15, 0.6), (0.15, 0.6), (0.15, -0.1), (0.4, -0.1)],
      [(0, 1, 2), (0, 2, 5), (0, 5, 6), (2, 3, 4), (2, 4, 5)],
      [1.0, 0.71, 0.28, 1.0], 0.08)

# Dot: 20-sided disc fanned from vertex 0.
N = 20
disc = [(0.16 * math.cos(2 * math.pi * i / N), -0.16 * math.sin(2 * math.pi * i / N)) for i in range(N)]
build("dot", disc, [(0, i, i + 1) for i in range(1, N - 1)], [0.2, 0.88, 0.72, 1.0], 0.03)
