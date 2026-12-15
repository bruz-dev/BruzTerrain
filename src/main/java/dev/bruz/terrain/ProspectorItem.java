package dev.bruz.terrain;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Reports generator statistics, never scans blocks or discloses deposit coordinates. */
public final class ProspectorItem extends Item {
    public ProspectorItem(Properties properties){super(properties);}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        ItemStack stack=player.getItemInHand(hand);
        if(level instanceof ServerLevel server){
            if(!(server.getChunkSource().getGenerator() instanceof StrategicGenerator generator)){
                player.sendSystemMessage(Component.translatable("message.bruzterrain.prospector.unsupported"));
            }else {
                generator.survey(player);
                stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            }
            player.getCooldowns().addCooldown(this,40);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
    }
}
