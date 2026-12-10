package io.github.survivatica.companion.distribution;

import net.minecraft.world.item.ItemStack;

/** An item with its exact components, count ignored: the key of the conservation check. */
public record StackKey(ItemStack stack)
{
    public static StackKey of(ItemStack stack)
    {
        return new StackKey(stack.copyWithCount(1));
    }

    @Override
    public boolean equals(Object o)
    {
        return o instanceof StackKey other && ItemStack.isSameItemSameComponents(this.stack, other.stack);
    }

    @Override
    public int hashCode()
    {
        return ItemStack.hashItemAndComponents(this.stack);
    }

    @Override
    public String toString()
    {
        return this.stack.toString();
    }
}
