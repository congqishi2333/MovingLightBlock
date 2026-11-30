package com.congqishi.movinglightblock;

import com.congqishi.movinglightblock.entity.RollingLightEntity;
import com.congqishi.movinglightblock.menu.RollingLightMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import java.util.List;

/**
 * Right-click to summon a rolling light entity that follows its owner.
 *
 * <p>The hidden light block used for real block lighting is still placed by
 * {@link LightFollower}; this item only creates the visible, animated entity.</p>
 */
public final class FollowLightItem extends Item {
    public FollowLightItem() {
        super(new Item.Properties().stacksTo(16));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.movinglightblock.summon.1"));
        tooltip.add(Component.translatable("tooltip.movinglightblock.summon.2"));
        tooltip.add(Component.translatable("tooltip.movinglightblock.summon.3"));
        if (stack.get(ModDataComponents.STORED_ITEMS.get()) != null) {
            tooltip.add(Component.translatable("tooltip.movinglightblock.summon.stored"));
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }

        return spawn(serverLevel, player, context.getItemInHand());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(stack);
        }

        InteractionResult result = spawn(serverLevel, player, stack);
        return result == InteractionResult.SUCCESS
                ? InteractionResultHolder.success(stack)
                : InteractionResultHolder.pass(stack);
    }

    private InteractionResult spawn(ServerLevel level, Player player, ItemStack stack) {
        // One summoned light per player: move the old cube's GUI contents into the item that
        // is placing the replacement, so nothing is dropped or lost when it is replaced.
        RollingLightEntity old = LightFollower.getOwned(player.getUUID());
        RollingLightMenu openMenu = player.containerMenu instanceof RollingLightMenu menu
                && menu.getEntity() == old ? menu : null;
        if (old != null) {
            if (openMenu != null) {
                openMenu.saveToEntity();
            }
            CompoundTag oldContents = old.getStoredMenu().copy();
            oldContents.putInt("LightLevel", old.getLightLevel());
            old.saveNameTo(oldContents);
            stack.set(ModDataComponents.STORED_ITEMS.get(), oldContents);
            if (openMenu != null) {
                // The contents now live in the placement item; do not return them again when
                // the replacement cube's GUI is closed.
                openMenu.clearContents();
            }
        }
        LightFollower.discardOwned(player.getUUID());

        RollingLightEntity entity = ModEntities.ROLLING_LIGHT.get().create(level);
        if (entity == null) {
            return InteractionResult.FAIL;
        }

        // Items from an older v1.19.x placement item are still restored into the new cube.
        CompoundTag stored = stack.get(ModDataComponents.STORED_ITEMS.get());
        if (stored != null) {
            entity.setStoredMenu(stored);
            if (stored.contains("LightLevel")) {
                entity.setLightLevel(stored.getInt("LightLevel"));
            }
            entity.loadNameFrom(stored);
            stack.remove(ModDataComponents.STORED_ITEMS.get());
        }

        // An anvil-renamed summon item names the cube directly. This takes priority over
        // the name saved from a previously retracted cube.
        Component itemName = stack.get(DataComponents.CUSTOM_NAME);
        if (itemName != null) {
            entity.setCustomName(itemName);
        }
        entity.setPos(LightFollower.findSpawnPos(level, (ServerPlayer) player));
        entity.setOwner(player.getUUID());
        level.addFreshEntity(entity);
        LightFollower.register(entity);

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }
}
