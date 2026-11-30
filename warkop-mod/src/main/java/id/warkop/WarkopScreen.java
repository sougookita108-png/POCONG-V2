package id.warkop;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Menu pesan: 1 baris chest, klik item = pesan (25 coal). Semua klik lain diblokir. */
public class WarkopScreen extends GenericContainerScreenHandler {
    private final ServerPlayerEntity sp;
    private final MobEntity ibu;
    private final int type;
    private final boolean palsu;
    private final String[] ids = new String[9];

    public WarkopScreen(int syncId, PlayerInventory inv, ServerPlayerEntity sp, MobEntity ibu, int type, boolean palsu) {
        super(ScreenHandlerType.GENERIC_9X1, syncId, inv, new SimpleInventory(9), 1);
        this.sp = sp;
        this.ibu = ibu;
        this.type = type;
        this.palsu = palsu;

        add(1, "kopi", Items.COCOA_BEANS, "Kopi Hitam", "Night vision");
        add(2, "teh", Items.HONEY_BOTTLE, "Es Teh", "Regenerasi ringan");
        add(3, "mie", Items.MUSHROOM_STEW, "Mie Rebus Telur", "Kenyang banget");
        switch (type) {
            case 1 -> add(5, "khas", Items.BAKED_POTATO, "Gorengan", "Kenyang sedang");
            case 2 -> add(5, "khas", Items.RABBIT_STEW, "Wedang Jahe", "Tahan serangan (anti takut)");
            default -> {
                if (WarkopMod.lateNight(sp.getServerWorld())) {
                    add(5, "khas", Items.FERMENTED_SPIDER_EYE, "Kopi Tengah Malam", "Night vision kuat... ada risikonya");
                }
            }
        }
    }

    private void add(int slot, String id, Item item, String name, String desc) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name + " - " + WarkopMod.HARGA + " coal")
                .styled(st -> st.withItalic(false).withColor(Formatting.GOLD)));
        s.set(DataComponentTypes.LORE, new LoreComponent(List.of(
                Text.literal(desc).styled(st -> st.withItalic(false).withColor(Formatting.GRAY)))));
        getSlot(slot).inventory.setStack(slot, s);
        ids[slot] = id;
    }

    @Override
    public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
        if (slotIndex >= 0 && slotIndex < 9 && ids[slotIndex] != null) {
            WarkopMod.order(sp, ibu, type, palsu, ids[slotIndex]);
        }
        // sengaja nggak panggil super: item menu nggak boleh diambil
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slot) {
        return ItemStack.EMPTY;
    }
}
