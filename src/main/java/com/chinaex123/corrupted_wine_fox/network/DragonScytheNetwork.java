package com.chinaex123.corrupted_wine_fox.network;

import com.chinaex123.corrupted_wine_fox.CorruptedWineFox;
import com.chinaex123.corrupted_wine_fox.client.DragonScytheVisuals;
import com.chinaex123.corrupted_wine_fox.item.DragonScytheCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class DragonScytheNetwork {

    public static void register(IEventBus bus) {
        bus.addListener(DragonScytheNetwork::registerPayloads);
    }

    public record Click() implements CustomPacketPayload {
        public static final Type<Click> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CorruptedWineFox.MODID, "dragon_scythe_click"));

        @Override
        public Type<Click> type() {
            return TYPE;
        }
    }

    public record Slash(int entity, int step, float yaw, float pitch) implements CustomPacketPayload {
        public static final Type<Slash> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CorruptedWineFox.MODID, "dragon_scythe_slash"));
        static final StreamCodec<RegistryFriendlyByteBuf, Slash> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Slash::entity,
                ByteBufCodecs.VAR_INT, Slash::step,
                ByteBufCodecs.FLOAT, Slash::yaw,
                ByteBufCodecs.FLOAT, Slash::pitch,
                Slash::new);

        @Override
        public Type<Slash> type() {
            return TYPE;
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Click.TYPE, StreamCodec.unit(new Click()), (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                DragonScytheCombat.click(player);
            }
        });
        registrar.playToClient(Slash.TYPE, Slash.CODEC, (packet, context) -> DragonScytheVisuals.receive(packet));
    }
}
