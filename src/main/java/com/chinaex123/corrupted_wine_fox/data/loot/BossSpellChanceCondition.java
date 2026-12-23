package com.chinaex123.corrupted_wine_fox.data.loot;

import com.chinaex123.corrupted_wine_fox.config.CWFConfig;
import com.chinaex123.corrupted_wine_fox.init.CWFLoot;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

public record BossSpellChanceCondition() implements LootItemCondition {
    public static final MapCodec<BossSpellChanceCondition> CODEC = MapCodec.unit(BossSpellChanceCondition::new);

    public static LootItemCondition.Builder builder() {
        return BossSpellChanceCondition::new;
    }

    @Override
    public LootItemConditionType getType() {
        return CWFLoot.SPELL_DROP_CHANCE.get();
    }

    @Override
    public boolean test(LootContext context) {
        double chance = CWFConfig.SPELL_DROP_CHANCE.get();
        if (chance <= 0.0D) {
            return false;
        }
        if (chance >= 1.0D) {
            return true;
        }
        return context.getRandom().nextDouble() < chance;
    }
}
