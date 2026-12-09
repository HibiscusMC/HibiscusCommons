package me.lojosho.hibiscuscommons.nms.v26_4_R1;

import com.mojang.datafixers.util.Pair;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import lombok.Getter;
import me.lojosho.hibiscuscommons.nms.NMSHandlers;
import me.lojosho.hibiscuscommons.packets.PacketAction;
import me.lojosho.hibiscuscommons.packets.data.ContainerContentWrapper;
import me.lojosho.hibiscuscommons.packets.data.EntityEquipmentWrapper;
import me.lojosho.hibiscuscommons.packets.data.InventoryClickWrapper;
import me.lojosho.hibiscuscommons.packets.data.PassengerWrapper;
import me.lojosho.hibiscuscommons.packets.data.PlayerActionWrapper;
import me.lojosho.hibiscuscommons.packets.data.PlayerInputWrapper;
import me.lojosho.hibiscuscommons.packets.data.PlayerInteractWrapper;
import me.lojosho.hibiscuscommons.packets.data.PlayerScaleWrapper;
import me.lojosho.hibiscuscommons.packets.data.PlayerSwingWrapper;
import me.lojosho.hibiscuscommons.packets.data.SlotContentWrapper;
import me.lojosho.hibiscuscommons.plugins.SubPlugins;
import me.lojosho.hibiscuscommons.util.MessagesUtil;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import org.bukkit.craftbukkit.CraftEquipmentSlot;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

public class NMSPacketChannel extends ChannelDuplexHandler {
    @Getter
    private final Player player;

    public NMSPacketChannel(Player player) {
        this.player = player;
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (!(msg instanceof Packet packet)) {
            super.write(ctx, msg, promise);
            return;
        }

        switch (packet) {
            case ClientboundContainerSetContentPacket setContentPacket -> msg = handleMenuChange(setContentPacket);
            case ClientboundContainerSetSlotPacket setSlotPacket -> msg = handleSlotChange(setSlotPacket);
            case ClientboundSetEquipmentPacket equipmentPacket -> msg = handlePlayerEquipment(equipmentPacket);
            case ClientboundSetPassengersPacket passengerPacket -> msg = handlePassengerSet(passengerPacket);
            case ClientboundUpdateAttributesPacket attributesPacket -> msg = handleScaleChange(attributesPacket);
            default -> {}
        }

        if (msg == null) {
            return;
        } else {
            super.write(ctx, msg, promise);
        }
    }

    private Packet<?> handleMenuChange(@NotNull ClientboundContainerSetContentPacket packet) {
        MessagesUtil.sendDebugMessages("ClientboundContainerSetContentPacket");
        MessagesUtil.sendDebugMessages("Menu Initial ");

        Integer windowId = packet.containerId();
        List<ItemStack> slotData = packet.items();

        List<org.bukkit.inventory.ItemStack> bukkitItems = new ArrayList<>();

        for (ItemStack nmsItem : slotData) {
            if (nmsItem == null) {
                slotData.add(null);
                continue;
            }

            bukkitItems.add(CraftItemStack.asBukkitCopy((ItemInstance) nmsItem));
        }

        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);
        ContainerContentWrapper wrapper = new ContainerContentWrapper(windowId, bukkitItems);
        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().writeContainerContent(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        if (action.get() == PacketAction.NOTHING) {
            return packet;
        }

        List<ItemStack> nmsItems = new ArrayList<>();

        for (org.bukkit.inventory.ItemStack bukkitItem : bukkitItems) {
            if (bukkitItem == null) {
                slotData.add(null);
                continue;
            }

            nmsItems.add(CraftItemStack.asNMSCopy(bukkitItem));
        }

        return new ClientboundContainerSetContentPacket(wrapper.getWindowId(), packet.stateId(), nmsItems, packet.carriedItem());
    }

    private Packet<?> handleSlotChange(@NotNull ClientboundContainerSetSlotPacket packet) {
        MessagesUtil.sendDebugMessages("ClientboundContainerSetSlotPacket");

        int windowId = packet.getContainerId();
        int slot = packet.getSlot();
        ItemStack item = packet.getItem();

        org.bukkit.inventory.ItemStack bukkitItem = CraftItemStack.asBukkitCopy((ItemInstance) item);

        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);
        SlotContentWrapper wrapper = new SlotContentWrapper(windowId, slot, bukkitItem);

        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().writeSlotContent(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        if (action.get() == PacketAction.NOTHING) {
            return packet;
        }

        ItemStack nmsItem = CraftItemStack.asNMSCopy(wrapper.getItemStack());

        return new ClientboundContainerSetSlotPacket(packet.getContainerId(), packet.getStateId(), wrapper.getSlot(), nmsItem);
    }

    private Packet<?> handlePlayerEquipment(@NotNull ClientboundSetEquipmentPacket packet) {
        MessagesUtil.sendDebugMessages("ClientboundSetEquipmentPacket");

        List<Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> nmsArmor = packet.getSlots();

        int entity = packet.getEntity();
        HashMap<EquipmentSlot, org.bukkit.inventory.ItemStack> bukkitArmor = new HashMap<>();

        for (Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack> piece : nmsArmor) {
            EquipmentSlot slot = CraftEquipmentSlot.getSlot(piece.getFirst());
            org.bukkit.inventory.ItemStack itemStack = CraftItemStack.asBukkitCopy((ItemInstance) piece.getSecond());

            bukkitArmor.put(slot, itemStack);
        }

        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);
        EntityEquipmentWrapper wrapper = new EntityEquipmentWrapper(entity, bukkitArmor);

        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().writeEquipmentContent(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        if (action.get() == PacketAction.NOTHING) {
            return packet;
        }

        List<Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> newArmor = new ArrayList<>();

        for (Map.Entry<EquipmentSlot, org.bukkit.inventory.ItemStack> entry : wrapper.getArmor().entrySet()) {
            net.minecraft.world.entity.EquipmentSlot slot = CraftEquipmentSlot.getNMS(entry.getKey());
            ItemStack itemStack = CraftItemStack.asNMSCopy(entry.getValue());

            newArmor.add(new Pair<>(slot, itemStack));
        }

        return new ClientboundSetEquipmentPacket(packet.getEntity(), newArmor);
    }

    private Packet<?> handlePassengerSet(@NotNull ClientboundSetPassengersPacket packet) {
        MessagesUtil.sendDebugMessages("ClientboundSetPassengersPacket");

        int ownerId = packet.getVehicle();
        List<Integer> passengers = Arrays.stream(packet.getPassengers()).boxed().collect(Collectors.toList());
        MessagesUtil.sendDebugMessages("Mount Packet Sent - Read - EntityID: " + ownerId);

        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);
        PassengerWrapper wrapper = new PassengerWrapper(ownerId, passengers);
        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().writePassengerContent(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        if (action.get() == PacketAction.NOTHING) {
            return packet;
        }

        return (Packet<?>) NMSHandlers.getHandler().getPacketBuilder().buildEntityMountPacket(ownerId, passengers.stream().mapToInt(Integer::intValue).toArray()).toNativePacket();
    }

    private Packet<?> handleScaleChange(@NotNull ClientboundUpdateAttributesPacket packet) {
        List<ClientboundUpdateAttributesPacket.AttributeSnapshot> nmsAttributes = packet.getValues();
        ClientboundUpdateAttributesPacket.AttributeSnapshot nmsScaleAttribute = nmsAttributes.stream()
            .filter(attribute -> attribute.attribute().equals(Attributes.SCALE))
            .findFirst()
            .orElse(null);

        if (nmsScaleAttribute == null) {
            return packet;
        }

        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);

        double base = nmsScaleAttribute.base();
        double total = base;

        for (AttributeModifier modifier : nmsScaleAttribute.modifiers()) {
            switch (modifier.operation()) {
                case ADD_VALUE -> total += modifier.amount();
                case ADD_MULTIPLIED_BASE -> total += modifier.amount() * nmsScaleAttribute.base();
                case ADD_MULTIPLIED_TOTAL -> total += modifier.amount() * total;
            }
        }

        PlayerScaleWrapper wrapper = new PlayerScaleWrapper(packet.getEntityId(), base, total);

        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().readPlayerScale(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        if (action.get() == PacketAction.NOTHING) {
            return packet;
        }

        return packet;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (!(msg instanceof Packet packet)) {
            super.channelRead(ctx, msg);
            return;
        }

        switch (packet) {
            case ServerboundContainerClickPacket clickPacket -> msg = handleInventoryClick(clickPacket);
            case ServerboundPlayerActionPacket playerActionPacket -> msg = handlePlayerAction(playerActionPacket);
            case ServerboundPunchPacket punchPacket -> msg = handlePlayerArm(punchPacket);
            case ServerboundInteractPacket interactPacket -> msg = handleInteract(interactPacket);
            case ServerboundPlayerInputPacket inputPacket -> msg = handlePlayerInput(inputPacket);
            default -> {}
        }

        if (msg == null) {
            return;
        } else {
            super.channelRead(ctx, msg);
        }
    }

    private Packet<?> handleInventoryClick(@NotNull ServerboundContainerClickPacket packet) {
        MessagesUtil.sendDebugMessages("ServerboundContainerClickPacket");

        ContainerInput clickType = packet.containerInput();
        int slotClicked = packet.slotNum();

        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);
        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().readInventoryClick(player, new InventoryClickWrapper(clickType.id(), slotClicked));

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        return packet;
    }

    private Packet<?> handlePlayerAction(ServerboundPlayerActionPacket packet) {
        MessagesUtil.sendDebugMessages("ServerboundPlayerActionPacket");

        ServerboundPlayerActionPacket.Action playerAction = packet.getAction();
        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);

        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().readPlayerAction(player, new PlayerActionWrapper(playerAction.name()));

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        return packet;
    }

    private Packet<?> handlePlayerArm(@NotNull ServerboundPunchPacket packet) {
        MessagesUtil.sendDebugMessages("ServerboundPunchPacket");

        PlayerSwingWrapper wrapper = new PlayerSwingWrapper(InteractionHand.MAIN_HAND.name());
        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);

        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().readPlayerArm(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        return packet;
    }

    private Packet<?> handlePlayerInput(@NotNull ServerboundPlayerInputPacket packet) {
        Input input = packet.input();
        MessagesUtil.sendDebugMessages("ServerboundPlayerInputPacket jump=%s shift=%s".formatted(input.jump(), input.shift()));

        PlayerInputWrapper wrapper = new PlayerInputWrapper(input.forward(), input.backward(), input.left(), input.right(), input.jump(), input.shift(), input.sprint());
        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);

        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().readPlayerInput(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        return packet;
    }

    private Packet<?> handleInteract(@NotNull ServerboundInteractPacket packet) {
        MessagesUtil.sendDebugMessages("ServerboundInteractPacket");

        PlayerInteractWrapper wrapper = new PlayerInteractWrapper(packet.entityId());
        AtomicReference<PacketAction> action = new AtomicReference<>(PacketAction.NOTHING);

        SubPlugins.getSubPlugins().forEach(plugin -> {
            PacketAction pluginAction = plugin.getPacketInterface().readEntityHandle(player, wrapper);

            if (pluginAction != PacketAction.NOTHING) {
                action.set(pluginAction);
            }
        });

        if (action.get() == PacketAction.CANCELLED) {
            return null;
        }

        return packet;
    }
}
