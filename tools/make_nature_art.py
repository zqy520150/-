# -*- coding: utf-8 -*-
"""一键离线生成自然素材：海面 8 帧波浪、河流 8 帧流纹/河水底纹、连绵山脉 PNG 与碰撞掩码。"""
import os, sys

def main():
    here = os.path.dirname(os.path.abspath(__file__))
    nature = os.path.join(here, "nature")
    sys.path.insert(0, nature)
    import mountains, sea, river, gen_masks
    print("[nature] mountains")
    for v in range(5):
        im = mountains.make_mountain(7000 + v * 31, v)
        im.save(os.path.join(here, "..", "assets", "sprites", "mountain_range_hi_%d.png" % v))
    print("[nature] sea waves")
    import numpy as _np
    from PIL import Image as _Image
    for f in range(8):
        sea.make_frame(f).save(os.path.join(here, "..", "assets", "sprites", "sea_wave_%d.png" % f))
    print("[nature] river flow sheet / water texture")
    river.make_flow_sheet().save(os.path.join(here, "..", "assets", "sprites", "riverflow.png"))
    river.make_river_water().save(os.path.join(here, "..", "assets", "sprites", "river_water.png"))
    print("[nature] mountain masks")
    gen_masks.main()

if __name__ == "__main__":
    main()
