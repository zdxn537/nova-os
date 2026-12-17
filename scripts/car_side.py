#!/usr/bin/env python3
"""Erzeugt nova-app/src/main/res/drawable/car_side.xml: den SEAL U DM-i des Fahrers in Seitenansicht.

Nach Fotos des eigenen Fahrzeugs gezeichnet (Grau-metallic, schwarze 19-Zoll-Felgen mit
gedrehten Speichen, Chromleiste am Schweller, Kiemen im hinteren Seitenfenster, Dachspoiler),
ohne Logo und Kennzeichen. Maßstab nach den Fahrzeugdaten: Länge 4775 mm, Höhe 1670 mm,
Radstand 2765 mm; 1 m = 109 Einheiten, Boden bei y = 205, Front links.

Aufruf: python scripts/car_side.py
"""
import math
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "nova-app/src/main/res/drawable/car_side.xml"

FX, RX, WY, R = 145, 446, 166, 39   # Vorder-/Hinterachse, Radmitte, Reifenradius
ARCH_IN, ARCH_OUT = 47, 53          # Radlaufverkleidung


def ring(cx, cy, r):
    return f"M{cx - r},{cy} a{r},{r} 0,1,0 {2 * r},0 a{r},{r} 0,1,0 {-2 * r},0 Z"


def arch(cx, cy, r1, r2):
    """Halbring über dem Rad zwischen r1 (innen) und r2 (außen)."""
    return (f"M{cx - r2},{cy + 12} L{cx - r2},{cy} A{r2},{r2} 0,0,1 {cx + r2},{cy} L{cx + r2},{cy + 12} "
            f"L{cx + r1},{cy + 12} L{cx + r1},{cy} A{r1},{r1} 0,0,0 {cx - r1},{cy} L{cx - r1},{cy + 12} Z")


def spokes(cx, cy):
    """Zehn gedrehte Speichen wie an der Originalfelge."""
    out = []
    for i in range(10):
        a = math.radians(i * 36 - 90)
        b = a + math.radians(22)
        out.append(f"M{cx + 8 * math.cos(a):.1f},{cy + 8 * math.sin(a):.1f} "
                   f"L{cx + 27 * math.cos(b):.1f},{cy + 27 * math.sin(b):.1f}")
    return " ".join(out)


ROOF = ("M40,150 C38,134 40,120 46,110 C52,102 62,98 78,96 L190,90 "
        "C206,72 232,44 258,30 C264,27 272,26 282,26 L420,31 C452,33 482,38 506,44 "
        "C512,46 516,48 514,51 L500,53 C520,66 538,82 552,96 ")
UNDER = (f"L{RX + ARCH_IN},183 A{ARCH_IN},{ARCH_IN} 0,0,0 {RX - ARCH_IN},183 "
         f"L{FX + ARCH_IN},183 A{ARCH_IN},{ARCH_IN} 0,0,0 {FX - ARCH_IN},183 L56,183 C46,182 41,176 40,166 Z")
BODY = ROOF + "C558,104 561,118 561,134 L560,166 C559,176 554,182 546,183 " + UNDER
UPPER = ROOF + "C556,101 558,106 559,110 L520,108 L60,112 C50,114 44,120 41,128 Z"
LOWER = "M40,148 C150,142 420,140 561,146 L560,166 C559,176 554,182 546,183 " + UNDER
GLASS = ("M196,92 C210,74 236,46 260,36 C266,33 272,32 282,32 L418,36 C446,38 470,42 488,48 "
         "C494,50 494,54 490,58 L478,70 C474,74 470,75 464,75 Z")

XML = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Erzeugt von scripts/car_side.py: SEAL U DM-i des Fahrers, Seitenansicht, ohne Logo und Kennzeichen. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="600dp"
    android:height="220dp"
    android:viewportWidth="600"
    android:viewportHeight="220">

    <!-- Schatten am Boden -->
    <path android:fillColor="#121215"
        android:pathData="M60,206 C60,199 170,196 300,196 C430,196 548,199 548,206 C548,213 430,216 300,216 C170,216 60,213 60,206 Z" />

    <!-- Karosserie: Grundton, oben heller (Metallic), unten dunkler -->
    <path android:fillColor="#8D9096" android:pathData="{BODY}" />
    <path android:pathData="{UPPER}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="26" android:endX="0" android:endY="112">
                <item android:offset="0" android:color="#D5D7DC" />
                <item android:offset="1" android:color="#A3A6AC" />
            </gradient>
        </aapt:attr>
    </path>
    <path android:fillColor="#6F7278" android:pathData="{LOWER}" />

    <!-- Schulterlinie als Lichtkante -->
    <path android:strokeColor="#E4E6EA" android:strokeWidth="1.4" android:strokeLineCap="round"
        android:pathData="M60,112 L520,108" />

    <!-- Fensterband -->
    <path android:pathData="{GLASS}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="32" android:endX="0" android:endY="92">
                <item android:offset="0" android:color="#34363C" />
                <item android:offset="1" android:color="#0C0D0F" />
            </gradient>
        </aapt:attr>
    </path>
    <!-- B-Säule, Säule vor dem hinteren Seitenfenster, Kiemen -->
    <path android:fillColor="#111214" android:pathData="M294,33 L304,33.5 L303,86 L293,87 Z M402,35.5 L410,36 L405,78 L397,79 Z" />
    <path android:strokeColor="#5A5C62" android:strokeWidth="1.6" android:strokeLineCap="round"
        android:pathData="M420,40 L414,75 M432,41 L426,74 M444,42 L438,73 M456,44 L450,73 M468,46 L462,73" />

    <!-- Dachreling und Spoiler -->
    <path android:strokeColor="#C9CBD0" android:strokeWidth="2.2" android:strokeLineCap="round"
        android:pathData="M268,27 L420,30.5 C450,32 478,36 500,41" />
    <path android:fillColor="#2B2C30" android:pathData="M480,42 L516,47 C519,48 518,52 514,52 L486,50 Z" />

    <!-- Außenspiegel -->
    <path android:fillColor="#4A4C51"
        android:pathData="M186,84 C192,78 206,77 214,80 C218,82 218,88 214,90 L196,94 C188,95 182,90 186,84 Z" />

    <!-- Türfugen, Griffe, Tankklappe -->
    <path android:strokeColor="#3E4045" android:strokeWidth="1.3"
        android:pathData="M194,94 C192,120 191,150 192,176 M298,90 L300,178 M405,80 C406,110 404,132 396,150" />
    <path android:fillColor="#141517"
        android:pathData="M238,113 L262,113 C265,113 265,118 262,118 L238,118 C235,118 235,113 238,113 Z M346,111 L370,111 C373,111 373,116 370,116 L346,116 C343,116 343,111 346,111 Z" />
    <path android:strokeColor="#3E4045" android:strokeWidth="1.2" android:pathData="{ring(488, 120, 10)}" />

    <!-- Leuchtband hinten (dunkel getönt, rot), Tagfahrlicht vorn -->
    <path android:fillColor="#2A1416" android:pathData="M506,100 L556,96 C559,96 560,100 560,104 L560,110 L512,112 C506,112 504,104 506,100 Z" />
    <path android:strokeColor="#FF453A" android:strokeWidth="2.4" android:strokeLineCap="round" android:pathData="M512,107 L558,104" />
    <path android:strokeColor="#FFFFFF" android:strokeWidth="2.6" android:strokeLineCap="round" android:pathData="M46,108 C56,104 68,101 82,100" />

    <!-- Front unten: dunkle Lufteinlässe -->
    <path android:fillColor="#3A3C41" android:pathData="M41,140 C52,138 66,138 78,140 L74,160 C62,162 50,162 42,160 Z" />

    <!-- Radlaufverkleidung und Schweller (dunkelgrau), Chromleiste -->
    <path android:fillColor="#3A3C41" android:pathData="{arch(FX, WY, ARCH_IN, ARCH_OUT)} {arch(RX, WY, ARCH_IN, ARCH_OUT)}" />
    <path android:fillColor="#3A3C41" android:pathData="M{FX + ARCH_OUT},170 L{RX - ARCH_OUT},168 L{RX - ARCH_OUT},183 L{FX + ARCH_OUT},183 Z M{RX + ARCH_OUT},166 L560,162 L559,172 C557,179 552,182 546,183 L{RX + ARCH_OUT},183 Z" />
    <path android:strokeColor="#E8E9EC" android:strokeWidth="2.4" android:strokeLineCap="round"
        android:pathData="M{FX + 60},173.5 L{RX - 60},171" />

    <!-- Räder: Reifen, schwarz glänzende Felge mit gedrehten Speichen -->
    <path android:fillColor="#0E0E10" android:pathData="{ring(FX, WY, R)} {ring(RX, WY, R)}" />
    <path android:fillColor="#050506" android:strokeColor="#2C2D31" android:strokeWidth="1.6"
        android:pathData="{ring(FX, WY, 29)} {ring(RX, WY, 29)}" />
    <path android:strokeColor="#45474C" android:strokeWidth="2.2" android:strokeLineCap="round"
        android:pathData="{spokes(FX, WY)} {spokes(RX, WY)}" />
    <path android:fillColor="#1C1D20" android:pathData="{ring(FX, WY, 7)} {ring(RX, WY, 7)}" />
</vector>
'''

if __name__ == "__main__":
    OUT.write_text(XML, encoding="utf-8")
    print(f"geschrieben: {OUT}")
