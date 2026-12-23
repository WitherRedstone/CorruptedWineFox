package com.chinaex123.corrupted_wine_fox;

import com.chinaex123.corrupted_wine_fox.config.CWFConfig;
import com.chinaex123.corrupted_wine_fox.event.CWFCommonEvents;
import com.chinaex123.corrupted_wine_fox.init.CWFEntities;
import com.chinaex123.corrupted_wine_fox.init.CWFItems;
import com.chinaex123.corrupted_wine_fox.init.CWFLoot;
import com.chinaex123.corrupted_wine_fox.network.DragonScytheNetwork;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(CorruptedWineFox.MODID)
public class CorruptedWineFox {
    public static final String MODID = "corrupted_wine_fox";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CorruptedWineFox(IEventBus modEventBus, ModContainer modContainer) {
        CWFEntities.register(modEventBus);
        CWFItems.register(modEventBus);
        CWFLoot.register(modEventBus);
        DragonScytheNetwork.register(modEventBus);
        CWFCommonEvents.register(modEventBus);
        modContainer.registerConfig(ModConfig.Type.COMMON, CWFConfig.SPEC);
    }
}
