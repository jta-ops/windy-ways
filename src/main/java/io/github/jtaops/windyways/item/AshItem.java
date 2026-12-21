package io.github.jtaops.windyways.item;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** What a wildfire leaves behind. Ash feeds the soil: it works on plants the way bone meal does. */
public class AshItem extends Item {
	public AshItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (BoneMealItem.growCrop(context.getItemInHand(), context.getLevel(), context.getClickedPos())) {
			if (!context.getLevel().isClientSide()) {
				// 1505 is the game's "bone meal used" effect: green sparkles on the plant.
				context.getLevel().levelEvent(1505, context.getClickedPos(), 15);
			}

			return InteractionResult.SUCCESS;
		}

		return InteractionResult.PASS;
	}
}
