# Crew Watch 워치페이스(WFF v2) 생성기: 450x450 기준
# 사용법: python3 watchface/generate_watchface.py  → src/main/res/raw/watchface.xml 다시 만듦
import itertools, os
_ids = itertools.count()
C = 225
CY, AMB, MAG, WHT, GRY, DIM, GRN, RED = "#FF4FD1E8", "#FFFFB547", "#FFE86BFF", "#FFF2F2F2", "#FFA6A6AD", "#FF8A8A92", "#FF8FE388", "#FFFF7A7A"
PKG = "com.flysmart.crewwatch"
STYLES = ["band", "board", "next"]

def font(size, color, inner, weight="NORMAL"):
    return f'<Font family="SYNC_TO_DEVICE" size="{size}" color="{color}" weight="{weight}">{inner}</Font>'

def tmpl(fmt, *exprs):
    ps = "".join(f'<Parameter expression="{e}"/>' for e in exprs)
    return f"<Template>{fmt}{ps}</Template>"

def text(x, y, w, h, size, color, inner, weight="NORMAL", align="CENTER", ambient_alpha=None):
    v = f'<Variant mode="AMBIENT" target="alpha" value="{ambient_alpha}"/>' if ambient_alpha is not None else ""
    return (f'<PartText x="{x}" y="{y}" width="{w}" height="{h}">{v}'
            f'<Text align="{align}" ellipsis="TRUE">{font(size, color, inner, weight)}</Text></PartText>')

def ctext(r, start, end, size, color, inner, direction="CLOCKWISE", weight="BOLD"):
    d = 2 * r
    return (f'<PartText x="0" y="0" width="450" height="450">'
            f'<TextCircular centerX="{C}" centerY="{C}" width="{d}" height="{d}" startAngle="{start}" endAngle="{end}" '
            f'direction="{direction}" align="CENTER" ellipsis="TRUE">{font(size, color, inner, weight)}</TextCircular></PartText>')

def arc(r, start, end, color, thick, cap="BUTT", ambient_hide=True, extra=""):
    d = 2 * r
    v = '<Variant mode="AMBIENT" target="alpha" value="0"/>' if ambient_hide else ""
    return (f'<PartDraw x="0" y="0" width="450" height="450">{v}'
            f'<Arc centerX="{C}" centerY="{C}" width="{d}" height="{d}" startAngle="{start}" endAngle="{end}">'
            f'<Stroke color="{color}" thickness="{thick}" cap="{cap}"{extra}/></Arc></PartDraw>')

def rrect(x, y, w, h, r, color, ambient_hide=True):
    v = '<Variant mode="AMBIENT" target="alpha" value="0"/>' if ambient_hide else ""
    return (f'<PartDraw x="{x}" y="{y}" width="{w}" height="{h}">{v}'
            f'<RoundRectangle x="0" y="0" width="{w}" height="{h}" cornerRadiusX="{r}" cornerRadiusY="{r}">'
            f'<Fill color="{color}"/></RoundRectangle></PartDraw>')

def styles(**by_style):
    opts = "".join(f'<ListOption id="{s}"><Group name="opt_{s}_{next(_ids)}" x="0" y="0" width="450" height="450">{by_style.get(s, "")}</Group></ListOption>' for s in STYLES)
    return f'<ListConfiguration id="style">{opts}</ListConfiguration>'

T, TT = "[COMPLICATION.TEXT]", "[COMPLICATION.TITLE]"

def slot(sid, name, provider, bounding, content, system_default=None):
    if provider:
        pol = (f'<DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="SHORT_TEXT" '
               f'primaryProvider="{PKG}/{PKG}.complication.{provider}" primaryProviderType="SHORT_TEXT"/>')
    else:
        pol = f'<DefaultProviderPolicy defaultSystemProvider="{system_default}" defaultSystemProviderType="SHORT_TEXT"/>'
    return (f'<ComplicationSlot slotId="{sid}" displayName="{name}" x="0" y="0" width="450" height="450" '
            f'supportedTypes="SHORT_TEXT" isCustomizable="TRUE">{pol}{bounding}'
            f'<Complication type="SHORT_TEXT"><Group name="{name}_g" x="0" y="0" width="450" height="450">{content}</Group></Complication>'
            f'</ComplicationSlot>')

def bbox(x, y, w, h): return f'<BoundingBox x="{x}" y="{y}" width="{w}" height="{h}"/>'

# ---------- 공통이 아닌 장식 (스타일별) ----------
band_ticks = arc(232, 0, 360, "#FF24272D", 4, extra=' dashIntervals="1.5 10.6"')
board_ring = (arc(217, 0, 360, "#FF15171B", 8)
              + arc(226, 0, 360, "#FF4A4F59", 8, extra=' dashIntervals="2.5 56.7"'))
board_now = ('<Group name="nowMarker" x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5">'
             '<Transform target="angle" value="[HOUR_0_23_MINUTE] * 15"/>'
             '<PartDraw x="0" y="0" width="450" height="450"><Line startX="225" startY="2" endX="225" endY="26">'
             f'<Stroke color="{WHT}" thickness="5" cap="ROUND"/></Line></PartDraw></Group>')
next_ticks = arc(232, 0, 360, "#FF24272D", 4, extra=' dashIntervals="1.5 22.8"')

date_line = lambda y, size=17: text(100, y, 250, 26, size, GRY, tmpl("%s.%s %s", "[MONTH]", "[DAY]", "[DAY_OF_WEEK_S]"))

def main_clock(y, size):
    return (f'<DigitalClock x="0" y="{y}" width="450" height="{int(size*1.1)}">'
            f'<TimeText format="hh:mm" hourFormat="24" align="CENTER" x="0" y="0" width="450" height="{int(size*1.1)}">'
            f'<Font family="SYNC_TO_DEVICE" size="{size}" color="{WHT}" weight="BOLD"/></TimeText></DigitalClock>')

def utc_clock(y, size=20):
    return (f'<DigitalClock x="150" y="{y}" width="150" height="{size+8}">'
            '<Localization timeZone="UTC"/>'
            f'<TimeText format="hh:mm" hourFormat="24" align="CENTER" x="0" y="0" width="150" height="{size+8}">'
            f'<Font family="SYNC_TO_DEVICE" size="{size}" color="{CY}" weight="BOLD"/></TimeText></DigitalClock>'
            + text(262, y + 2, 40, size + 6, size - 4, CY, "Z", "BOLD", "START"))

def weather(x, y, w=120, size=16):
    return ('<Condition><Expressions><Expression name="hasWeather"><![CDATA[[WEATHER.IS_AVAILABLE] == 1]]></Expression></Expressions>'
            '<Compare expression="hasWeather">'
            + text(x, y, w, 24, size, GRY, tmpl("%d°", "[WEATHER.TEMPERATURE]"), ambient_alpha=0)
            + '</Compare></Condition>')

scene_style = styles(
    band=band_ticks + date_line(150) + main_clock(172, 92) + utc_clock(276) + weather(165, 118),
    board=board_ring + board_now + date_line(122, 15) + main_clock(142, 76) + utc_clock(226, 18) + weather(165, 96, size=14),
    next=next_ticks + main_clock(170, 96) + text(90, 278, 270, 24, 15, GRY,
            tmpl("%s.%s %s", "[MONTH]", "[DAY]", "[DAY_OF_WEEK_S]")) + utc_clock(300, 17) + weather(165, 70, size=14),
)

# ---------- 정보 칸 6개 ----------
def row(y, label, color):  # 시안 E의 한 줄
    return (rrect(110, y, 230, 38, 10, "#FF0F1013")
            + rrect(110, y, 5, 38, 2, color)
            + text(124, y + 7, 70, 24, 15, color, label, "BOLD", "START")
            + text(170, y + 2, 120, 34, 27, WHT, tmpl("%s", T), "BOLD")
            )

slots = [
    slot(0, "slot_flight", "FlightComplicationService", bbox(110, 80, 230, 70), styles(
        band=text(80, 110, 290, 34, 24, WHT, tmpl("%s  %s", T, TT), "BOLD"),
        board=ctext(196, 316, 44, 17, WHT, tmpl("%s  %s", T, TT)),
        next=text(80, 330, 290, 30, 19, WHT, tmpl("%s  %s", T, TT), "BOLD"),
    )),
    slot(1, "slot_showup", "ShowupComplicationService", bbox(300, 60, 130, 140), styles(
        band=arc(204, 14, 112, CY, 36) + ctext(196, 14, 112, 24, "#FF041418", tmpl("SHOW %s", T)),
        board=row(300, "SHOW", CY),
        next=ctext(198, 312, 48, 28, CY, tmpl("SHOW %s", T)),
    )),
    slot(2, "slot_depart", "DepartComplicationService", bbox(140, 370, 170, 70), styles(
        band=arc(204, 132, 228, MAG, 36) + ctext(212, 228, 132, 24, "#FF1F0624", tmpl("STD %s", T), "COUNTER_CLOCKWISE"),
        board=row(344, "STD", MAG),
        next=ctext(214, 228, 132, 28, MAG, tmpl("STD %s", T), "COUNTER_CLOCKWISE"),
    )),
    slot(3, "slot_alarm", "AlarmComplicationService", bbox(20, 60, 130, 140), styles(
        band=arc(204, 248, 346, AMB, 36) + ctext(196, 248, 346, 24, "#FF1A1206", tmpl("ALM %s", T)),
        board=row(256, "ALM", AMB),
        next=rrect(130, 112, 190, 44, 22, "#FF2B2111") + text(130, 120, 190, 30, 21, AMB, tmpl("ALM %s", T), "BOLD"),
    )),
    slot(4, "slot_left", None, bbox(60, 300, 120, 50), styles(
        band=text(80, 318, 140, 26, 15, GRY, tmpl("%s %s", TT, T), ambient_alpha=0),
        board=text(70, 388, 150, 24, 13, GRY, tmpl("%s %s", TT, T), ambient_alpha=0),
        next=text(60, 368, 160, 24, 14, GRY, tmpl("%s %s", TT, T), ambient_alpha=0),
    ), system_default="HEART_RATE"),
    slot(5, "slot_right", None, bbox(270, 300, 120, 50), styles(
        band=text(230, 318, 140, 26, 15, GRY, tmpl("%s %s", T, TT), ambient_alpha=0),
        board=text(230, 388, 150, 24, 13, GRY, tmpl("%s %s", T, TT), ambient_alpha=0),
        next=text(230, 368, 160, 24, 14, GRY, tmpl("%s %s", T, TT), ambient_alpha=0),
    ), system_default="STEP_COUNT"),
]

xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
       '<WatchFace width="450" height="450" clipShape="CIRCLE">'
       '<Metadata key="CLOCK_TYPE" value="DIGITAL"/>'
       '<Metadata key="PREVIEW_TIME" value="04:12:00"/>'
       '<UserConfigurations><ListConfiguration id="style" displayName="cfg_style" defaultValue="band">'
       '<ListOption id="band" displayName="style_band"/>'
       '<ListOption id="board" displayName="style_board"/>'
       '<ListOption id="next" displayName="style_next"/>'
       '</ListConfiguration></UserConfigurations>'
       '<Scene backgroundColor="#ff000000">'
       + scene_style + "".join(slots) +
       '</Scene></WatchFace>\n')

import re
pretty = re.sub(r'(<(?!/)[^>]+>)', r'\n\1', xml)  # 읽기 쉽게 줄바꿈
open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'src/main/res/raw/watchface.xml'), 'w').write(xml.replace('><', '>\n<'))
print(len(xml), "bytes")
