package com.chinaex123.corrupted_wine_fox.event;

import com.chinaex123.corrupted_wine_fox.entity.CorruptedWineFoxBossEntity;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

public final class BossDrops {

    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof CorruptedWineFoxBossEntity boss && boss.isClone()) {
            event.getDrops().clear();
            event.setCanceled(true);
        }
    }
}
