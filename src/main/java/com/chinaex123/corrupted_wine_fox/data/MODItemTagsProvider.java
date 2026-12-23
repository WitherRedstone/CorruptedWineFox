package com.chinaex123.corrupted_wine_fox.data;

import com.chinaex123.corrupted_wine_fox.CorruptedWineFox;
import com.chinaex123.corrupted_wine_fox.init.CWFItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public class MODItemTagsProvider extends ItemTagsProvider {
    public MODItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                               CompletableFuture<TagsProvider.TagLookup<Block>> blockTags, ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, blockTags, CorruptedWineFox.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        this.tag(ItemTags.SWORDS).add(CWFItems.DRAGON_SCYTHE.get());
        this.tag(Tags.Items.TOOLS).add(CWFItems.DRAGON_SCYTHE.get());
        this.tag(Tags.Items.ENCHANTABLES).add(CWFItems.DRAGON_SCYTHE.get());
        this.tag(Tags.Items.MELEE_WEAPON_TOOLS).add(CWFItems.DRAGON_SCYTHE.get());
    }
}
