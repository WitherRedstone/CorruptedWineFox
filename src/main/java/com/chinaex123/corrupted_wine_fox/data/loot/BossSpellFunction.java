package com.chinaex123.corrupted_wine_fox.data.loot;

import com.chinaex123.corrupted_wine_fox.entity.CorruptedWineFoxBossEntity;
import com.chinaex123.corrupted_wine_fox.init.CWFLoot;
import com.mojang.serialization.MapCodec;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.item.Scroll;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;

import java.util.List;

public class BossSpellFunction implements LootItemFunction {
    public static final MapCodec<BossSpellFunction> CODEC = MapCodec.unit(BossSpellFunction::new);

    public static LootItemFunction.Builder builder() {
        return BossSpellFunction::new;
    }

    @Override
    public LootItemFunctionType<? extends LootItemFunction> getType() {
        return CWFLoot.BOSS_SPELL_SCROLL.get();
    }

    @Override
    public ItemStack apply(ItemStack stack, LootContext context) {
        if (!(stack.getItem() instanceof Scroll)) {
            return stack;
        }
        List<AbstractSpell> pool = CorruptedWineFoxBossEntity.getDropSpellPool();
        if (pool.isEmpty()) {
            return stack;
        }
        RandomSource random = context.getRandom();
        AbstractSpell spell = pool.get(random.nextInt(pool.size()));
        int maxLevel = Math.max(1, spell.getMaxLevel());
        int minLevel = Math.max(1, maxLevel - 2);
        int level = minLevel + random.nextInt(maxLevel - minLevel + 1);
        ISpellContainer.createScrollContainer(spell, level, stack);
        return stack;
    }
}
