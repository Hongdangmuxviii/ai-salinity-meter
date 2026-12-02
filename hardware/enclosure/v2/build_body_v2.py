"""AI 염도계 MVP 외장 프레임 v2 — 실제 제작 기판(주기판 60×100, 버튼기판 60×38) 기준.

좌표계 (정면에서 본 기기, 단위 mm):
  X = 오른쪽(+), Y = 위쪽(+), Z = 앞면 방향(+).
  주기판 부품면 = Z 0, 주기판 위쪽 모서리 = Y 0, 주기판 가로 중심 = X 0.
  R7 도면 좌표(x_mm, y_mm, 첫 구멍이 왼쪽·위 2.54) → r7(x, y).

기판은 나사 구멍 위치를 모르므로 '모서리 물림' 방식으로 고정합니다:
  앞케이스 모서리 받침(4×4mm)과 뒷케이스 모서리 기둥 사이에 기판 네 모서리를 끼우고,
  케이스 옆벽 속을 지나는 M3 나사 6개가 두 케이스를 조이면서 기판도 함께 눌러 줍니다.

실행: python build_body_v2.py  (numpy, manifold3d, trimesh 필요)
"""
import json
import math
from pathlib import Path

import numpy as np
import trimesh
from manifold3d import CrossSection, JoinType, Manifold, OpType

OUT = Path(__file__).resolve().parent
SEG = 48

# ================================================================== 실측으로 바꿀 값
BOARD_W, BOARD_H, BOARD_T = 60.0, 100.0, 1.6       # 주기판 (사용자 실측)
BTNB_W, BTNB_H = 60.0, 38.0                         # 버튼기판 (사용자 실측)
# R7 배치가 60×100 기판의 어디에 놓였는지 (첫 구멍 기준 추가 여백). 0 = 왼쪽·위 모서리에 붙음.
GRID_LEFT, GRID_TOP = 17.5 - 17.78, 0.0     # 실측: USB-C가 기판 왼쪽 끝에서 13~22mm (중심 17.5)
# 버튼기판 위 버튼 중심 (버튼기판 중심 기준 X, Y).
# 실측: 왼쪽 버튼 몸체가 왼쪽 끝에서 10mm. 사진: 버튼 사이에 구멍 2열 → 중심 간격 7피치 = 17.78mm.
BTN_PITCH = 7 * 2.54
BTN_LEFT_GAP = 10.0
BTN_ON_BOARD = [(BTN_LEFT_GAP + 6.0 + i * BTN_PITCH - 30.0, 0.0) for i in range(3)]   # -14.0 / 3.78 / 21.56
TACT_W, TACT_H = 12.0, 10.0          # VLT-TSW015 (기판면~액추에이터 끝)
BTNB_LEAD = 2.5                      # 버튼기판 뒷면으로 나온 다리·납땜
CORNER = 4.0                         # 주기판 앞면 모서리 받침 크기 (앞면 모서리는 비어 있음 — 실측 확인)
# 기판 뒷면 모서리에는 전선이 있으므로 뒤쪽은 옆 가장자리 1mm 띠만 누르는 짧은 리브로 받칩니다.
EDGE_RIB_IN = 1.5                    # 벽에서 안쪽으로 튀어나온 길이 (기판 가장자리와 1.0mm 겹침)
MAIN_RIB_YS = [(-8.0, -18.0), (-45.0, -55.0), (-82.0, -92.0)]
# 버튼기판: 왼쪽 가장자리 앞면으로 전선이 나가는 자리(가운데, 아래 7mm)를 피함
BTNB_RIB_YS = [(-103.5, -112.0), (-124.5, -130.5)]
UNDERSIDE_KEEPOUT = 5.0              # 주기판 납땜면 배선 높이 (R7 조건 5mm)

# ================================================================== 외함 기본 치수
WALL = 2.4                           # 앞·뒤·위 벽
SIDE_WALL = 6.0                      # 좌우 벽 (속으로 M3 조립 나사가 지나감)
IN_HALF_W = BOARD_W / 2 + 0.5        # 30.5
OUT_HALF_W = IN_HALF_W + SIDE_WALL   # 36.5 → 폭 73
Z_FRONT_IN = 22.0
Z_FRONT_OUT = Z_FRONT_IN + WALL
Z_BOARD_FRONT, Z_BOARD_BACK = 0.0, -BOARD_T
Z_BACK_IN = -19.5
Z_BACK_OUT = Z_BACK_IN - WALL
Z_SPLIT = Z_BOARD_BACK               # 앞/뒤 케이스 분할면 = 주기판 뒷면
Y_TOP_IN = 0.4
Y_TOP_OUT = Y_TOP_IN + WALL
R_TOP, R_BOT = 6.0, 1.5
EDGE = 0.8
Z_MID = (Z_FRONT_IN + Z_BACK_IN) / 2

# 버튼기판: 주기판 바로 아래, 앞면과 나란히
BTNB_GAP = 2.0
BTNB_Y0 = -BOARD_H - BTNB_GAP                    # 위 모서리 -102
BTNB_Y1 = BTNB_Y0 - BTNB_H                       # 아래 모서리 -140
BTNB_CY = (BTNB_Y0 + BTNB_Y1) / 2                # -121
CAP_GAP = 2.5                                    # 버튼 끝 ~ 앞벽 안쪽 (캡 턱 1.2 + 여유)
BTNB_FRONT_Z = Z_FRONT_IN - CAP_GAP - TACT_H     # 9.5
BTNB_BACK_Z = BTNB_FRONT_Z - BOARD_T             # 7.9
BTN_HOLE_D = 8.2
BTN_CAP_D, BTN_FLANGE_D, BTN_FLANGE_T = 7.8, 11.0, 1.2

# 헤드 어댑터 (capped head v2 상단 고정부와 4점 볼트 공유) — v1과 동일
HEAD_EAR = [(-22.5, -12.0), (-22.5, 12.0), (22.5, -12.0), (22.5, 12.0)]
HEAD_TOP_Z = 47.75
PLATE_T = 6.0
COLLAR_H = 14.0
COLLAR_W, COLLAR_D = 58.0, 38.0
COLLAR_WALL = 2.0
ROD_OPEN = (30.0, 24.0, 0.0, 1.25)
ROD_TOP_ABOVE_HEAD = 40.0          # 확인용: 전극봉이 고정부 윗면 위로 40mm까지 올라와도 닿지 않는지 검사
HOLDER_Z0, HOLDER_H = 29.75, 18.0   # 헤드 상단 고정부(전극 고정나사가 있는 블록) 아래면 높이·두께
ROD_SCREW_Z = 36.75                 # 전극 고정나사 중심 높이 (헤드 좌표)
# 고정부 전체가 케이스 안으로 들어가도록: 케이스 아래 끝 = 고정부 아래면
Y_BOT = BTNB_Y1 - 2.0 - PLATE_T - HOLDER_H     # -166
P0 = Y_BOT + HOLDER_H                          # 어댑터 판 아래면 = 고정부 윗면 -148
P1 = P0 + PLATE_T                              # 어댑터 판 윗면 -142
HEAD_SCREW_Y = P1 + 1.0                        # 헤드 고정 옆 나사 높이 -141
CRADLE_BLOCK_X = (22.5, 28.8)
CRADLE_BLOCK_H = 5.0

M3_CLR, M3_TAP, M2_TAP = 3.4, 2.7, 1.8
NUT_AF, NUT_T = 5.9, 2.8
CASE_SCREW_X = IN_HALF_W + SIDE_WALL / 2         # 33.5 (옆벽 두께 중앙)
CASE_SCREW_YS = (-2.5, -68.0, -134.0)
CASE_TAP_DEPTH = 14.0


def r7(x_mm, y_mm):
    """R7 만능기판 좌표 → 기기 좌표 (X, Y)."""
    return x_mm + GRID_LEFT - BOARD_W / 2, -(y_mm + GRID_TOP)


# XIAO ESP32-S3 Sense: 헤더 열 x 10.16 / 25.40, 행 1~7 (R7 U1)
XIAO_X0, _ = r7(8.88, 0)
XIAO_X1, _ = r7(26.68, 0)
XIAO_Y0, XIAO_Y1 = -20.66 - GRID_TOP, 1.84 - GRID_TOP     # 위쪽 1.84 = USB-C 돌출
XIAO_TOP_Z = 17.5
USB_X, _ = r7(17.78, 0)
USB_Z = 5.1
USB_OPEN_W, USB_OPEN_H = 14.0, 9.0
CAM_X, CAM_Y = USB_X, -10.0 - GRID_TOP            # 가정: 렌즈 중심 = XIAO 중심
# XIAO ESP32S3 Sense 기본 OV2640 렌즈: 초점거리 4.8mm, F2.4 → 입사동 약 2.0mm, 화각 65° (Seeed 포럼 사양).
# 65°를 대각으로 보면 가로 54°·세로 42°. 여유를 두어 가로 60°·세로 46°로 창을 계산합니다.
CAM_HFOV, CAM_VFOV = 60.0, 46.0
LENS_AP = 2.0                        # 렌즈 입사동 지름 (4.8mm / F2.4)
CAM_POS_TOL = 1.5                    # 렌즈 위치 오차 여유 (창 전체 폭에 더함)

# ToF (SparkFun SEN-19013, 12.7×25.4) — 카메라 오른쪽
TOF_X, TOF_Y = CAM_X + 17.2, -13.0
TOF_W, TOF_H = 12.7, 25.4
TOF_AP_W, TOF_AP_H = 9.0, 7.0
TOF_RELIEF = 0.8

# OLED 0.91" 128×32 (38×12) — 버튼 바로 위
OLED_X, OLED_Y = 0.0, -88.0
OLED_W, OLED_H, OLED_T = 38.0, 12.0, 3.5
OLED_WIN_W, OLED_WIN_H = 26.0, 8.5
OLED_BOSS_X = 23.0

# 뒷케이스 배치
# 배터리·전원 스위치(Pololu)는 실물에서 빠짐 → USB 전원 전용
ADS = dict(w=32.0, h=32.0, x=-9.0, y=BTNB_CY)              # DFR0553 (버튼기판 뒤)
ADS_STACK = 22.5                                            # 기판 위 핀헤더+암소켓+전선 꺾임
# ONE005 액티브 부저 모듈 (one-stop 17838): 기판 24×21mm, 고정 구멍 있음, 원통 부저 + 3핀(GND/VCC/S).
# 핀 쪽 모서리를 위(+Y)로 둠 → 암소켓·전선이 위쪽 빈 공간으로 나감. 부저 원통 중심 = 소리구멍.
BUZ = dict(x=0.0, y=-87.0, w=24.0, h=21.0, can_d=12.0, can_h=9.5, off=3.5)   # off: 원통 중심 ↔ 기판 중심(아래쪽으로)
SM_BAY = dict(x=19.0, y0=-136.0, y1=-104.0)                 # 헤드 SM2·SM4 커넥터 자리 (버튼기판 뒤 오른쪽)


# ------------------------------------------------------------------ 기본 도형
def box(x0, x1, y0, y1, z0, z1):
    x0, x1 = min(x0, x1), max(x0, x1)
    y0, y1 = min(y0, y1), max(y0, y1)
    z0, z1 = min(z0, z1), max(z0, z1)
    return Manifold.cube((x1 - x0, y1 - y0, z1 - z0)).translate((x0, y0, z0))


def cyl_z(x, y, z0, z1, d, seg=SEG):
    return Manifold.cylinder(z1 - z0, d / 2, d / 2, seg).translate((x, y, z0))


def cyl_x(x0, x1, y, z, d, seg=SEG):
    return Manifold.cylinder(x1 - x0, d / 2, d / 2, seg).rotate((0, 90, 0)).translate((x0, y, z))


def cyl_y(y0, y1, x, z, d, seg=SEG):
    return Manifold.cylinder(y1 - y0, d / 2, d / 2, seg).rotate((-90, 0, 0)).translate((x, y0, z))


def rrect_cs(w, h, r, cx=0.0, cy=0.0):
    r = min(r, w / 2 - 0.01, h / 2 - 0.01)
    cs = CrossSection.square((w - 2 * r, h - 2 * r), center=True)
    return cs.offset(r, JoinType.Round, circular_segments=SEG).translate((cx, cy))


def rrect_z(cx, cy, w, h, r, z0, z1):
    return Manifold.extrude(rrect_cs(w, h, r), z1 - z0).translate((cx, cy, z0))


def outline_cs(inset=0.0):
    """정면 외곽: 위쪽 모서리 R_TOP, 아래쪽 R_BOT."""
    def arc(cx, cy, r, a0, a1, n=24):
        return [(cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a)))
                for a in np.linspace(a0, a1, n)]
    hw, yt, yb = OUT_HALF_W, Y_TOP_OUT, Y_BOT
    pts = []
    pts += arc(hw - R_BOT, yb + R_BOT, R_BOT, -90, 0)
    pts += arc(hw - R_TOP, yt - R_TOP, R_TOP, 0, 90)
    pts += arc(-hw + R_TOP, yt - R_TOP, R_TOP, 90, 180)
    pts += arc(-hw + R_BOT, yb + R_BOT, R_BOT, 180, 270)
    cs = CrossSection([pts])
    if inset:
        cs = cs.offset(-inset, JoinType.Round, circular_segments=SEG)
    return cs


def cavity_cs(grow=0.0):
    """내부 공간 (아래쪽은 헤드 어댑터 자리로 열림)."""
    y0, y1 = Y_BOT - 10.0, Y_TOP_IN
    w, h = 2 * IN_HALF_W + 2 * grow, (y1 - y0) + 2 * grow
    return rrect_cs(w, h, 0.5 + max(grow, 0), 0.0, (y0 + y1) / 2)


def prism(cs, z0, z1):
    return Manifold.extrude(cs, z1 - z0).translate((0, 0, z0))


def union(ms):
    ms = [m for m in ms if m is not None]
    return Manifold.batch_boolean(ms, OpType.Add) if ms else Manifold()


def tie_arch(cx, cy, along, z_floor):
    """케이블타이 고리 (바닥에 붙은 아치). along='x' 면 타이가 X 방향으로 지나감."""
    a = box(cx - 3, cx + 3, cy - 3, cy + 3, z_floor, z_floor + 4.2)
    if along == "x":
        a = a - box(cx - 3.1, cx + 3.1, cy - 2.3, cy + 2.3, z_floor - 0.1, z_floor + 2.2)
    else:
        a = a - box(cx - 2.3, cx + 2.3, cy - 3.1, cy + 3.1, z_floor - 0.1, z_floor + 2.2)
    return a


def corners(x_half, y_top, y_bot, size):
    """기판 네 모서리 물림 사각형 (x0, x1, y0, y1) 목록."""
    out = []
    for sx in (-1, 1):
        for yt, sy in ((y_top, -1), (y_bot, +1)):
            out.append((sx * (x_half - size), sx * (IN_HALF_W - 0.1), yt, yt + sy * size))
    return out


MAIN_CORNERS = corners(BOARD_W / 2, 0.0, -BOARD_H, CORNER)


def edge_ribs(y_ranges, z0, z1):
    out = []
    for sx in (-1, 1):
        for ya, yb in y_ranges:
            out.append(box(sx * (IN_HALF_W - EDGE_RIB_IN), sx * (IN_HALF_W - 0.1), ya, yb, z0, z1))
    return out


# ------------------------------------------------------------------ 외함 몸통
def shell_solid():
    outer = Manifold.batch_hull([
        prism(outline_cs(EDGE), Z_BACK_OUT, Z_FRONT_OUT),
        prism(outline_cs(), Z_BACK_OUT + EDGE, Z_FRONT_OUT - EDGE),
    ])
    inner = prism(cavity_cs(), Z_BACK_IN, Z_FRONT_IN)
    return outer - inner


def front_shell():
    s = shell_solid() ^ box(-60, 60, Y_BOT - 10, 20, Z_SPLIT, 40)
    # 맞물림 혀 (내부 공간 바로 바깥 1.0mm, 뒷케이스 홈으로 2mm 들어감)
    lip = prism(cavity_cs(1.0) - cavity_cs(0.0), Z_SPLIT - 2.0, Z_SPLIT + 0.01)
    lip = lip - box(-IN_HALF_W - 2, IN_HALF_W + 2, Y_BOT - 20, Y_BOT + 4, -40, 40)
    s = s + lip

    adds, cuts = [], []
    # 주기판 모서리 받침 (부품면을 Z0에 맞춤)
    for x0, x1, y0, y1 in MAIN_CORNERS:
        adds.append(box(x0, x1, y0, y1, Z_BOARD_FRONT, Z_FRONT_IN + 0.1))
    # 주기판 아래 / 버튼기판 위·아래 멈춤턱 (상하 위치 고정)
    for sx in (-1, 1):
        adds.append(box(sx * 22.0, sx * (IN_HALF_W - 0.1), -BOARD_H - 0.2, BTNB_Y0 + 0.2, Z_SPLIT, Z_FRONT_IN + 0.1))
        adds.append(box(sx * 26.0, sx * (IN_HALF_W - 0.1), BTNB_Y1 - 0.2, BTNB_Y1 - 1.8, BTNB_BACK_Z - 0.5, Z_FRONT_IN + 0.1))
    # 버튼기판 앞면 받침: 옆 가장자리 1mm 띠만 닿는 짧은 리브
    adds += edge_ribs(BTNB_RIB_YS, BTNB_FRONT_Z, Z_FRONT_IN + 0.1)
    # 헤드 고정부 고정나사 머리가 지나가는 홈 (앞벽 안쪽, 아래가 열림): 온도센서 나사
    cuts.append(box(-5.5, 5.5, Y_BOT - 1, Y_BOT + 14, Z_FRONT_IN - 0.1, Z_FRONT_IN + 1.0))

    # 카메라 창: 시야각을 가리지 않게 바깥으로 넓어지는 사각 창
    def cam_open(z):
        d = z - XIAO_TOP_Z
        w = LENS_AP + 2 * d * math.tan(math.radians(CAM_HFOV / 2)) + CAM_POS_TOL
        h = LENS_AP + 2 * d * math.tan(math.radians(CAM_VFOV / 2)) + CAM_POS_TOL
        return w, h
    wi, hi = cam_open(Z_FRONT_IN)
    wo, ho = cam_open(Z_FRONT_OUT)
    cuts.append(Manifold.batch_hull([
        rrect_z(CAM_X, CAM_Y, wi, hi, 1.0, Z_FRONT_IN - 0.6, Z_FRONT_IN - 0.5),
        rrect_z(CAM_X, CAM_Y, wo, ho, 1.0, Z_FRONT_OUT + 0.5, Z_FRONT_OUT + 0.6),
    ]))

    # ToF: 센서 구멍 + 보드 앞면 부품 여유 홈 + 네 모서리 L자 리브
    cuts.append(rrect_z(TOF_X, TOF_Y, TOF_AP_W, TOF_AP_H, 1.5, Z_FRONT_IN - 1, Z_FRONT_OUT + 1))
    cuts.append(box(TOF_X - TOF_W / 2 + 1.2, TOF_X + TOF_W / 2 - 1.2,
                    TOF_Y - TOF_H / 2 + 1.2, TOF_Y + TOF_H / 2 - 1.2,
                    Z_FRONT_IN - TOF_RELIEF, Z_FRONT_IN + 0.01))
    pw, ph = TOF_W + 0.5, TOF_H + 0.5
    for sx in (-1, 1):
        for sy in (-1, 1):
            cx, cy = TOF_X + sx * pw / 2, TOF_Y + sy * ph / 2
            adds.append(box(cx, cx + sx * 1.2, cy - sy * 4, cy + sy * 1.2, Z_FRONT_IN - 3.0, Z_FRONT_IN + 0.1))
            adds.append(box(cx - sx * 4, cx + sx * 1.2, cy, cy + sy * 1.2, Z_FRONT_IN - 3.0, Z_FRONT_IN + 0.1))

    # OLED: 표시창 + 포켓 리브 + 누름바 보스 2개(M2)
    cuts.append(Manifold.batch_hull([
        rrect_z(OLED_X, OLED_Y, OLED_WIN_W, OLED_WIN_H, 1.0, Z_FRONT_IN - 0.5, Z_FRONT_IN - 0.4),
        rrect_z(OLED_X, OLED_Y, OLED_WIN_W + 2.4, OLED_WIN_H + 2.4, 1.5, Z_FRONT_OUT + 0.4, Z_FRONT_OUT + 0.5),
    ]))
    ow, oh = OLED_W + 0.6, OLED_H + 0.6
    for sx in (-1, 1):
        x0 = OLED_X + sx * ow / 2
        adds.append(box(x0, x0 + sx * 1.2, OLED_Y - oh / 2, OLED_Y + oh / 2, Z_FRONT_IN - OLED_T, Z_FRONT_IN + 0.1))
    for sy in (-1, 1):
        y0 = OLED_Y + sy * oh / 2
        adds.append(box(OLED_X - 8, OLED_X + 8, y0, y0 + sy * 1.2, Z_FRONT_IN - OLED_T, Z_FRONT_IN + 0.1))
    for sx in (-1, 1):
        adds.append(cyl_z(OLED_X + sx * OLED_BOSS_X, OLED_Y, Z_FRONT_IN - OLED_T, Z_FRONT_IN + 0.1, 5.0))
        cuts.append(cyl_z(OLED_X + sx * OLED_BOSS_X, OLED_Y, Z_FRONT_IN - OLED_T - 0.1, Z_FRONT_IN - 0.6, M2_TAP, 20))

    # 버튼 구멍 (버튼기판 위 버튼 위치)
    for bx, by in BTN_ON_BOARD:
        x, y = bx, BTNB_CY + by
        cuts.append(cyl_z(x, y, Z_FRONT_IN - 1, Z_FRONT_OUT + 1, BTN_HOLE_D))
        cuts.append(cyl_z(x, y, Z_FRONT_OUT - 0.6, Z_FRONT_OUT + 0.1, BTN_HOLE_D + 1.2))

    # USB-C 개구 (위쪽 벽)
    cuts.append(box(USB_X - USB_OPEN_W / 2, USB_X + USB_OPEN_W / 2, Y_TOP_IN - 1, Y_TOP_OUT + 1,
                    USB_Z - USB_OPEN_H / 2, USB_Z + USB_OPEN_H / 2))

    # 헤드 어댑터 고정 옆 나사 (좌우 벽)
    for sx in (-1, 1):
        cuts.append(cyl_x(-OUT_HALF_W - 1, OUT_HALF_W + 1, HEAD_SCREW_Y, Z_MID, M3_CLR, 24))
        xo = sx * OUT_HALF_W
        cuts.append(cyl_x(xo - 1.0, xo + 0.1, HEAD_SCREW_Y, Z_MID, 6.2, 24) if sx > 0
                    else cyl_x(xo - 0.1, xo + 1.0, HEAD_SCREW_Y, Z_MID, 6.2, 24))

    # 케이스 조립 나사 (옆벽 속, 뒤에서 앞으로, 앞케이스는 자가탭)
    for sx in (-1, 1):
        for y in CASE_SCREW_YS:
            cuts.append(cyl_z(sx * CASE_SCREW_X, y, Z_SPLIT - 3, Z_SPLIT + CASE_TAP_DEPTH, M3_TAP, 24))

    s = s + union(adds)
    for c in cuts:
        s = s - c
    s = s ^ box(-60, 60, Y_BOT - 10, 20, Z_SPLIT - 2.1, Z_FRONT_OUT)
    return s


def back_shell():
    s = shell_solid() ^ box(-60, 60, Y_BOT - 10, 20, -40, Z_SPLIT)
    s = s - prism(cavity_cs(1.2) - cavity_cs(-0.1), Z_SPLIT - 2.2, Z_SPLIT + 0.1)   # 혀가 들어가는 홈
    adds, cuts = [], []
    # 주기판 뒷면 받침: 옆 가장자리 1mm 띠만 누르는 리브 (뒷면 모서리 전선 회피)
    adds += edge_ribs(MAIN_RIB_YS, Z_BACK_IN - 0.1, Z_BOARD_BACK)
    # 버튼기판 뒷면 받침 (버튼 누르는 힘을 받음)
    adds += edge_ribs(BTNB_RIB_YS, Z_BACK_IN - 0.1, BTNB_BACK_Z)
    # 헤드 전극 고정나사 머리가 지나가는 홈 (뒷벽 안쪽, 아래가 열림)
    for sx in (-1, 1):
        cuts.append(box(sx * 4.5, sx * 15.5, Y_BOT - 1, Y_BOT + 14, Z_BACK_IN - 1.0, Z_BACK_IN + 0.1))
    # 케이스 조립 나사 구멍 (뒷면에서 머리가 닿음)
    for sx in (-1, 1):
        for y in CASE_SCREW_YS:
            cuts.append(cyl_z(sx * CASE_SCREW_X, y, Z_BACK_OUT - 1, Z_SPLIT + 1, M3_CLR, 24))
            cuts.append(cyl_z(sx * CASE_SCREW_X, y, Z_BACK_OUT - 1, Z_BACK_OUT + 0.4, 6.2, 32))  # 머리 자리 0.4

    # ADS1115 트레이 (버튼기판 뒤). 타이 대신: 트레이 벽이 옆 이동을 막고, 바닥은 양면 폼테이프,
    # 위로는 핀헤더+소켓 끝이 버튼기판 뒷면에 거의 닿아(약 0.8mm) 들뜨지 못함.
    aw = ADS["w"] + 1.0
    tray = rrect_z(ADS["x"], ADS["y"], aw + 3.2, aw + 3.2, 1.0, Z_BACK_IN - 0.1, Z_BACK_IN + 3.0) - \
        rrect_z(ADS["x"], ADS["y"], aw, aw, 0.5, Z_BACK_IN - 1, Z_BACK_IN + 4)
    tray = tray - box(ADS["x"] + 4, ADS["x"] + 12, ADS["y"] - 40, ADS["y"] + 40, Z_BACK_IN - 1, Z_BACK_IN + 4)  # 손가락으로 빼는 틈
    adds.append(tray)
    # 부저: 소리 구멍 7개 + 좌우 타이 고리 2개 (타이 1개가 왼쪽 고리 → 부저 위 → 오른쪽 고리로 지나감)
    for dx, dy in [(0, 0)] + [(3.2 * math.cos(math.radians(a)), 3.2 * math.sin(math.radians(a))) for a in range(0, 360, 60)]:
        cuts.append(cyl_z(BUZ["x"] + dx, BUZ["y"] + dy, Z_BACK_OUT - 1, Z_BACK_IN + 1, 1.8, 16))
    for sx in (-1, 1):
        adds.append(tie_arch(BUZ["x"] + sx * (BUZ["w"] / 2 + 4.0), BUZ["y"], "x", Z_BACK_IN))
    # 헤드 SM 커넥터 자리: 타이 고리 2개
    for y in (SM_BAY["y0"] + 6, SM_BAY["y1"] - 6):
        adds.append(tie_arch(SM_BAY["x"], y, "x", Z_BACK_IN))
    s = s + union(adds)
    for c in cuts:
        s = s - c
    return s


# ------------------------------------------------------------------ 헤드 어댑터
def head_xy_to_device(x, y):
    """헤드 v2 좌표 (x, y) → 기기 (X, Z).
    v2에서는 전극봉(y-)을 뒤쪽, 온도센서(y+)를 앞쪽으로 둡니다. 전극봉 윗부분이
    버튼기판 뒤 빈 통로(Z -7~-2)로 올라가 버튼기판과 부딪히지 않게 하기 위함입니다."""
    return x, Z_MID + y


def head_adapter():
    """헤드 받침판: 헤드 고정부 윗면에 볼트 4개로 붙고, 고정부째 케이스 안으로 들어갑니다.
    좌우 블록의 너트에 본체 옆 나사가 체결됩니다."""
    cx_open, cz_open = head_xy_to_device(ROD_OPEN[2], ROD_OPEN[3])

    def xz_rrect(w, d, r, cx, cz, y0, y1):
        m = Manifold.extrude(rrect_cs(w, d, r), y1 - y0).rotate((-90, 0, 0))
        return m.translate((cx, y0, cz))

    plate = xz_rrect(COLLAR_W, COLLAR_D, 2.0, 0, Z_MID, P0, P1)
    plate = plate - xz_rrect(ROD_OPEN[0], ROD_OPEN[1], 4.0, cx_open, cz_open, P0 - 1, P1 + 1)
    for hx, hy in HEAD_EAR:
        X, Z = head_xy_to_device(hx, hy)
        plate = plate - cyl_y(P0 - 1, P1 + 1, X, Z, M3_CLR, 24)
    # 전극선 통로 (뒤쪽 가장자리, 전극 고정나사 위)
    for sx in (-1, 1):
        plate = plate - box(sx * 6.5, sx * 13.5, P0 - 1, P1 + 1, Z_MID - COLLAR_D / 2 - 1, Z_MID - COLLAR_D / 2 + 3.0)
    a = plate
    bx0, bx1 = CRADLE_BLOCK_X
    for sx in (-1, 1):
        a = a + box(sx * bx0, sx * bx1, P1 - 0.1, P1 + CRADLE_BLOCK_H, Z_MID - 5.5, Z_MID + 5.5)
        a = a - (cyl_x(-(bx1 + 1), bx1 + 1, HEAD_SCREW_Y, Z_MID, M3_CLR, 24) ^ box(sx * (bx0 - 1), sx * (bx1 + 1), -400, 0, -50, 50))
        r = NUT_AF / 2 / math.cos(math.radians(30))
        nut = Manifold.cylinder(NUT_T + 0.3, r + 0.1, r + 0.1, 6).rotate((0, 0, 30)).rotate((0, 90, 0))
        nx = bx0 + 0.5
        nut = nut.translate((nx if sx > 0 else -nx - NUT_T - 0.3, HEAD_SCREW_Y, Z_MID))
        bb = nut.bounding_box()
        chan = box(bb[0], bb[3], HEAD_SCREW_Y, P1 + CRADLE_BLOCK_H + 1,
                   Z_MID - NUT_AF / 2 - 0.15, Z_MID + NUT_AF / 2 + 0.15)
        a = a - nut - chan
    return a


# ------------------------------------------------------------------ 소형 인쇄 부품
def oled_clamp():
    bar = rrect_z(0, 0, 2 * OLED_BOSS_X + 7.0, 7.0, 2.0, 0, 2.0)
    for sx in (-1, 1):
        bar = bar - cyl_z(sx * OLED_BOSS_X, 0, -1, 3, 2.4, 20)
    return bar


def button_cap():
    cap_len = Z_FRONT_OUT + 1.0 - (Z_FRONT_IN - CAP_GAP + 0.2)
    return cyl_z(0, 0, 0, BTN_FLANGE_T, BTN_FLANGE_D) + cyl_z(0, 0, 0, cap_len, BTN_CAP_D)


def fit_coupon():
    """자가탭 구멍 3종 · M3 너트 홈 · 버튼 구멍 · 기판 홈(1.6mm 기판 끼움 확인)."""
    blk = box(0, 56, 0, 14, 0, 10)
    for i, d in enumerate((2.5, 2.7, 2.9)):
        blk = blk - cyl_z(5 + 7 * i, 7, 2, 11, d, 24)
    blk = blk - cyl_z(28, 7, -1, 11, M3_CLR, 24)
    r = NUT_AF / 2 / math.cos(math.radians(30))
    blk = blk - Manifold.cylinder(NUT_T + 0.3, r, r, 6).translate((28, 7, 10 - NUT_T - 0.2))
    blk = blk - cyl_z(38, 7, -1, 11, BTN_HOLE_D, 32)
    blk = blk - box(46, 54, -1, 15, 10 - 0.5, 11)            # 0.5 깊이 = 기판 옆 여유 확인용 단
    return blk


# ------------------------------------------------------------------ 확인용 부품 모형
def nw_box(x0, x1, y):
    X0, Y = r7(x0, y)
    X1, _ = r7(x1, y)
    return box(X0 - 1.3, X1 + 1.3, Y - 3.5, Y + 1.5, 0, 14.0)


def dummies():
    d = {}
    d["board"] = box(-BOARD_W / 2, BOARD_W / 2, -BOARD_H, 0, Z_BOARD_BACK, Z_BOARD_FRONT)
    d["board_underside"] = box(-BOARD_W / 2 + CORNER + 0.5, BOARD_W / 2 - CORNER - 0.5, -BOARD_H + CORNER + 0.5,
                               -CORNER - 0.5, Z_BOARD_BACK - UNDERSIDE_KEEPOUT, Z_BOARD_BACK)
    d["xiao_sense"] = box(XIAO_X0, XIAO_X1, XIAO_Y0, -0.34, 0, XIAO_TOP_Z) + \
        box(USB_X - 4.5, USB_X + 4.5, -0.34, XIAO_Y1, USB_Z - 1.6, USB_Z + 1.6)
    cx, cy = r7(31.75, 10.16)
    d["cap_C5"] = cyl_z(cx, cy, 0, 12.5, 6.3)
    conns = {"P_BAT": (30.48, 33.02, 22.86), "P_SW": (40.64, 45.72, 22.86), "P_B1": (30.48, 33.02, 30.48),
             "J4": (7.62, 15.24, 27.94), "J5": (38.1, 45.72, 7.62), "J6": (38.1, 45.72, 15.24),
             "J7": (7.62, 15.24, 63.5), "J8": (38.1, 45.72, 73.66), "J9": (7.62, 12.7, 76.2),
             "J2": (7.62, 10.16, 83.82), "J3": (25.4, 30.48, 83.82), "J10": (38.1, 45.72, 30.48)}
    for k, v in conns.items():
        d["nw_" + k] = nw_box(*v)
    d["oled"] = box(OLED_X - OLED_W / 2, OLED_X + OLED_W / 2, OLED_Y - OLED_H / 2, OLED_Y + OLED_H / 2,
                    Z_FRONT_IN - OLED_T, Z_FRONT_IN)
    d["oled_sockets"] = box(OLED_X - OLED_W / 2 + 0.5, OLED_X - OLED_W / 2 + 3.0, OLED_Y - 5.5, OLED_Y + 5.5,
                            4.5, Z_FRONT_IN - OLED_T)
    d["tof"] = box(TOF_X - TOF_W / 2, TOF_X + TOF_W / 2, TOF_Y - TOF_H / 2, TOF_Y + TOF_H / 2,
                   Z_FRONT_IN - 1.0, Z_FRONT_IN)
    d["tof_qwiic_plug"] = box(TOF_X - 4, TOF_X + 4, TOF_Y - 3, TOF_Y + 3, Z_FRONT_IN - 7.5, Z_FRONT_IN - 1.0)
    d["btn_board"] = box(-BTNB_W / 2, BTNB_W / 2, BTNB_Y1, BTNB_Y0, BTNB_BACK_Z, BTNB_FRONT_Z)
    for i, (bx, by) in enumerate(BTN_ON_BOARD):
        x, y = bx, BTNB_CY + by
        d[f"tact{i+1}"] = box(x - TACT_W / 2, x + TACT_W / 2, y - TACT_W / 2, y + TACT_W / 2,
                              BTNB_FRONT_Z, BTNB_FRONT_Z + 4.0) + \
            cyl_z(x, y, BTNB_FRONT_Z + 4.0, BTNB_FRONT_Z + TACT_H, 6.5)
        d[f"tact{i+1}_leads"] = box(x - TACT_W / 2, x + TACT_W / 2, y - TACT_W / 2, y + TACT_W / 2,
                                    BTNB_BACK_Z - BTNB_LEAD, BTNB_BACK_Z)
    ax, ay = ADS["x"], ADS["y"]
    d["ads1115"] = box(ax - 16, ax + 16, ay - 16, ay + 16, Z_BACK_IN, Z_BACK_IN + 1.6) + \
        box(ax - 14, ax - 6, ay - 12, ay + 12, Z_BACK_IN + 1.6, Z_BACK_IN + 1.6 + ADS_STACK)
    by = BUZ["y"] + BUZ["off"]
    d["buzzer"] = box(BUZ["x"] - BUZ["w"] / 2, BUZ["x"] + BUZ["w"] / 2, by - BUZ["h"] / 2, by + BUZ["h"] / 2,
                      Z_BACK_IN + 0.5, Z_BACK_IN + 2.1) + \
        cyl_z(BUZ["x"], BUZ["y"], Z_BACK_IN + 2.1, Z_BACK_IN + 2.1 + BUZ["can_h"], BUZ["can_d"]) + \
        box(BUZ["x"] - 5, BUZ["x"] + 5, by + BUZ["h"] / 2, by + BUZ["h"] / 2 + 17, Z_BACK_IN + 0.5, Z_BACK_IN + 5.5)  # 핀+암소켓+전선 꺾임
    d["sm_connectors"] = box(SM_BAY["x"] - 6.5, SM_BAY["x"] + 6.5, SM_BAY["y0"] + 4, SM_BAY["y1"] - 4,
                             Z_BACK_IN + 4.5, Z_BACK_IN + 12.5)
    d["antenna"] = box(IN_HALF_W - 1.0, IN_HALF_W, -60, -22, 6, 16)
    screws = []
    for sx in (-1, 1):
        for y in CASE_SCREW_YS:
            screws.append(cyl_z(sx * CASE_SCREW_X, y, Z_BACK_OUT + 0.4 - 30.0 + 30.0, Z_BACK_OUT + 0.4 + 30.0, 3.0, 16))
    d["case_screws"] = union(screws)
    return d


def head_parts():
    """capped head v2 STL을 기기 좌표로 배치 (미리보기·간섭 확인용)."""
    base = OUT / "head_v2_ref"
    parts = {}
    if not base.exists():
        return parts
    shift = Y_BOT - HOLDER_Z0          # 고정부 아래면 = 케이스 아래 끝

    def place(m, z_off):
        # (x,y,z) -> (x, z, -y) 후 Z 반전 대신 Y축 기준 180° 회전 없이 거울 없는 변환:
        # X축 -90° 회전 = (x, z, -y), 이어서 Y축 180° 회전 = (-x, z, y)  → 좌우만 바뀌므로 헤드가 대칭이면 무방
        m = m.translate((0, 0, z_off)).rotate((-90, 0, 0)).rotate((0, 180, 0))
        return m.translate((0, shift, Z_MID))

    def load(name):
        t = trimesh.load(base / name)
        from manifold3d import Mesh
        return Manifold(Mesh(vert_properties=np.asarray(t.vertices, np.float32),
                             tri_verts=np.asarray(t.faces, np.uint32)))
    parts["head_retainer"] = place(load("seal_retainer.stl"), 0.0)
    cap = load("cap_core.stl").rotate((180, 0, 0)).translate((0, 0, 25.0))
    parts["head_cap"] = place(cap, 4.0)
    parts["head_holder"] = place(load("holder.stl"), 29.75)
    rods = Manifold()
    rod_top = HEAD_TOP_Z + ROD_TOP_ABOVE_HEAD
    for (x, y, dd, top) in [(-10, -6, 5.0, rod_top), (10, -6, 5.0, rod_top), (0, 8, 6.0, 40.0)]:
        rods = rods + cyl_z(x, y, -10.0, top, dd, 24)
    rods = rods + cyl_z(0, 8, 40.0, HEAD_TOP_Z + PLATE_T, 4.0, 16)   # 온도센서 케이블 시작부 (이후는 휘어짐)
    parts["head_rods"] = place(rods, 0.0)
    bolts = Manifold()
    for hx, hy in HEAD_EAR:
        bolts = bolts + cyl_z(hx, hy, HEAD_TOP_Z + PLATE_T - 30.0, HEAD_TOP_Z + PLATE_T, 3.0, 16) + \
            cyl_z(hx, hy, HEAD_TOP_Z + PLATE_T, HEAD_TOP_Z + PLATE_T + 3.0, 5.5, 24)
    parts["head_bolts"] = place(bolts, 0.0)
    # 전극 고정나사 머리 + 전선 (전극: 고정부 y- 면, 온도센서: y+ 면), 머리 Ø5.5 × 2.4 + 전선 1mm
    hs = Manifold()
    for x, face in ((-10, -1), (10, -1), (0, 1)):
        y0 = face * 17.0
        hs = hs + box(x - 2.75, x + 2.75, y0, y0 + face * 3.4, ROD_SCREW_Z - 2.75, ROD_SCREW_Z + 2.75)
    parts["head_rod_screws"] = place(hs, 0.0)
    return parts


# ------------------------------------------------------------------ 내보내기
def to_trimesh(m):
    mesh = m.to_mesh()
    v = np.asarray(mesh.vert_properties)[:, :3]
    f = np.asarray(mesh.tri_verts)
    return trimesh.Trimesh(v, f, process=False)


def export(m, name, print_rot=None):
    if print_rot is not None:
        m = m.rotate(print_rot)
    lo = np.array(m.bounding_box()[:3])
    hi = np.array(m.bounding_box()[3:])
    m = m.translate((-(lo[0] + hi[0]) / 2, -(lo[1] + hi[1]) / 2, -lo[2]))
    t = to_trimesh(m)
    t.export(OUT / name)
    return t


# 같은 부품끼리·의도된 접촉은 간섭 검사에서 제외
SKIP_PAIRS = [{"board", "xiao_sense"}, {"board", "board_underside"}, {"btn_board", "tact1_leads"},
              {"btn_board", "tact2_leads"}, {"btn_board", "tact3_leads"}]


def main():
    parts = {
        "body_front": front_shell(),
        "body_back": back_shell(),
        "head_adapter": head_adapter(),
        "oled_clamp": oled_clamp(),
        "button_cap": button_cap(),
        "fit_coupon": fit_coupon(),
    }
    report = {}
    rots = {"body_front": (180, 0, 0), "body_back": None, "head_adapter": (90, 0, 0),
            "oled_clamp": None, "button_cap": None, "fit_coupon": None}
    for k, m in parts.items():
        t = export(m, f"{k}.stl", rots[k])
        report[k] = {"watertight": bool(t.is_watertight), "volume_cm3": round(t.volume / 1000, 2),
                     "bbox_mm": [round(float(x), 1) for x in t.extents], "triangles": len(t.faces)}

    dm = dummies()
    dm.update(head_parts())
    bodies = {k: parts[k] for k in ("body_front", "body_back", "head_adapter")}
    clashes = []
    for bn, bm in bodies.items():
        for dn, dmm in dm.items():
            if dn == "case_screws":
                continue
            v = (bm ^ dmm).volume()
            if v > 0.5:
                clashes.append((bn, dn, round(v, 1)))
    names = list(dm)
    for i, a in enumerate(names):
        for b in names[i + 1:]:
            if {a, b} in SKIP_PAIRS or (a.startswith("head_") and b.startswith("head_")):
                continue
            v = (dm[a] ^ dm[b]).volume()
            if v > 0.5:
                clashes.append((a, b, round(v, 1)))
    report["front_back_overlap_mm3"] = round((bodies["body_front"] ^ bodies["body_back"]).volume(), 2)
    report["adapter_body_overlap_mm3"] = round(((bodies["body_front"] + bodies["body_back"]) ^ bodies["head_adapter"]).volume(), 2)
    report["clashes"] = clashes
    tot = bodies["body_front"] + bodies["body_back"]
    bb = tot.bounding_box()
    report["assembled_body_bbox_mm"] = [round(bb[3] - bb[0], 1), round(bb[4] - bb[1], 1), round(bb[5] - bb[2], 1)]
    report["camera_tof_center_distance_mm"] = round(math.hypot(TOF_X - CAM_X, TOF_Y - CAM_Y), 1)
    report["case_screw"] = f"M3x30 x{2 * len(CASE_SCREW_YS)} (thread engagement {round(30 - (Z_SPLIT - Z_BACK_OUT) + 0.4, 1)} mm)"
    (OUT / "build_report.json").write_text(json.dumps(report, ensure_ascii=False, indent=1))
    print(json.dumps(report, ensure_ascii=False, indent=1))

    prev = OUT / "_preview_meshes"
    prev.mkdir(exist_ok=True)
    for k, m in {**bodies, **dm}.items():
        to_trimesh(m).export(prev / f"{k}.stl")
    to_trimesh(oled_clamp().translate((OLED_X, OLED_Y, Z_FRONT_IN - OLED_T - 2.0))).export(prev / "oled_clamp.stl")
    caps = union([button_cap().translate((bx, BTNB_CY + by, Z_FRONT_IN - CAP_GAP + 0.2)) for bx, by in BTN_ON_BOARD])
    to_trimesh(caps).export(prev / "button_caps.stl")
    # 단면도용: X = -10 (왼쪽 전극봉 중심) 에서 자른 왼쪽 절반
    cut = box(-80, -10.0, -400, 60, -60, 60)
    allm = {**bodies, **dm, "button_caps": caps}
    for k, m in allm.items():
        if k in ("board_underside", "case_screws"):
            continue
        c = m ^ cut
        if c.volume() > 0.01:
            to_trimesh(c).export(prev / f"sec_{k}.stl")


if __name__ == "__main__":
    main()
