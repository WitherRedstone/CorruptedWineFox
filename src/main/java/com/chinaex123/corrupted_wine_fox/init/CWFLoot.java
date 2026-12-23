package com.chinaex123.corrupted_wine_fox.init;

import com.chinaex123.corrupted_wine_fox.CorruptedWineFox;
import com.chinaex123.corrupted_wine_fox.data.loot.BossSpellChanceCondition;
import com.chinaex123.corrupted_wine_fox.data.loot.BossSpellFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public interface CWFLoot {
    DeferredRegister<LootItemFunctionType<?>> FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, CorruptedWineFox.MODID);
    DeferredRegister<LootItemConditionType> CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, CorruptedWineFox.MODID);

    /** 给法术卷轴随机写入 Boss 法术池里的一个法术，等级在 [maxLevel-2, maxLevel] 之间 */
    DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<?>> BOSS_SPELL_SCROLL =
            FUNCTIONS.register("boss_spell_scroll", () -> new LootItemFunctionType<>(BossSpellFunction.CODEC));
    /** 按配置 spellDropChance 掷骰的掉落条件 */
    DeferredHolder<LootItemConditionType, LootItemConditionType> SPELL_DROP_CHANCE =
            CONDITIONS.register("spell_drop_chance", () -> new LootItemConditionType(BossSpellChanceCondition.CODEC));

    static void register(IEventBus eventBus) {
        FUNCTIONS.register(eventBus);
        CONDITIONS.register(eventBus);
    }
}
