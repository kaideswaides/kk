package com.example.stalker;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** Right-click to look at the picture. */
public class PhotoItem extends Item {
    public PhotoItem() { super(new Item.Properties().stacksTo(1)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide && stack.hasTag()) {
            String file = stack.getTag().getString("file");
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ScreenFx.view(file));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
