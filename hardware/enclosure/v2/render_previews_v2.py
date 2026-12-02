"""외장 프레임 v2 미리보기 이미지 (소프트웨어 z-버퍼 렌더러 + matplotlib 주석)."""
import math
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
import trimesh

OUT = Path(__file__).resolve().parent
PM = OUT / "_preview_meshes"
IMG = OUT / "images"
IMG.mkdir(exist_ok=True)
plt.rcParams["font.family"] = "AppleGothic"
plt.rcParams["axes.unicode_minus"] = False

COL = {
    "body_front": (0.93, 0.93, 0.90), "body_back": (0.80, 0.84, 0.88), "head_adapter": (0.36, 0.62, 0.85),
    "board": (0.85, 0.72, 0.45), "xiao_sense": (0.25, 0.25, 0.28), "cap_C5": (0.15, 0.3, 0.6),
    "oled": (0.12, 0.14, 0.2), "oled_sockets": (0.2, 0.2, 0.2), "tof": (0.75, 0.2, 0.25),
    "tof_qwiic_plug": (0.9, 0.9, 0.9), "btn_board": (0.55, 0.75, 0.55), "pololu": (0.2, 0.5, 0.3),
    "battery": (0.55, 0.6, 0.65), "ads1115": (0.2, 0.35, 0.7), "buzzer": (0.1, 0.1, 0.1),
    "antenna": (0.2, 0.6, 0.3), "oled_clamp": (0.36, 0.62, 0.85), "button_caps": (0.36, 0.62, 0.85),
    "head_retainer": (0.97, 0.97, 0.97), "head_cap": (0.9, 0.9, 0.86), "head_holder": (0.97, 0.97, 0.97),
    "head_rods": (0.7, 0.72, 0.75), "head_bolts": (0.45, 0.45, 0.48),
}
for i in range(1, 4):
    COL[f"tact{i}"] = (0.25, 0.25, 0.25)
    COL[f"tact{i}_leads"] = (0.6, 0.6, 0.6)
    COL[f"svc_tact{i}"] = (0.25, 0.25, 0.25)


def load(name, offset=(0, 0, 0)):
    m = trimesh.load(PM / f"{name}.stl", process=False)
    v = np.asarray(m.vertices, float) + np.asarray(offset, float)
    return name, v, np.asarray(m.faces)


def rot(az, el):
    a, e = math.radians(az), math.radians(el)
    ry = np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
    rx = np.array([[1, 0, 0], [0, math.cos(e), -math.sin(e)], [0, math.sin(e), math.cos(e)]])
    return rx @ ry


class View:
    def __init__(self, items, az, el, W=1600, H=1600, pad=60, ss=2, bounds=None):
        self.R = rot(az, el)
        self.W, self.H, self.ss = W, H, ss
        pts = np.vstack([v for _, v, _ in items]) if bounds is None else np.asarray(bounds)
        p = pts @ self.R.T
        lo, hi = p.min(0), p.max(0)
        self.s = min((W - 2 * pad) / (hi[0] - lo[0]), (H - 2 * pad) / (hi[1] - lo[1]))
        self.c = (lo + hi) / 2

    def proj(self, xyz):
        p = np.atleast_2d(xyz) @ self.R.T
        x = (p[:, 0] - self.c[0]) * self.s + self.W / 2
        y = self.H / 2 - (p[:, 1] - self.c[1]) * self.s
        return np.c_[x, y]

    def render(self, items, alpha=None):
        ss, W, H = self.ss, self.W * self.ss, self.H * self.ss
        zbuf = np.full((H, W), -1e9)
        img = np.ones((H, W, 3))
        ids = np.full((H, W), -1, int)
        L = np.array([-0.35, 0.55, 0.75]); L /= np.linalg.norm(L)
        for idx, (name, v, f) in enumerate(items):
            key = name[4:] if name.startswith("sec_") else name
            col = np.array(COL.get(key, (0.93, 0.80, 0.45) if key.startswith("nw_") else (0.7, 0.7, 0.7)))
            p = v @ self.R.T
            sx = ((p[:, 0] - self.c[0]) * self.s + self.W / 2) * ss
            sy = (self.H / 2 - (p[:, 1] - self.c[1]) * self.s) * ss
            sz = p[:, 2]
            tri = f
            n = np.cross(p[tri[:, 1]] - p[tri[:, 0]], p[tri[:, 2]] - p[tri[:, 0]])
            nl = np.linalg.norm(n, axis=1) + 1e-12
            n = n / nl[:, None]
            shade = 0.38 + 0.62 * np.clip(np.abs(n @ L), 0, 1)
            for t in range(len(tri)):
                i0, i1, i2 = tri[t]
                xs = np.array([sx[i0], sx[i1], sx[i2]]); ys = np.array([sy[i0], sy[i1], sy[i2]])
                x0, x1 = max(int(xs.min()), 0), min(int(xs.max()) + 1, W - 1)
                y0, y1 = max(int(ys.min()), 0), min(int(ys.max()) + 1, H - 1)
                if x0 > x1 or y0 > y1:
                    continue
                gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
                d = (ys[1] - ys[2]) * (xs[0] - xs[2]) + (xs[2] - xs[1]) * (ys[0] - ys[2])
                if abs(d) < 1e-9:
                    continue
                w0 = ((ys[1] - ys[2]) * (gx - xs[2]) + (xs[2] - xs[1]) * (gy - ys[2])) / d
                w1 = ((ys[2] - ys[0]) * (gx - xs[2]) + (xs[0] - xs[2]) * (gy - ys[2])) / d
                w2 = 1 - w0 - w1
                m = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
                if not m.any():
                    continue
                z = w0 * sz[i0] + w1 * sz[i1] + w2 * sz[i2]
                sub = zbuf[y0:y1 + 1, x0:x1 + 1]
                upd = m & (z > sub)
                if upd.any():
                    sub[upd] = z[upd]
                    img[y0:y1 + 1, x0:x1 + 1][upd] = col * shade[t]
                    ids[y0:y1 + 1, x0:x1 + 1][upd] = idx * 100000 + t
        # 윤곽선: 물체 경계 / 깊이 불연속
        obj = np.where(ids >= 0, ids // 100000, -1)
        edge = np.zeros((H, W), bool)
        for dy, dx in ((0, 1), (1, 0)):
            a, b = obj[:H - dy, :W - dx], obj[dy:, dx:]
            za, zb = zbuf[:H - dy, :W - dx], zbuf[dy:, dx:]
            e = (a != b) | (np.abs(za - zb) > 1.2 / self.s * 6)
            edge[:H - dy, :W - dx] |= e
        img[edge] *= 0.35
        img = img.reshape(self.H, ss, self.W, ss, 3).mean((1, 3))
        return img


def annotate(ax, view, pts_labels, color="#c0392b"):
    for xyz, text, (dx, dy) in pts_labels:
        x, y = view.proj(np.array(xyz))[0]
        ax.annotate(text, xy=(x, y), xytext=(x + dx, y + dy), fontsize=15, color="#222",
                    ha="center", va="center",
                    bbox=dict(boxstyle="round,pad=0.3", fc="white", ec=color, lw=1.2),
                    arrowprops=dict(arrowstyle="-|>", color=color, lw=1.6))


def save(img, name, title, view=None, labels=None, arrows=None, notes=None):
    h, w = img.shape[:2]
    fig = plt.figure(figsize=(w / 100, h / 100 + 1.3), dpi=100)
    ax = fig.add_axes([0, 50 / (h + 130), 1, h / (h + 130)])
    ax.imshow(img)
    ax.set_xlim(0, w); ax.set_ylim(h, 0); ax.axis("off")
    if labels:
        annotate(ax, view, labels)
    if arrows:
        for a, b, txt in arrows:
            pa, pb = view.proj(np.array(a))[0], view.proj(np.array(b))[0]
            ax.annotate("", xy=pb, xytext=pa, arrowprops=dict(arrowstyle="-|>,head_width=0.6,head_length=1.0",
                                                              color="#e67e22", lw=3.5))
            if txt:
                m = (pa + pb) / 2
                ax.text(m[0] + 18, m[1], txt, fontsize=15, color="#a04000", va="center",
                        bbox=dict(boxstyle="round,pad=0.3", fc="#fff4e6", ec="#e67e22"))
    fig.text(0.02, 1 - 0.38 / (h / 100 + 1.3), title, fontsize=21, weight="bold", va="center")
    if notes:
        fig.text(0.02, 0.015, notes, fontsize=13, color="#555", va="bottom")
    fig.savefig(IMG / name, dpi=100)
    plt.close(fig)



NW = ["nw_" + k for k in ("P_BAT", "P_SW", "P_B1", "J4", "J5", "J6", "J7", "J8", "J9", "J2", "J3", "J10")]
ALL_INNER = ["board", "xiao_sense", "cap_C5", "oled", "oled_sockets", "tof", "tof_qwiic_plug",
             "btn_board", "tact1", "tact2", "tact3", "ads1115", "buzzer", "antenna",
             "sm_connectors", "oled_clamp", "button_caps"] + NW
HEAD = ["head_retainer", "head_cap", "head_holder", "head_rods", "head_bolts", "head_rod_screws"]
CAMX = -12.5
ZM = 1.25
BX = (-14.0, 3.78, 21.56)
COL["sm_connectors"] = (0.95, 0.95, 0.95)
COL["head_rod_screws"] = (0.85, 0.55, 0.2)


def main():
    # 1) 조립 외관
    items = [load(n) for n in ["body_front", "body_back", "head_adapter"] + HEAD]
    v = View(items, az=30, el=16, W=1400, H=1900)
    save(v.render(items), "01_조립외관.png", "AI 염도계 외장 프레임 v2.1 — 조립 외관 (헤드 v2 재사용)", v,
         labels=[((CAMX, -10, 24.4), "카메라 창 (11.5×9.4, OV2640 화각 기준)", (-330, -60)),
                 ((5.0, -13, 24.4), "ToF 창", (300, -60)),
                 ((0, -88, 24.4), "OLED 창", (300, 10)),
                 ((BX[1], -121, 25.4), "버튼 3개 (실측 위치)", (300, 60)),
                 ((CAMX, 2.8, 5.1), "USB-C (닫은 채 충전·업로드)", (120, -110)),
                 ((-36.5, -141, ZM), "헤드 고정 옆 나사 (좌우)", (-300, 40)),
                 ((0, -175, ZM), "헤드 v2 — 고정부는 케이스 안", (300, 60))],
         notes="치수: 본체 73 × 168.8 × 46.3 mm, 헤드 포함 전체 길이 약 209 mm (봉 끝 10 mm 포함)")

    # 2) 분해도
    off = {"body_front": (0, 0, 75), "oled_clamp": (0, 0, 40), "button_caps": (0, 0, 50),
           "body_back": (0, 0, -70), "ads1115": (0, 0, -35), "buzzer": (0, 0, -35),
           "sm_connectors": (0, 0, -35),
           "btn_board": (0, 0, 20), "tact1": (0, 0, 20), "tact2": (0, 0, 20), "tact3": (0, 0, 20),
           "head_adapter": (0, -55, 0)}
    for h in HEAD:
        off[h] = (0, -55, 0)
    items = [load(n, off.get(n, (0, 0, 0))) for n in ["body_back", "body_front"] + ALL_INNER + ["head_adapter"] + HEAD]
    v = View(items, az=-55, el=18, W=1800, H=1900)
    save(v.render(items), "02_분해도.png", "분해도 — 앞케이스 / 주기판·버튼기판·모듈 / 뒷케이스 / 헤드+받침판", v,
         labels=[((0, -60, 99.4), "앞케이스", (-200, -120)),
                 ((0, -30, 0), "주기판 60×100 (부품면이 앞)", (250, -330)),
                 ((0, -121, 29.5), "버튼기판 60×38", (330, -80)),
                 ((0, -100, -90.9), "뒷케이스 (ADS·부저·SM 커넥터)", (330, 180)),
                 ((0, -197, ZM), "헤드 받침판", (-380, 0)),
                 ((0, -240, ZM), "헤드 v2", (-380, 60))])

    # 3) 헤드 결착
    base = ["body_front", "body_back"]
    dy = -45
    items = [load(n) for n in base] + [load("head_adapter", (0, dy, 0))] + [load(h, (0, dy, 0)) for h in HEAD]
    v = View(items, az=-35, el=30, W=1500, H=1700,
             bounds=np.array([[-40, -110, -25], [40, -265, 30], [40, -110, 30], [-40, -265, -25]]))
    save(v.render(items), "03_헤드결착.png", "헤드 결착 — ① 받침판을 고정부 위에 볼트 4개 ② 고정부째 밀어 넣기 ③ 옆 나사 2개", v,
         labels=[((-22.5, -142 + 3 + dy, ZM + 12), "① M3×30 볼트 4개\n기존 M3×25와 교체", (-330, -150)),
                 ((36.5, -141, ZM), "③ M3×12 옆 나사 (좌우)\n받침판 블록 안 너트에 체결", (280, -40)),
                 ((25.6, -139 + dy, ZM), "M3 너트 홈 (좌우, 위에서 넣음)", (300, -120)),
                 ((0, -159 + dy, ZM + 19.5), "고정나사 (앞 1·뒤 2) + 전선\n→ 케이스 안으로 들어감", (330, 60)),
                 ((0, -195 + dy, 20), "기존 헤드 v2 (개조 없음)\n전극봉이 뒤쪽", (-330, 120))],
         arrows=[((0, -215, 26), (0, -178, 26), "② 위로 밀어 넣기")],
         notes="케이스 아래 끝 = 고정부 아래면. 고정부(전극 고정나사·전선)는 모두 케이스 안에 들어가고, 캡·받침·봉 끝만 밖에 남습니다.")

    # 4) 내부 배치 (앞케이스 제거, 정면)
    items = [load(n) for n in ["body_back"] + ALL_INNER + ["head_adapter"] + HEAD]
    v = View(items, az=0, el=0, W=1300, H=2000)
    save(v.render(items), "04_내부배치_정면.png", "내부 배치 (앞케이스를 뗀 정면)", v,
         labels=[((CAMX, -10, 17.5), "XIAO Sense + 카메라", (-330, -40)),
                 ((5.0, -13, 22), "ToF (앞케이스에 붙음)", (330, -80)),
                 ((0, -88, 22), "OLED", (330, 0)),
                 ((BX[1], -121, 9.5), "버튼기판 60×38\n(왼쪽 10mm, 간격 17.78)", (330, 40)),
                 ((29.9, -40, 16), "BLE 안테나\n(오른쪽 벽)", (220, 120)),
                 ((0, -50, 0), "주기판 60×100", (-330, 120)),
                 ((0, -145, 5), "헤드 받침판", (300, 40)),
                 ((0, -158, 18), "헤드 고정부 (케이스 안)", (-330, 60))])

    # 5) 뒷케이스 내부
    items = [load(n) for n in ["body_back", "ads1115", "buzzer", "sm_connectors"]]
    v = View(items, az=-18, el=14, W=1300, H=1900)
    save(v.render(items), "05_뒷케이스_내부.png", "뒷케이스 내부 — 가장자리 리브 · 부저 · ADS1115 · SM 커넥터 (배터리 없음)", v,
         labels=[((0, -87, -9.5), "부저 (주기판 뒤로 이동)", (-330, 40)),
                 ((-9, -121, -17.9), "ADS1115 트레이", (-320, 60)),
                 ((19, -120, -7), "헤드 SM2·SM4 커넥터 자리", (230, 120)),
                 ((29.7, -50, -5), "주기판 받침 리브\n(옆 가장자리 1mm만 닿음)", (150, -330)),
                 ((29.7, -108, 3), "버튼기판 받침 리브", (200, -60)),
                 ((0, -160, -20), "전극 고정나사 머리 홈", (-300, 120))])

    # 6) 앞케이스 안쪽
    items = [load(n) for n in ["body_front", "oled", "oled_clamp", "tof", "btn_board", "tact1", "tact2", "tact3",
                               "button_caps", "antenna"]]
    v = View(items, az=200, el=12, W=1300, H=1900)
    save(v.render(items), "06_앞케이스_안쪽.png", "앞케이스 안쪽 — 모서리 받침 · OLED · ToF · 버튼기판", v,
         labels=[((0, -88, 16.5), "OLED + 누름바 (M2 2개)", (-330, -60)),
                 ((5.0, -13, 21), "ToF 포켓 (모서리 접착)", (330, -60)),
                 ((BX[1], -121, 7.9), "버튼기판 (옆 리브에 얹음)\n캡 3개 먼저 넣기", (-330, 80)),
                 ((28.2, -98, 0), "주기판 앞면 모서리 받침", (330, 0))])

    # 7) 단면 (X = -10, 왼쪽 전극봉 중심)
    secs = sorted(p.stem for p in PM.glob("sec_*.stl"))
    items = [load(n) for n in secs]
    v = View(items, az=-90, el=0, W=1100, H=2000)
    save(v.render(items), "07_단면_층구조.png", "단면 (왼쪽 전극봉 중심) — 기판 · 버튼기판 · 헤드 고정부", v,
         labels=[((-10, -5, 17.5), "XIAO + 카메라", (300, -40)),
                 ((-10, -50, -0.8), "주기판 (Z 0 = 부품면)", (300, 0)),
                 ((-10, -121, 8.7), "버튼기판", (300, -40)),
                 ((-10, -115, -4.75), "전극봉 윗부분 통로\n(고정부 위 40mm까지 확인)", (-260, 40)),
                 ((-10, -157, -16), "고정부 + 전극 고정나사\n(케이스 안)", (-260, 120)),
                 ((-10, -88, 20), "OLED", (300, 40))],
         notes="왼쪽이 앞면(화면·버튼), 오른쪽이 뒷면입니다. 회색 막대 = 왼쪽 전극봉.")
    print("done")


if __name__ == "__main__":
    main()
