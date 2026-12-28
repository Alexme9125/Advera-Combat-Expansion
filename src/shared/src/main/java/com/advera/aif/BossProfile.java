package com.advera.aif;

/** Numbers are fixed for one round, including party scaling and the dragon's growth stage. */
record BossProfile(int base, int ticks, int nodes, int first, int last) {
    private static final BossProfile[] INDEX = {
        null,
        new BossProfile(150, 70, 1, 8, 8), // 1 娜迦
        new BossProfile(150, 70, 1, 8, 8), // 2 巫妖
        new BossProfile(145, 70, 1, 8, 8), // 3 米诺菇
        new BossProfile(360, 90, 2, 12, 12), // 4 九头蛇
        new BossProfile(180, 70, 1, 8, 8), // 5 幻影骑士
        new BossProfile(360, 90, 1, 10, 10), // 6 暮初恶魂
        new BossProfile(225, 100, 1, 10, 10), // 7 雪怪首领
        new BossProfile(235, 80, 1, 8, 8), // 8 冰雪女王
        new BossProfile(360, 85, 2, 8, 12), // 9 滑行魔石
        new BossProfile(385, 80, 2, 8, 12), // 10 武神女王
        new BossProfile(200, 175, 0, 0, 0), // 11 烈阳巨灵
        new BossProfile(540, 95, 2, 10, 14), // 12 下界合金巨兽
        new BossProfile(350, 80, 1, 10, 10), // 13 末影守卫
        new BossProfile(440, 80, 2, 8, 12), // 14 焰魔
        new BossProfile(390, 85, 1, 10, 10), // 15 先驱者
        new BossProfile(420, 90, 2, 10, 10), // 16 利维坦
        new BossProfile(465, 90, 2, 10, 14), // 17 远古遗魂
        new BossProfile(410, 85, 1, 10, 10), // 18 咒翼灵骸
        new BossProfile(405, 80, 2, 8, 12), // 19 斯库拉
        new BossProfile(205, 70, 1, 8, 8), // 20 末影傀儡
        new BossProfile(115, 65, 0, 0, 0), // 21 炽燃遗魂
        new BossProfile(100, 65, 0, 0, 0), // 22 炽燃狂魂
        new BossProfile(245, 80, 1, 10, 10), // 23 紫水晶巨蟹
        new BossProfile(155, 65, 1, 8, 8), // 24 珊瑚傀儡
        new BossProfile(220, 75, 1, 10, 10), // 25 珊瑚巨像
        new BossProfile(240, 75, 1, 8, 8), // 26 徘徊者
        new BossProfile(225, 75, 1, 10, 10), // 27 骸龙斗士
        new BossProfile(190, 70, 1, 8, 8), // 28 瓦吉特
        new BossProfile(205, 75, 1, 10, 10), // 29 冥行武弁
        new BossProfile(270, 80, 1, 12, 12), // 30 巨钳守卫
        new BossProfile(340, 90, 0, 0, 0), // 31 火龙
        new BossProfile(340, 90, 0, 0, 0), // 32 冰龙
        new BossProfile(340, 90, 0, 0, 0), // 33 电龙
        new BossProfile(175, 80, 1, 10, 10), // 34 独眼巨人
        new BossProfile(120, 65, 0, 0, 0), // 35 蛇发女妖
        new BossProfile(145, 80, 1, 8, 8), // 36 海蟒
        new BossProfile(285, 90, 2, 10, 10), // 37 九头蛇
        new BossProfile(165, 75, 1, 8, 8), // 38 恐蚁女皇
    };

    static BossProfile of(int id, int stage, float hp, boolean ancient) {
        if (id >= 31 && id <= 33) {
            if (stage >= 5) return new BossProfile(520, 90, 2, 10, 14);
            if (stage == 4) return new BossProfile(420, 90, 1, 10, 10);
        }
        if (id == 36) {
            if (ancient || hp >= 150) return new BossProfile(255, 90, 2, 10, 10);
            if (hp < 70) return new BossProfile(90, 65, 0, 0, 0);
        }
        return INDEX[id];
    }

    int maximum(int players) {
        return Math.toIntExact((long) base * (2L + 3L * Math.max(1, players)) / 5L);
    }

    int crossed(double before, double after, int max) {
        if (nodes == 0 || after <= 0) return 0;
        double low = max * (nodes == 1 ? .5 : .33);
        if (before > low && after <= low) return last;
        return nodes == 2 && before > max * .67 && after <= max * .67 ? first : 0;
    }
}
