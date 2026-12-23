package com.chinaex123.corrupted_wine_fox.event;

import com.chinaex123.corrupted_wine_fox.entity.CorruptedWineFoxBossEntity;
import com.chinaex123.corrupted_wine_fox.init.CWFEntities;
import com.chinaex123.corrupted_wine_fox.init.CWFItems;
import com.chinaex123.corrupted_wine_fox.item.DragonScytheCombat;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

/** 模组级事件监听集中注册在这里，主类只做注册入口。 */
public final class CWFCommonEvents {
    private CWFCommonEvents() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(CWFCommonEvents::onEntityAttributeCreation);
        modEventBus.addListener(CWFCommonEvents::onBuildCreativeTabs);
        NeoForge.EVENT_BUS.addListener(DragonScytheCombat::tick);
        NeoForge.EVENT_BUS.addListener(DragonScytheCombat::blockVanillaAttack);
        NeoForge.EVENT_BUS.addListener(BossDrops::onLivingDrops);
    }

    private static void onEntityAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(CWFEntities.CORRUPTED_WINE_FOX.get(), CorruptedWineFoxBossEntity.createAttributes().build());
    }

    private static void onBuildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(CWFItems.CORRUPTED_WINE_FOX_SPAWN_EGG.get());
        }
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(CWFItems.DRAGON_SCYTHE.get());
        }
    }
}
